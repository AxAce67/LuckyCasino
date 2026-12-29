package sh.aki.luckycasino.paper;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.roulette.Bet;
import sh.aki.luckycasino.core.roulette.Wheel;

/** Roulette shared by the menu and the tables: chips, bets, paying out. */
final class Roulette {
    private final LuckyCasinoPlugin plugin;
    private final SecureRandom random = new SecureRandom();

    Roulette(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    Settings.RouletteSettings settings() {
        return plugin.settings().roulette();
    }

    long chip(Player p) {
        return plugin.chips().get(p);
    }

    long changeChip(Player p, int by) {
        return plugin.chips().step(p, by);
    }

    void forget(Player p) {
    }

    String money(double amount) {
        return plugin.money().format(amount);
    }

    int spin() {
        return Wheel.spin(random);
    }

    static String colour(int n) {
        return n == 0 ? "green" : Wheel.red(n) ? "red" : "black";
    }

    /** {@code <colour>}: red, black or green, in the player's words. */
    private net.kyori.adventure.text.minimessage.tag.resolver.TagResolver colour(Player p, int n) {
        return Lang.tag("colour", plugin.lang().raw(p, n == 0 ? "roulette.colour.green" : Wheel.red(n) ? "roulette.bet.red" : "roulette.bet.black"));
    }

    /** "<red>17</red>" and the like, for MiniMessage. */
    static String mini(int n) {
        return "<" + (n == 0 ? "green" : Wheel.red(n) ? "red" : "dark_gray") + "><b>" + n + "</b></" + (n == 0 ? "green" : Wheel.red(n) ? "red" : "dark_gray") + ">";
    }

    /**
     * The bets on one spin, by player. Money is taken as each chip goes down and given back when a
     * chip is taken off.
     */
    final class Game {
        private final Map<UUID, Map<Bet, Long>> bets = new LinkedHashMap<>();
        private final Map<UUID, OfflinePlayer> players = new HashMap<>();
        private final Map<UUID, Map<Bet, Long>> last = new HashMap<>();
        private final List<Runnable> watchers = new ArrayList<>();
        private final List<Runnable> listeners = new ArrayList<>();
        private boolean open = true;
        private final List<Integer> history = new ArrayList<>();

        void watch(Runnable r) {
            watchers.add(r);
        }

        void unwatch(Runnable r) {
            watchers.remove(r);
        }

        /** Runs {@code r} whenever bets change (the table redraws its chips). */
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

        Map<Bet, Long> of(UUID player) {
            return bets.getOrDefault(player, Map.of());
        }

        long total(UUID player) {
            return of(player).values().stream().mapToLong(Long::longValue).sum();
        }

        Map<UUID, Map<Bet, Long>> all() {
            return bets;
        }

        List<Integer> history() {
            return history;
        }

        boolean hasLast(Player p) {
            return last.containsKey(p.getUniqueId());
        }

        /** Puts one chip on {@code bet}. */
        boolean place(Player p, Bet bet) {
            return place(p, bet, chip(p));
        }

        private boolean place(Player p, Bet bet, long amount) {
            Lang lang = plugin.lang();
            if (!open) {
                lang.send(p, "roulette.closed");
                return false;
            }
            long max = settings().maxBet();
            if (max > 0 && total(p.getUniqueId()) + amount > max) {
                lang.send(p, "roulette.max", Lang.tag("amount", money(max)));
                return false;
            }
            if (!plugin.stake(p, amount)) {
                if (!plugin.limits().justRefused(p)) lang.send(p, "no-money", Lang.tag("bet", money(amount)));
                return false;
            }
            bets.computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>()).merge(bet, amount, Long::sum);
            players.put(p.getUniqueId(), p);
            p.sendActionBar(lang.get(p, "roulette.placed", Lang.tag("bet", money(of(p.getUniqueId()).get(bet))),
                    Lang.tag("on", name(p, bet)), Lang.tag("amount", money(total(p.getUniqueId())))));
            p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.7f, 1.6f);
            changed();
            return true;
        }

        /** Takes the player's chips off {@code bet}, with the money back. */
        long remove(Player p, Bet bet) {
            if (!open) return 0;
            Map<Bet, Long> mine = bets.get(p.getUniqueId());
            Long amount = mine == null ? null : mine.get(bet);
            if (amount == null) return 0;
            if (!plugin.money().give(p, amount)) {
                plugin.lang().send(p, "refund-failed");
                return 0;
            }
            plugin.limits().released(p.getUniqueId(), amount);
            mine.remove(bet);
            if (mine.isEmpty()) bets.remove(p.getUniqueId());
            p.sendActionBar(plugin.lang().get(p, "roulette.removed", Lang.tag("bet", money(amount)), Lang.tag("on", name(p, bet))));
            p.playSound(p, Sound.BLOCK_CHAIN_BREAK, 0.7f, 1.4f);
            changed();
            return amount;
        }

        void clear(Player p) {
            for (Bet b : List.copyOf(of(p.getUniqueId()).keySet())) remove(p, b);
        }

        /** Places the same bets as on the player's last spin. */
        void repeat(Player p) {
            Map<Bet, Long> prev = last.get(p.getUniqueId());
            if (prev == null) return;
            for (Map.Entry<Bet, Long> e : prev.entrySet()) {
                if (!place(p, e.getKey(), e.getValue())) break;
            }
        }

        /** Gives every bet back (the table went away before the spin). */
        void refundAll() {
            for (Map.Entry<UUID, Map<Bet, Long>> e : bets.entrySet()) {
                long sum = e.getValue().values().stream().mapToLong(Long::longValue).sum();
                plugin.refund(players.get(e.getKey()), "roulette", sum);
            }
            bets.clear();
            open = true;
            changed();
        }

        /** Pays every winning bet for {@code n} and tells each player how they did. */
        java.util.Set<UUID> settle(int n) {
            var unpaid = new java.util.HashSet<UUID>();
            history.addFirst(n);
            while (history.size() > 10) history.removeLast();
            Lang lang = plugin.lang();
            for (Map.Entry<UUID, Map<Bet, Long>> e : bets.entrySet()) {
                OfflinePlayer p = players.get(e.getKey());
                long staked = 0, paid = 0;
                for (Map.Entry<Bet, Long> b : e.getValue().entrySet()) {
                    staked += b.getValue();
                    paid += b.getKey().payout(b.getValue(), n);
                }
                boolean deposited = plugin.payout(p, "roulette", staked, paid);
                last.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
                if (!deposited) {
                    unpaid.add(e.getKey());
                    continue;
                }
                Player online = p.getPlayer();
                if (online == null) continue;
                if (paid > 0) {
                    lang.send(online, "roulette.win", Lang.tag("number", MiniText.of(mini(n))), colour(online, n),
                            Lang.tag("amount", money(paid)), Lang.tag("net", money(Math.abs(paid - staked))),
                            Lang.tag("sign", paid >= staked ? "+" : "-"), lang.money(online, staked, paid, v -> money(v)));
                    online.playSound(online, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
                } else {
                    lang.send(online, "roulette.lose", Lang.tag("number", MiniText.of(mini(n))), colour(online, n), Lang.tag("bet", money(staked)),
                            lang.money(online, staked, 0, v -> money(v)));
                    online.playSound(online, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
                }
            }
            bets.clear();
            players.keySet().retainAll(last.keySet());
            open = true;
            changed();
            return unpaid;
        }
    }

    Game game() {
        return new Game();
    }

    /** Name of a bet in the player's language. */
    String name(Player p, Bet bet) {
        if (bet.type() == Bet.Type.STRAIGHT) return Integer.toString(bet.number());
        return plugin.lang().raw(p, "roulette.bet." + bet.id());
    }

    static void later(LuckyCasinoPlugin plugin, Runnable r, long ticks) {
        Tasks.later(plugin, r, ticks);
    }
}
