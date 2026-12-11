package sh.aki.luckycasino.paper;

import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/**
 * The amount a player bets, the same at every game: one chip at the roulette layout, the bet on a slot spin, the
 * ante at hold'em. Any amount in steps of {@code bet-step} (100 by default); the chips are quick picks. Kept with
 * the player, so it stays across games and restarts.
 */
final class Chips {
    /** Far beyond any sensible bet; keeps sums of bets well inside a long. */
    static final long MOST = 1_000_000_000_000L;

    private final LuckyCasinoPlugin plugin;
    private final NamespacedKey key;

    Chips(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "chip");
    }

    List<Long> values() {
        return plugin.settings().chips();
    }

    long step() {
        return plugin.settings().betStep();
    }

    /** One of the chips, or a whole number of steps. */
    boolean valid(long amount) {
        return values().contains(amount) || (amount >= step() && amount <= MOST && amount % step() == 0);
    }

    /** The player's bet; the smallest chip when they never chose or theirs no longer fits the config. */
    long get(Player p) {
        Long v = p.getPersistentDataContainer().get(key, PersistentDataType.LONG);
        return v != null && valid(v) ? v : values().getFirst();
    }

    /** The next chip up ({@code by} 1) or down (-1) from the bet, going round. */
    long step(Player p, int by) {
        List<Long> values = values();
        long now = get(p);
        if (by > 0) {
            for (long v : values) if (v > now) return set(p, v);
            return set(p, values.getFirst());
        }
        for (int i = values.size() - 1; i >= 0; i--) if (values.get(i) < now) return set(p, values.get(i));
        return set(p, values.getLast());
    }

    /** The bet moved by {@code amount} (negative: down), kept to at least one step. */
    long add(Player p, long amount) {
        long next = Math.min(MOST, Math.max(step(), get(p) + amount));
        next -= next % step();
        return set(p, Math.max(step(), next));
    }

    long set(Player p, long amount) {
        if (!valid(amount)) return get(p);
        p.getPersistentDataContainer().set(key, PersistentDataType.LONG, amount);
        return amount;
    }

    long max(Player p) {
        return set(p, values().getLast());
    }

    /** The biggest chip: a bet of it or more wins the whole slot jackpot. */
    long biggest() {
        return values().getLast();
    }
}
