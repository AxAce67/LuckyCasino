package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.Wager;

/**
 * The bets on one round of a game where everyone bets on the same outcome (baccarat, sic bo, big
 * six), by player. Money is taken as each chip goes down and given back when a chip is taken off.
 * The same as roulette's, for any kind of bet.
 */
final class Book<B extends Wager<O>, O> {
    private final LuckyCasinoPlugin plugin;
    private final SharedGame<B, O> game;
    private final Map<UUID, Map<B, Long>> bets = new LinkedHashMap<>();
    private final Map<UUID, OfflinePlayer> players = new HashMap<>();
    private final Map<UUID, Map<B, Long>> last = new HashMap<>();
    /** Bets that stayed on the layout after a roll: they can't be taken back. */
    private final Map<UUID, java.util.Set<B>> locked = new HashMap<>();
    private final List<Runnable> watchers = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private final List<O> history = new ArrayList<>();
    private boolean open = true;

    Book(LuckyCasinoPlugin plugin, SharedGame<B, O> game) {
        this.plugin = plugin;
        this.game = game;
    }

    SharedGame<B, O> game() {
        return game;
    }

    void watch(Runnable r) {
        watchers.add(r);
    }

    void unwatch(Runnable r) {
        watchers.remove(r);
    }

    /** Runs {@code r} whenever bets change (a table redraws its chips). */
    void onBets(Runnable r) {
        listeners.add(r);
    }

    private void changed() {
        for (Runnable r : List.copyOf(listeners)) r.run();
        touch();
    }

    /** Redraws open boards, such as for a countdown. */
    void touch() {
        for (Runnable r : List.copyOf(watchers)) r.run();
    }

    boolean open() {
        return open;
    }

    void open(boolean open) {
        this.open = open;
        changed();
    }

    boolean empty() {
        return bets.isEmpty();
    }

    Map<B, Long> of(UUID player) {
        return bets.getOrDefault(player, Map.of());
    }

    long total(UUID player) {
        return of(player).values().stream().mapToLong(Long::longValue).sum();
    }

    Map<UUID, Map<B, Long>> all() {
        return bets;
    }

    List<O> history() {
        return history;
    }

    boolean hasLast(Player p) {
        return last.containsKey(p.getUniqueId());
    }

    /** Puts one chip on {@code bet}. */
    boolean place(Player p, B bet) {
        return place(p, bet, game.chip(p));
    }

    private boolean place(Player p, B bet, long amount) {
        Lang lang = plugin.lang();
        if (!open) {
            lang.send(p, "game.closed");
            return false;
        }
        bet = game.adjust(this, p.getUniqueId(), bet);
        String no = game.refuse(this, p.getUniqueId(), bet, amount);
        if (no != null) {
            lang.send(p, no);
            return false;
        }
        long max = game.settings().maxBet();
        if (max > 0 && total(p.getUniqueId()) + amount > max) {
            lang.send(p, "game.max", Lang.tag("amount", game.money(max)));
            return false;
        }
        if (!plugin.stake(p, amount)) {
            if (!plugin.limits().justRefused(p)) lang.send(p, "no-money", Lang.tag("bet", game.money(amount)));
            return false;
        }
        bets.computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>()).merge(bet, amount, Long::sum);
        players.put(p.getUniqueId(), p);
        p.sendActionBar(lang.get(p, "game.placed", Lang.tag("bet", game.money(of(p.getUniqueId()).get(bet))),
                Lang.tag("on", game.name(p, bet)), Lang.tag("amount", game.money(total(p.getUniqueId())))));
        p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.7f, 1.6f);
        changed();
        return true;
    }

    /** Takes the player's chips off {@code bet}, with the money back. */
    long remove(Player p, B bet) {
        if (!open) return 0;
        // Taking chips off the pass line with odds behind it takes the odds; without odds, it's the line bet.
        B adjusted = game.adjust(this, p.getUniqueId(), bet);
        if (of(p.getUniqueId()).containsKey(adjusted)) bet = adjusted;
        if (locked(p.getUniqueId(), bet)) {
            plugin.lang().send(p, "game.locked");
            return 0;
        }
        Map<B, Long> mine = bets.get(p.getUniqueId());
        Long amount = mine == null ? null : mine.get(bet);
        if (amount == null) return 0;
        // The money first: a refund the economy refuses leaves the chips where they are.
        if (!plugin.money().give(p, amount)) {
            plugin.lang().send(p, "refund-failed");
            return 0;
        }
        plugin.limits().released(p.getUniqueId(), amount);
        mine.remove(bet);
        if (mine.isEmpty()) bets.remove(p.getUniqueId());
        p.sendActionBar(plugin.lang().get(p, "game.removed", Lang.tag("bet", game.money(amount)), Lang.tag("on", game.name(p, bet))));
        p.playSound(p, Sound.BLOCK_CHAIN_BREAK, 0.7f, 1.4f);
        changed();
        return amount;
    }

    /** Takes back every bet the player may (not those carried over a roll); returns what they got back. */
    long clear(Player p) {
        long back = 0;
        for (B b : List.copyOf(of(p.getUniqueId()).keySet())) if (!locked(p.getUniqueId(), b)) back += remove(p, b);
        return back;
    }

    boolean locked(UUID player, B bet) {
        return locked.getOrDefault(player, java.util.Set.of()).contains(bet);
    }

    /** Rolls on until no bet is left (a menu closed with bets carried over). */
    void playOut() {
        for (int i = 0; i < 10_000 && !bets.isEmpty(); i++) settle(game.draw(this));
    }

    /** Places the same bets as on the player's last round. */
    void repeat(Player p) {
        Map<B, Long> prev = last.get(p.getUniqueId());
        if (prev == null) return;
        for (Map.Entry<B, Long> e : prev.entrySet()) {
            // Bets that can't go down now (craps odds on the come-out) are skipped; short of money, stop.
            if (game.refuse(this, p.getUniqueId(), e.getKey(), e.getValue()) != null) continue;
            if (!place(p, e.getKey(), e.getValue())) break;
        }
    }

    /**
     * Ends the book for good (the table is removed, the server stops): bets that may be taken back are given back,
     * and bets carried over a roll that can't be (a craps pass line on a point) are rolled out to the end, as they
     * would have been at the table. Giving those back would let a player cash out a bet that is behind.
     */
    void close() {
        refund(true);
        open = true;
        playOut();
        refundAll();
    }

    /**
     * Gives back every bet that may be taken back; bets carried over a roll stay. A refund the economy refuses
     * leaves the bets on the book, unless {@code drop} (the book is going away), when it is logged to be made good.
     */
    private void refund(boolean drop) {
        boolean any = false;
        for (Map.Entry<UUID, Map<B, Long>> e : bets.entrySet()) {
            long sum = 0;
            for (Map.Entry<B, Long> b : e.getValue().entrySet()) if (!locked(e.getKey(), b.getKey())) sum += b.getValue();
            if (sum == 0) continue;
            OfflinePlayer who = players.get(e.getKey());
            // Kept on a failed refund: then the bet is still live, so limits keep counting it (only refund() releases).
            boolean ok = drop ? plugin.refund(who, game.id(), sum) : who != null && plugin.money().give(who, sum);
            if (!ok && !drop) continue;
            if (ok && !drop) plugin.limits().released(who.getUniqueId(), sum);
            if (ok && who != null && who.getPlayer() != null) {
                plugin.lang().send(who.getPlayer(), "game.refunded", Lang.tag("amount", game.money(sum)));
            }
            e.getValue().keySet().removeIf(b -> !locked(e.getKey(), b));
            any = true;
        }
        bets.values().removeIf(Map::isEmpty);
        if (any) changed();
    }

    /** Gives back what may be taken back (the table is unloading); the rest stays for when it is back. */
    void refundOpen() {
        refund(false);
        open = true;
    }

    /** Gives every bet back (the round never started). */
    void refundAll() {
        for (Map.Entry<UUID, Map<B, Long>> e : bets.entrySet()) {
            long sum = e.getValue().values().stream().mapToLong(Long::longValue).sum();
            plugin.refund(players.get(e.getKey()), game.id(), sum);
        }
        bets.clear();
        locked.clear();
        open = true;
        changed();
    }

    /** Pays every winning bet for {@code outcome} and tells each player how they did. */
    java.util.Set<UUID> settle(O outcome) {
        var unpaid = new java.util.HashSet<UUID>();
        history.addFirst(outcome);
        while (history.size() > 10) history.removeLast();
        Lang lang = plugin.lang();
        Map<UUID, Map<B, Long>> staying = new LinkedHashMap<>();
        for (Map.Entry<UUID, Map<B, Long>> e : bets.entrySet()) {
            OfflinePlayer p = players.get(e.getKey());
            long staked = 0, paid = 0;
            boolean resolved = false;
            for (Map.Entry<B, Long> b : e.getValue().entrySet()) {
                if (b.getKey().stays(outcome)) {
                    staying.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>()).merge(game.carry(b.getKey(), outcome), b.getValue(), Long::sum);
                    continue;
                }
                resolved = true;
                staked += b.getValue();
                paid += b.getKey().payout(b.getValue(), outcome);
            }
            if (!resolved) {
                Player online = p.getPlayer();
                if (online != null) lang.send(online, "game.stays", Lang.tag("result", MiniText.of(game.describe(online, outcome))));
                continue;
            }
            boolean deposited = plugin.payout(p, game.id(), staked, paid);
            last.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
            if (!deposited) {
                unpaid.add(e.getKey());
                continue;
            }
            Player online = p.getPlayer();
            if (online == null) continue;
            var result = MiniText.of(game.describe(online, outcome));
            if (paid > 0) {
                lang.send(online, "game.win", Lang.tag("result", result), Lang.tag("amount", game.money(paid)),
                        Lang.tag("net", game.money(Math.abs(paid - staked))), Lang.tag("sign", paid >= staked ? "+" : "-"),
                        lang.money(online, staked, paid, game::money));
                online.playSound(online, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
            } else {
                lang.send(online, "game.lose", Lang.tag("result", result), Lang.tag("bet", game.money(staked)),
                        lang.money(online, staked, 0, game::money));
                online.playSound(online, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            }
        }
        bets.clear();
        bets.putAll(staying);
        locked.clear();
        for (Map.Entry<UUID, Map<B, Long>> e : staying.entrySet()) {
            java.util.Set<B> keep = new java.util.HashSet<>();
            for (B b : e.getValue().keySet()) if (b.locks()) keep.add(b);
            locked.put(e.getKey(), keep);
        }
        java.util.Set<UUID> keep = new java.util.HashSet<>(last.keySet());
        keep.addAll(staying.keySet());
        players.keySet().retainAll(keep);
        open = true;
        changed();
        return unpaid;
    }

    /** Whether a bet won on the latest outcome (for highlighting). */
    static <B extends Wager<O>, O> boolean won(B bet, O outcome) {
        // More back than was bet: a push (baccarat's tie for player and banker) only gives the bet back.
        return bet.payout(1000, outcome) > 1000;
    }

}
