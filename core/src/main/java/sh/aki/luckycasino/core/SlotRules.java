package sh.aki.luckycasino.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * A slot machine: reel strips and a pay table, read along the middle line.
 * The result is decided by {@link #spin}; any animation only shows it.
 */
public final class SlotRules {
    /** Above this many stop combinations the exact return is not counted. */
    private static final long MAX_COMBINATIONS = 50_000_000L;

    private final List<List<String>> reels;
    private final List<Pay> pays;

    public SlotRules(List<List<String>> reels, List<Pay> pays) {
        if (reels.isEmpty()) throw new IllegalArgumentException("no reels");
        for (List<String> reel : reels) {
            if (reel.isEmpty()) throw new IllegalArgumentException("empty reel");
        }
        for (Pay pay : pays) {
            if (pay.pattern().size() != reels.size()) {
                throw new IllegalArgumentException("pay " + pay.pattern() + " needs " + reels.size() + " symbols");
            }
        }
        this.reels = reels.stream().map(List::copyOf).toList();
        this.pays = List.copyOf(pays);
    }

    public List<List<String>> reels() {
        return reels;
    }

    public List<Pay> pays() {
        return pays;
    }

    /** Every symbol on the reels, in the order first seen. */
    public Set<String> symbols() {
        Set<String> out = new LinkedHashSet<>();
        reels.forEach(out::addAll);
        return out;
    }

    /** Symbol on {@code reel} at {@code stop + offset}, wrapping around the strip. */
    public String symbolAt(int reel, int stop, int offset) {
        List<String> strip = reels.get(reel);
        return strip.get(Math.floorMod(stop + offset, strip.size()));
    }

    public Spin spin(RandomGenerator random) {
        int[] stops = new int[reels.size()];
        for (int i = 0; i < stops.length; i++) stops[i] = random.nextInt(reels.get(i).size());
        return result(stops);
    }

    public Spin result(int[] stops) {
        List<String> line = new ArrayList<>(stops.length);
        for (int i = 0; i < stops.length; i++) line.add(symbolAt(i, stops[i], 0));
        Pay pay = payFor(line);
        return new Spin(stops.clone(), List.copyOf(line), pay);
    }

    /** The first pay in the table that matches, or null. */
    public Pay payFor(List<String> line) {
        for (Pay pay : pays) {
            if (pay.matches(line)) return pay;
        }
        return null;
    }

    /** Exact odds over every stop combination. */
    public Odds odds() {
        long combos = 1;
        for (List<String> reel : reels) {
            combos = Math.multiplyExact(combos, reel.size());
            if (combos > MAX_COMBINATIONS) throw new IllegalStateException("too many stop combinations to count");
        }
        long[] hits = new long[pays.size()];
        int[] stops = new int[reels.size()];
        long paid = 0;
        long wins = 0;
        List<String> line = new ArrayList<>(reels.size());
        for (int i = 0; i < reels.size(); i++) line.add(null);
        for (long n = 0; n < combos; n++) {
            for (int i = 0; i < stops.length; i++) line.set(i, reels.get(i).get(stops[i]));
            for (int p = 0; p < pays.size(); p++) {
                if (pays.get(p).matches(line)) {
                    hits[p]++;
                    paid += pays.get(p).multiplier();
                    wins++;
                    break;
                }
            }
            for (int i = stops.length - 1; i >= 0; i--) {
                if (++stops[i] < reels.get(i).size()) break;
                stops[i] = 0;
            }
        }
        return new Odds(combos, (double) paid / combos, (double) wins / combos, hits);
    }

    public record Spin(int[] stops, List<String> line, Pay pay) {
        public long multiplier() {
            return pay == null ? 0 : pay.multiplier();
        }

        public boolean won() {
            return pay != null;
        }
    }

    /** Pattern tokens: a symbol, {@code *} for any, or {@code a|b} for either. */
    public record Pay(List<String> pattern, long multiplier, boolean jackpot) {
        public Pay {
            pattern = List.copyOf(pattern);
            if (multiplier <= 0) throw new IllegalArgumentException("multiplier must be positive");
        }

        public static Pay parse(String pattern, long multiplier, boolean jackpot) {
            return new Pay(List.of(pattern.trim().split("\\s+")), multiplier, jackpot);
        }

        public boolean matches(List<String> line) {
            for (int i = 0; i < pattern.size(); i++) {
                String token = pattern.get(i);
                if (token.equals("*")) continue;
                if (!List.of(token.split("\\|")).contains(line.get(i))) return false;
            }
            return true;
        }
    }

    /**
     * @param returnRate paid out per unit bet, e.g. 0.95
     * @param hitRate    share of spins that pay anything
     * @param hits       how many combinations land on each pay, in table order
     */
    public record Odds(long combinations, double returnRate, double hitRate, long[] hits) {
        public double chance(int pay) {
            return (double) hits[pay] / combinations;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SlotRules r && reels.equals(r.reels) && pays.equals(r.pays);
    }

    @Override
    public int hashCode() {
        return Objects.hash(reels, pays);
    }
}
