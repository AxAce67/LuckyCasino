package sh.aki.luckycasino.paper;

import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/**
 * The amount a player bets, the same at every game: one chip at the roulette layout, the bet on a slot spin, the
 * ante at hold'em. Kept with the player, so it stays across games and restarts.
 */
final class Chips {
    private final LuckyCasinoPlugin plugin;
    private final NamespacedKey key;

    Chips(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "chip");
    }

    List<Long> values() {
        return plugin.settings().chips();
    }

    /** The player's chip; the smallest when they never chose or their amount is no longer in the config. */
    long get(Player p) {
        Long v = p.getPersistentDataContainer().get(key, PersistentDataType.LONG);
        List<Long> values = values();
        return v != null && values.contains(v) ? v : values.getFirst();
    }

    int index(Player p) {
        return values().indexOf(get(p));
    }

    /** The next chip up ({@code by} 1) or down (-1), going round. */
    long step(Player p, int by) {
        List<Long> values = values();
        return set(p, values.get(Math.floorMod(index(p) + by, values.size())));
    }

    long set(Player p, long amount) {
        if (!values().contains(amount)) return get(p);
        p.getPersistentDataContainer().set(key, PersistentDataType.LONG, amount);
        return amount;
    }

    long max(Player p) {
        return set(p, values().getLast());
    }

    /** The biggest chip, which wins the whole slot jackpot. */
    long biggest() {
        return values().getLast();
    }
}
