package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import sh.aki.luckycasino.core.Progressive;

/**
 * The slots' progressive jackpot, shared by every machine and the menu. Kept in jackpot.yml; the signs above
 * the machines show it.
 */
final class Jackpot {
    private final LuckyCasinoPlugin plugin;
    private final File file;
    private Progressive pool;
    private boolean dirty;
    private final Set<TextDisplay> signs = Collections.newSetFromMap(new WeakHashMap<>());
    private long shown = -1;
    /** The pool before the last win, to put back if the winner could not be paid. */
    private long beforeWin = -1;

    Jackpot(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "jackpot.yml");
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::drawSigns, 20, 20);
    }

    private Settings.Progressive settings() {
        return plugin.settings().slot().progressive();
    }

    boolean enabled() {
        return settings().enabled();
    }

    /** After a config reload: the same pool, the new rate and seed. */
    void reload() {
        long kept = pool != null ? pool.poolHundredths() : YamlConfiguration.loadConfiguration(file).getLong("pool-hundredths", 0);
        pool = new Progressive(settings().rate(), settings().seed(), kept);
        dirty = true;
        shown = -1;
    }

    long pool() {
        return pool.pool();
    }

    void contribute(long bet) {
        if (!enabled()) return;
        pool.contribute(bet);
        dirty = true;
    }

    /** Pays out the pool for a jackpot on {@code bet}; returns the amount (0 when switched off). */
    long win(long bet) {
        if (!enabled()) return 0;
        java.util.List<Long> bets = plugin.settings().slot().bets();
        beforeWin = pool.poolHundredths();
        long paid = pool.win(bet, java.util.Collections.max(bets));
        dirty = true;
        save();
        return paid;
    }

    /** The last win could not be paid: the pool goes back to what it was. */
    void unwin() {
        if (beforeWin < 0) return;
        pool.restore(beforeWin);
        beforeWin = -1;
        dirty = true;
        save();
    }

    void save() {
        if (!dirty) return;
        YamlConfiguration y = new YamlConfiguration();
        y.set("pool-hundredths", pool.poolHundredths());
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save jackpot.yml", e);
        }
    }

    /** A sign that shows the pool; forgotten when its entity goes. */
    void sign(TextDisplay sign) {
        signs.add(sign);
        sign.text(MiniText.of(text()));
    }

    private String text() {
        if (!enabled()) return "";
        // No economy yet (one that loads after us): the bare number until it comes.
        String amount = plugin.money() == null ? String.format(java.util.Locale.ROOT, "%,d", pool()) : plugin.money().format(pool());
        return Table.sign(plugin, "sign.jackpot", "amount", MiniText.escape(amount));
    }

    private void drawSigns() {
        long now = enabled() ? pool() * 2 + (plugin.money() == null ? 1 : 0) : -2;
        if (now == shown) return;
        shown = now;
        String t = text();
        for (TextDisplay s : signs) if (s.isValid()) s.text(MiniText.of(t));
    }

    /** Tells everyone on the server. */
    void announce(Player winner, long amount) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.lang().send(p, "jackpot.announce", Lang.tag("player", winner.getName()), Lang.tag("amount", plugin.money().format(amount)));
        }
        plugin.announcer().discord("discord.jackpot", winner.getName(), Lang.tag("amount", plugin.money().format(amount)));
    }
}
