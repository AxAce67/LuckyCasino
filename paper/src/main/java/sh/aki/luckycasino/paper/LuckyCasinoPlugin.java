package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import sh.aki.luckycasino.paper.bstats.Metrics;

/**
 * The plugin: loads the settings and the games, holds the shared services (money, chips, limits, stats, VIP,
 * jackpot, language), takes every stake and pays every win, and routes menu clicks to their {@link Menu}.
 */
public final class LuckyCasinoPlugin extends JavaPlugin implements Listener {
    private Settings settings;
    private Lang lang;
    private Money money;
    private Stats stats;
    private Jackpot jackpot;
    private Chips chips;
    private Limits limits;
    /** Until when (ms) each player's action bar shows their last result, which status updates then leave alone. */
    private final java.util.Map<UUID, Long> resultShown = new java.util.concurrent.ConcurrentHashMap<>();
    private Announcer announcer;
    private AuditLog audit;
    private Vip vip;
    private Slots slots;
    private Blackjack blackjack;
    private Roulette roulette;
    private BaccaratGame baccarat;
    private SicBoGame sicbo;
    private BigSixGame bigsix;
    private CrapsGame craps;
    private RaceGame race;
    private KenoGame keno;
    private Holdem holdem;
    private Tables tables;
    private Looks looks;
    private Pack pack;
    private NamespacedKey tableKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.read(getConfig());
        lang = new Lang();
        lang.server(settings.language());
        tableKey = new NamespacedKey(this, "table");
        stats = new Stats(new File(getDataFolder(), "stats.yml"), getLogger());
        jackpot = new Jackpot(this);
        chips = new Chips(this);
        limits = new Limits(this);
        announcer = new Announcer(this);
        audit = new AuditLog(this, new File(getDataFolder(), "logs"));
        audit.prune();
        vip = new Vip(this);
        slots = new Slots(this);
        blackjack = new Blackjack(this);
        roulette = new Roulette(this);
        baccarat = new BaccaratGame(this);
        sicbo = new SicBoGame(this);
        bigsix = new BigSixGame(this);
        craps = new CrapsGame(this);
        race = new RaceGame(this);
        keno = new KenoGame(this);
        holdem = new Holdem(this);
        findMoney();

        pack = new Pack(this, getFile());
        try {
            pack.unpackDefaults();
            pack.build(settings);
            pack.startServer(settings.pack());
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not prepare the resource pack", e);
        }

        looks = new Looks(this);
        tables = new Tables(this);
        tables.load();
        blackjack.edge(); // measured in the background for /casino odds

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) Placeholders.register(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(tables, this);
        getServer().getPluginManager().registerEvents(looks, this);
        getServer().getPluginManager().registerEvents(pack, this);
        CasinoCommand command = new CasinoCommand(this);
        var cmd = getCommand("casino");
        if (cmd != null) {
            cmd.setExecutor(command);
            cmd.setTabCompleter(command);
        }
        Bukkit.getScheduler().runTaskTimer(this, jackpot::save, 20 * 300, 20 * 300);
        // The stats of a server with many players take a while to write.
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, stats::save, 20 * 300, 20 * 300);
        getServer().getPluginManager().registerEvents(new Updates(this), this);
        new Metrics(this, 36199);
    }

    @Override
    public void onDisable() {
        if (blackjack != null) blackjack.stopEstimate();
        closeMenus();
        if (tables != null) {
            attempt("remove the tables", tables::shutdown);
            attempt("save the tables", tables::flush);
        }
        if (pack != null) attempt("stop the pack server", pack::stopServer);
        if (stats != null) attempt("save the stats", stats::save);
        if (jackpot != null) attempt("save the jackpot", jackpot::save);
        if (audit != null) attempt("close the play log", audit::close);
        if (announcer != null) attempt("stop the announcer", announcer::close);
    }

    /** Ends the round in every open menu and pays it. One that fails doesn't keep the others from their money. */
    private void closeMenus() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!(p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu)) continue;
            attempt("end the game of " + p.getName(), menu::close);
            attempt("close the menu of " + p.getName(), p::closeInventory);
        }
    }

    private void attempt(String what, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not " + what, e);
        }
    }

    private void findMoney() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null && Bukkit.getPluginManager().getPlugin("VaultUnlocked") == null) {
            getLogger().warning("Vault (or VaultUnlocked) is not installed, so the games are closed.");
            return;
        }
        money = Money.find();
        if (money == null) getLogger().warning("No economy plugin is registered with Vault yet; the games stay closed until one is.");
        else getLogger().info("Using " + money.name() + " for money");
    }

    @EventHandler
    public void onService(ServiceRegisterEvent e) {
        // An economy plugin that loads after us, or takes over from the one in use.
        if (isEconomy(e.getProvider())) changeMoney();
    }

    @EventHandler
    public void onServiceGone(ServiceUnregisterEvent e) {
        if (isEconomy(e.getProvider())) changeMoney();
    }

    /** The economy plugin is about to stop, before this one: games in progress are paid while it still can. */
    @EventHandler
    public void onPluginDisable(PluginDisableEvent e) {
        if (money == null || !e.getPlugin().equals(money.owner())) return;
        closeMenus();
        attempt("end the games at the tables", tables::finishAll);
    }

    private static boolean isEconomy(org.bukkit.plugin.RegisteredServiceProvider<?> p) {
        return p.getService().getName().equals("net.milkbowl.vault.economy.Economy");
    }

    /** Uses the economy that is registered now; with none left, keeps the last one, as rounds may still have to be paid. */
    private void changeMoney() {
        Money next = Money.find();
        if (next == null || money != null && next.same(money)) return;
        money = next;
        getLogger().info("Using " + money.name() + " for money");
    }

    /** An amount as the economy writes it, or the bare number while there is none. */
    String amount(double v) {
        return money == null ? String.format(java.util.Locale.ROOT, "%,.0f", v) : money.format(v);
    }

    /** Reads config.yml again. A bad file is refused and the running settings stay. */
    void reload() throws IOException {
        // Read once by itself: Bukkit takes a file with a YAML mistake for an empty one, and what it then says is no help.
        try {
            new org.bukkit.configuration.file.YamlConfiguration().load(new File(getDataFolder(), "config.yml"));
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IOException("config.yml: " + e.getMessage(), e);
        }
        reloadConfig();
        Settings next = Settings.read(getConfig());
        // Rounds in open menus end by the settings they began with.
        closeMenus();
        settings = next;
        lang.server(next.language());
        jackpot.reload();
        audit.prune();
        if (pack.build(next)) pack.sendAll();
        pack.startServer(next.pack());
        tables.respawn();
        blackjack.edge();
    }

    Settings settings() {
        return settings;
    }

    Lang lang() {
        return lang;
    }

    Money money() {
        return money;
    }

    Announcer announcer() {
        return announcer;
    }

    AuditLog audit() {
        return audit;
    }

    Vip vip() {
        return vip;
    }

    /**
     * A round is over: pays what it won, then counts it, logs it, puts it towards VIP and tells everyone if it was big.
     * A payment the economy refuses is logged as unpaid and not announced. Returns whether the payment went through.
     */
    boolean payout(org.bukkit.OfflinePlayer p, String game, long bet, long paid) {
        return payout(p, game, bet, paid, false);
    }

    /**
     * Gives a bet back. A refund the economy refuses is logged (severe, and "unrefunded" in the play log) so it can
     * be made good by hand. Returns whether it went through.
     */
    boolean refund(org.bukkit.OfflinePlayer p, String game, long amount) {
        if (amount <= 0 || p == null) return true;
        // The bet is off the table either way: no longer counted against the player's limits.
        limits.released(p.getUniqueId(), amount);
        if (money.give(p, amount)) return true;
        getLogger().severe("Could not give " + p.getName() + " their bet of " + amount + " back at " + game);
        try {
            audit.write(p, "unrefunded", game, amount, 0);
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "Could not log a refund", e);
        }
        return false;
    }

    /** The round's win or loss and the money now, in the action bar, for a few seconds. */
    private void showResult(org.bukkit.OfflinePlayer p, long bet, long paid) {
        Player online = p.getPlayer();
        if (online == null) return;
        online.sendActionBar(lang.get(online, "result.bar", lang.money(online, bet, paid, money::format),
                Lang.tag("balance", money.format(money.balance(online)))));
        resultShown.put(online.getUniqueId(), System.currentTimeMillis() + 3000);
    }

    /** Whether the player's action bar is showing a result just now: a status update should wait. */
    boolean showingResult(Player p) {
        Long until = resultShown.get(p.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    /** {@code jackpot}: the slots' jackpot was won, which has its own announcement. */
    boolean payout(org.bukkit.OfflinePlayer p, String game, long bet, long paid, boolean jackpot) {
        if (p != null) limits.released(p.getUniqueId(), bet);
        boolean ok = paid <= 0 || money.give(p, paid);
        if (!ok) getLogger().severe("Could not pay " + p.getName() + " " + paid + " for " + game);
        // Counted as paid even when the economy refused it: it is owed, and the "unpaid" line says so for an admin
        // to make good. Counting it as lost would give the player a rebate and a loss they never had.
        stats.add(p, game, bet, paid);
        try {
            audit.round(p, game, bet, paid);
            if (!ok) {
                audit.write(p, "unpaid", game, 0, paid);
                org.bukkit.entity.Player online = p.getPlayer();
                if (online != null) lang.send(online, "payout-failed", Lang.tag("amount", money.format(paid)));
            }
            vip.round(p, bet);
            if (ok && !jackpot) announcer.round(p, game, bet, paid);
            if (ok) showResult(p, bet, paid);
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "After a round of " + game, e);
        }
        return ok;
    }

    Limits limits() {
        return limits;
    }

    /** Takes a bet: within the player's limits, and if they have the money. A refused limit has told them why. */
    boolean stake(org.bukkit.entity.Player p, long amount) {
        if (limits.refuse(p, amount)) return false;
        if (!money.take(p, amount)) return false;
        limits.staked(p.getUniqueId(), amount);
        return true;
    }

    Chips chips() {
        return chips;
    }

    Jackpot jackpot() {
        return jackpot;
    }

    Stats stats() {
        return stats;
    }

    Slots slots() {
        return slots;
    }

    Roulette roulette() {
        return roulette;
    }

    Blackjack blackjack() {
        return blackjack;
    }

    BaccaratGame baccarat() {
        return baccarat;
    }

    SicBoGame sicbo() {
        return sicbo;
    }

    KenoGame keno() {
        return keno;
    }

    RaceGame race() {
        return race;
    }

    CrapsGame craps() {
        return craps;
    }

    BigSixGame bigsix() {
        return bigsix;
    }

    Holdem holdem() {
        return holdem;
    }

    /** An item that shows {@code model} from the pack. */
    org.bukkit.inventory.ItemStack picture(String model) {
        return Blackjack.picture(settings.blackjack().cardItem(), model, net.kyori.adventure.text.Component.text(model));
    }

    Looks looks() {
        return looks;
    }

    Tables tables() {
        return tables;
    }

    NamespacedKey tableKey() {
        return tableKey;
    }

    void tag(Entity e, UUID table) {
        e.getPersistentDataContainer().set(tableKey, PersistentDataType.STRING, table.toString());
    }

    String tableId(Entity e) {
        return e.getPersistentDataContainer().get(tableKey, PersistentDataType.STRING);
    }

    void openSlots(Player p) {
        if (money == null) {
            lang.send(p, "no-economy");
            return;
        }
        new SlotMenu(this, p).open();
    }

    void openBlackjack(Player p) {
        if (money == null) {
            lang.send(p, "no-economy");
            return;
        }
        new BlackjackMenu(this, p).open();
    }

    void openRoulette(Player p) {
        if (money == null) {
            lang.send(p, "no-economy");
            return;
        }
        new RouletteBoard(this, p, roulette.game(), null).open();
    }

    /** "baccarat", "sicbo", "bigsix", "holdem" or "craps", alone in a menu. */
    void openGame(Player p, String game) {
        if (money == null) {
            lang.send(p, "no-economy");
            return;
        }
        switch (game) {
            case "baccarat" -> new BaccaratBoard(this, p, baccarat.book(), null, null).open();
            case "sicbo" -> new SicBoBoard(this, p, sicbo.book(), null, null).open();
            case "bigsix" -> new BigSixBoard(this, p, bigsix.book(), null, null).open();
            case "holdem" -> new HoldemMenu(this, p).open();
            case "craps" -> new CrapsBoard(this, p, craps.book(), null, null).open();
            case "race" -> new RaceBoard(this, p, race.book(), null, null).open();
            case "keno" -> new KenoMenu(this, p).open();
            default -> throw new IllegalArgumentException(game);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        e.setCancelled(true);
        // Two quick clicks come as two clicks and then this one: counting it would bet a third time.
        if (e.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK) return;
        if (e.getClickedInventory() == e.getView().getTopInventory()) menu.click(e.getSlot(), e.getClick());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof Menu menu) menu.close();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        HumanEntity p = e.getPlayer();
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) menu.close();
        slots.forget(e.getPlayer());
        blackjack.forget(e.getPlayer());
        roulette.forget(e.getPlayer());
        baccarat.forget(e.getPlayer());
        sicbo.forget(e.getPlayer());
        bigsix.forget(e.getPlayer());
        craps.forget(e.getPlayer());
        race.forget(e.getPlayer());
        keno.forget(e.getPlayer());
        holdem.forget(e.getPlayer());
    }
}
