package sh.aki.luckycasino.paper;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.Wager;

/**
 * A game where everyone bets on one outcome: its chips, how a round comes out, and how bets and
 * results are named. Baccarat, sic bo and big six each extend it.
 */
abstract class SharedGame<B extends Wager<O>, O> {
    protected final LuckyCasinoPlugin plugin;
    protected final SecureRandom random = new SecureRandom();
    private final Map<UUID, Integer> chipIndex = new HashMap<>();

    SharedGame(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    /** "baccarat", "sicbo", "bigsix": stats, language keys and commands. */
    abstract String id();

    abstract Settings.TableGameSettings settings();

    /** The next outcome. */
    abstract O draw();

    /** The next outcome for one table or menu; games that remember something between rounds (craps' point) use the book. */
    O draw(Book<B, O> book) {
        return draw();
    }

    /** Why a bet can't go down now (a language key), or null. */
    String refuse(Book<B, O> book, B bet) {
        return null;
    }

    /** Why this player can't put {@code amount} on a bet now (a language key), or null. */
    String refuse(Book<B, O> book, java.util.UUID player, B bet, long amount) {
        return refuse(book, bet);
    }

    /** The bet a chip on {@code bet} really goes to (craps: the pass line once the point is on takes odds). */
    B adjust(Book<B, O> book, java.util.UUID player, B bet) {
        return bet;
    }

    /** A bet left up by an outcome, as it stands for the next (craps: a come bet moves to its number). */
    B carry(B bet, O outcome) {
        return bet;
    }

    /** The outcome for messages, in MiniMessage. */
    abstract String describe(Player p, O outcome);

    /** A bet's name in the player's language. */
    String name(Player p, B bet) {
        return plugin.lang().raw(p, id() + ".bet." + bet.id());
    }

    /** What a bet pays, to show on the board ("1 to 1", "0.95 to 1"). */
    abstract String pays(B bet);

    long chip(Player p) {
        return settings().chip(chipIndex.getOrDefault(p.getUniqueId(), 0));
    }

    long changeChip(Player p, int by) {
        int i = Math.floorMod(chipIndex.getOrDefault(p.getUniqueId(), 0) + by, settings().chips().size());
        chipIndex.put(p.getUniqueId(), i);
        return settings().chip(i);
    }

    void forget(Player p) {
        chipIndex.remove(p.getUniqueId());
    }

    String money(double amount) {
        return plugin.money().format(amount);
    }

    Book<B, O> book() {
        return new Book<>(plugin, this);
    }
}
