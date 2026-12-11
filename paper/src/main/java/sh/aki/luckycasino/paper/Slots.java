package sh.aki.luckycasino.paper;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import sh.aki.luckycasino.core.SlotRules;

/** Slot play shared by the menu and the machines: bets, taking and paying money, the fanfare. */
final class Slots {
    private final LuckyCasinoPlugin plugin;
    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Integer> betIndex = new HashMap<>();
    private final Map<UUID, Long> lastSpin = new HashMap<>();
    private final Set<UUID> playing = new HashSet<>();

    Slots(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    Settings.SlotSettings settings() {
        return plugin.settings().slot();
    }

    long bet(Player p) {
        return settings().bet(betIndex.getOrDefault(p.getUniqueId(), 0));
    }

    long changeBet(Player p, int by) {
        int size = settings().bets().size();
        int i = Math.floorMod(betIndex.getOrDefault(p.getUniqueId(), 0) + by, size);
        betIndex.put(p.getUniqueId(), i);
        return settings().bet(i);
    }

    /** The biggest bet. */
    long maxBet(Player p) {
        int i = settings().bets().size() - 1;
        betIndex.put(p.getUniqueId(), i);
        return settings().bet(i);
    }

    String money(double amount) {
        return plugin.money().format(amount);
    }

    /** One spin in progress: the money is taken and the result decided. */
    final class Play {
        final Player player;
        final long bet;
        final SlotRules rules;
        final SlotRules.Spin spin;
        private boolean settled;
        /** What was paid in the end, the jackpot pool included; known once settled. */
        long paid;

        private Play(Player player, long bet, SlotRules rules, SlotRules.Spin spin) {
            this.player = player;
            this.bet = bet;
            this.rules = rules;
            this.spin = spin;
        }

        long payout() {
            return Math.multiplyExact(bet, spin.multiplier());
        }

        /** Pays out once. Safe to call again, and when the player has left. */
        void settle() {
            if (settled) return;
            settled = true;
            playing.remove(player.getUniqueId());
            long paid = spin.won() ? payout() : 0;
            long pool = spin.pay() != null && spin.pay().jackpot() ? plugin.jackpot().win(bet) : 0;
            paid = Math.addExact(paid, pool);
            boolean ok = plugin.payout(player, "slot", bet, paid, pool > 0);
            Logger log = plugin.getLogger();
            if (spin.pay() != null && spin.pay().jackpot()) {
                log.info(player.getName() + " hit the jackpot: " + paid + " on a bet of " + bet + " (" + pool + " from the progressive pool)");
            }
            this.paid = paid;
            if (pool > 0 && !ok) plugin.jackpot().unwin();
            if (pool > 0 && ok) plugin.jackpot().announce(player, pool);
            if (!player.isOnline()) return;
            Lang lang = plugin.lang();
            if (paid > 0) {
                lang.send(player, "win", Lang.tag("amount", money(paid)), Lang.tag("multiplier", spin.multiplier()),
                        Lang.tag("line", line(player, spin.line())));
                boolean jackpot = spin.pay().jackpot();
                player.playSound(player, jackpot ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, jackpot ? 1f : 1.4f);
                if (jackpot) {
                    player.showTitle(Title.title(lang.get(player, "jackpot.title"),
                            lang.get(player, "table.win", Lang.tag("amount", money(paid)))));
                }
                long announce = settings().announceMultiplier();
                if (announce > 0 && spin.multiplier() >= announce && !plugin.announcer().big(bet, paid) && pool == 0) {
                    for (Player other : player.getWorld().getPlayers()) {
                        if (other != player && other.getLocation().distanceSquared(player.getLocation()) < 48 * 48) {
                            lang.send(other, "announce", Lang.tag("player", player.getName()),
                                    Lang.tag("amount", money(paid)), Lang.tag("multiplier", spin.multiplier()));
                        }
                    }
                }
            } else {
                lang.send(player, "lose");
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
            }
        }
    }

    /** Takes the bet and decides the result, or tells the player why not and returns null. */
    Play start(Player p) {
        Lang lang = plugin.lang();
        UUID id = p.getUniqueId();
        if (playing.contains(id)) {
            lang.send(p, "playing");
            return null;
        }
        long now = System.currentTimeMillis();
        Long last = lastSpin.get(id);
        if (last != null && now - last < settings().cooldownMillis()) {
            lang.send(p, "cooldown");
            return null;
        }
        long bet = bet(p);
        if (!plugin.stake(p, bet)) {
            if (!plugin.limits().justRefused(p)) lang.send(p, "no-money", Lang.tag("bet", money(bet)));
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.5f);
            return null;
        }
        lastSpin.put(id, now);
        playing.add(id);
        plugin.jackpot().contribute(bet);
        SlotRules rules = settings().rules();
        return new Play(p, bet, rules, rules.spin(random));
    }

    /** Money and bet in the action bar, for players at a machine. */
    void showStatus(Player p) {
        if (!p.isOnline()) return;
        p.sendActionBar(plugin.lang().get(p, "status",
                Lang.tag("amount", money(plugin.money().balance(p))), Lang.tag("bet", money(bet(p)))));
    }

    void forget(Player p) {
        betIndex.remove(p.getUniqueId());
        lastSpin.remove(p.getUniqueId());
    }

    /** Sound of a reel landing. */
    static void reelStop(Player p, int reel) {
        p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8f, 1.0f + reel * 0.15f);
    }

    /** The item for a symbol: the plain item with the pack's picture over it. */
    ItemStack symbol(String id) {
        Settings.Look look = settings().looks().get(id);
        ItemStack item = new ItemStack(look == null ? Material.BARRIER : look.item());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(line(org.bukkit.Bukkit.getConsoleSender(), List.of(id))));
        meta.setHideTooltip(true);
        if (look != null && !look.model().isEmpty()) {
            CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
            cmd.setStrings(List.of(look.model()));
            meta.setCustomModelDataComponent(cmd);
        }
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack named(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        if (!lore.isEmpty()) meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack filler(Material material) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setHideTooltip(true);
        item.setItemMeta(meta);
        return item;
    }

    boolean busy(Player p) {
        return playing.contains(p.getUniqueId());
    }

    /** A pay line in words: "セブン セブン セブン", with symbols the language doesn't know by their config name, * as "any". */
    String line(net.kyori.adventure.audience.Audience to, List<String> pattern) {
        StringBuilder b = new StringBuilder();
        for (String token : pattern) {
            if (!b.isEmpty()) b.append(' ');
            String key = token.equals("*") ? "slot.symbol.any" : "slot.symbol." + token;
            String name = plugin.lang().has(key) ? plugin.lang().raw(to, key) : token;
            b.append(name);
        }
        return b.toString();
    }
}
