package sh.aki.luckycasino.paper;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.keno.Keno;

/** Keno: each player's marks and bet, kept between games, and the last draw for the boards in the world. */
final class KenoGame {
    private final LuckyCasinoPlugin plugin;
    private final RandomGenerator random = new java.security.SecureRandom();
    private final Map<UUID, TreeSet<Integer>> picks = new HashMap<>();
    /** The last draw anyone saw, for the boards; null before the first. */
    private int[] lastDraw;
    private String lastPlayer;

    KenoGame(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    TreeSet<Integer> picks(Player p) {
        return picks.computeIfAbsent(p.getUniqueId(), k -> new TreeSet<>());
    }

    long bet(Player p) {
        return plugin.chips().get(p);
    }

    void changeBet(Player p, int by) {
        plugin.chips().step(p, by);
    }

    /** Marks or unmarks a number; false when the card is full. */
    boolean toggle(Player p, int number) {
        TreeSet<Integer> s = picks(p);
        if (s.remove(number)) return true;
        if (s.size() >= Keno.MAX_PICKS) return false;
        s.add(number);
        return true;
    }

    private final Map<UUID, Integer> quickCount = new HashMap<>();

    /** How many numbers quick pick marks for the player: 5 until they change it. */
    int quickCount(Player p) {
        return quickCount.getOrDefault(p.getUniqueId(), 5);
    }

    /** One more for quick pick, going round from 10 to 1. */
    int nextQuickCount(Player p) {
        int n = quickCount(p) % Keno.MAX_PICKS + 1;
        quickCount.put(p.getUniqueId(), n);
        return n;
    }

    /** Marks {@code count} numbers at random, replacing the card. */
    void quickPick(Player p, int count) {
        TreeSet<Integer> s = picks(p);
        s.clear();
        for (int n : Keno.draw(random)) {
            if (s.size() == count) break;
            s.add(n);
        }
    }

    /** A game in play: the bet is taken and the draw decided. */
    final class Play {
        final Player player;
        final long bet;
        final TreeSet<Integer> marks;
        final int[] drawn;
        private boolean settled;
        boolean deposited;

        private Play(Player player, long bet, TreeSet<Integer> marks, int[] drawn) {
            this.player = player;
            this.bet = bet;
            this.marks = marks;
            this.drawn = drawn;
        }

        int hits() {
            return Keno.hits(marks, drawn);
        }

        /** Pays once; safe to call again and after the player has left. */
        void settle() {
            if (settled) return;
            settled = true;
            int hits = hits();
            long paid = Keno.payout(bet, marks.size(), hits);
            deposited = plugin.payout(player, "keno", bet, paid);
            lastDraw = drawn;
            lastPlayer = player.getName();
            if (!deposited || !player.isOnline()) return;
            Lang lang = plugin.lang();
            var hit = Lang.tag("hits", hits);
            var of = Lang.tag("picks", marks.size());
            if (paid > 0) {
                lang.send(player, "keno.win", hit, of, Lang.tag("amount", plugin.money().format(paid)),
                        lang.money(player, bet, paid, v -> plugin.money().format(v)));
                player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
            } else {
                lang.send(player, "keno.lose", hit, of, lang.money(player, bet, 0, v -> plugin.money().format(v)));
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
            }
        }
    }

    /** Takes the bet and draws, or says why not and returns null. */
    Play start(Player p) {
        TreeSet<Integer> marks = picks(p);
        if (marks.isEmpty()) {
            plugin.lang().send(p, "keno.no-picks");
            return null;
        }
        long bet = bet(p);
        if (!plugin.stake(p, bet)) {
            if (!plugin.limits().justRefused(p)) plugin.lang().send(p, "no-money", Lang.tag("bet", plugin.money().format(bet)));
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.5f);
            return null;
        }
        return new Play(p, bet, new TreeSet<>(marks), Keno.draw(random));
    }

    int[] lastDraw() {
        return lastDraw;
    }

    String lastPlayer() {
        return lastPlayer;
    }

    void forget(Player p) {
        picks.remove(p.getUniqueId());
    }
}
