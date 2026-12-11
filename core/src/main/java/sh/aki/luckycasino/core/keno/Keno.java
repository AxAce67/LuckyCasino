package sh.aki.luckycasino.core.keno;

import java.util.Arrays;
import java.util.Collection;
import java.util.random.RandomGenerator;

/**
 * Keno on a 40-number board: the player marks 1 to 10 numbers, 10 are drawn, and the pay depends on how many
 * marks were drawn. Every pick count returns between 88% and 92% of what is bet.
 */
public final class Keno {
    private Keno() {}

    public static final int NUMBERS = 40, DRAWN = 10, MAX_PICKS = 10;

    /** PAYS[picks][hits]: what a win pays, in tenths of the bet, counting the bet itself; 0 loses. */
    private static final long[][] PAYS = new long[MAX_PICKS + 1][];

    static {
        pays(1, 1, 36);
        pays(2, 2, 155);
        pays(3, 2, 20, 3, 520);
        pays(4, 2, 10, 3, 100, 4, 1250);
        pays(5, 3, 20, 4, 430, 5, 8500);
        pays(6, 3, 10, 4, 140, 5, 1500, 6, 30000);
        pays(7, 4, 80, 5, 420, 6, 5500, 7, 150000);
        pays(8, 4, 20, 5, 220, 6, 1900, 7, 38000, 8, 1000000);
        pays(9, 5, 160, 6, 800, 7, 8000, 8, 160000, 9, 1000000);
        pays(10, 0, 20, 5, 90, 6, 360, 7, 2500, 8, 30000, 9, 300000, 10, 1000000);
    }

    private static void pays(int picks, long... hitsAndPay) {
        PAYS[picks] = new long[picks + 1];
        for (int i = 0; i < hitsAndPay.length; i += 2) PAYS[picks][(int) hitsAndPay[i]] = hitsAndPay[i + 1];
    }

    /** What a win pays for this many hits, in tenths of the bet. */
    public static long tenths(int picks, int hits) {
        if (picks < 1 || picks > MAX_PICKS) throw new IllegalArgumentException("picks " + picks);
        return PAYS[picks][hits];
    }

    /** What a bet gets back, rounded down. */
    public static long payout(long bet, int picks, int hits) {
        return Math.multiplyExact(bet, tenths(picks, hits)) / 10;
    }

    /** The draw: {@link #DRAWN} different numbers from 1 to {@link #NUMBERS}, in the order they come out. */
    public static int[] draw(RandomGenerator random) {
        int[] all = new int[NUMBERS];
        for (int i = 0; i < NUMBERS; i++) all[i] = i + 1;
        for (int i = 0; i < DRAWN; i++) {
            int j = i + random.nextInt(NUMBERS - i);
            int t = all[i];
            all[i] = all[j];
            all[j] = t;
        }
        return Arrays.copyOf(all, DRAWN);
    }

    public static int hits(Collection<Integer> picks, int[] drawn) {
        int n = 0;
        for (int d : drawn) if (picks.contains(d)) n++;
        return n;
    }

    /** Chance of exactly {@code hits} of {@code picks} marks being drawn. */
    public static double chance(int picks, int hits) {
        return choose(picks, hits) * choose(NUMBERS - picks, DRAWN - hits) / choose(NUMBERS, DRAWN);
    }

    /** The share of what is bet that comes back, for this many picks. */
    public static double returned(int picks) {
        double r = 0;
        for (int h = 0; h <= picks; h++) r += chance(picks, h) * tenths(picks, h) / 10.0;
        return r;
    }

    private static double choose(int n, int k) {
        if (k < 0 || k > n) return 0;
        double r = 1;
        for (int i = 1; i <= k; i++) r = r * (n - k + i) / i;
        return r;
    }
}
