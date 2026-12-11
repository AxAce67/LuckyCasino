package sh.aki.luckycasino.core.bigsix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.random.RandomGenerator;
import sh.aki.luckycasino.core.Wager;

/**
 * The big six (money) wheel: 54 segments. A bet on a symbol pays what the symbol says: 1, 2, 5, 10
 * or 20 to 1, and 40 to 1 for the joker and the logo.
 */
public final class BigSix {
    private BigSix() {}

    public enum Segment implements Wager<Segment> {
        ONE(1, 24), TWO(2, 15), FIVE(5, 7), TEN(10, 4), TWENTY(20, 2), JOKER(40, 1), LOGO(40, 1);

        public final int pays;
        /** How many of the 54 segments show it. */
        public final int count;

        Segment(int pays, int count) {
            this.pays = pays;
            this.count = count;
        }

        @Override
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        @Override
        public long payout(long amount, Segment s) {
            return s == this ? Math.multiplyExact(amount, pays + 1) : 0;
        }
    }

    /** The segments round the wheel, clockwise from the joker at the top. */
    public static final List<Segment> WHEEL = layout();

    public static int spin(RandomGenerator random) {
        return random.nextInt(WHEEL.size());
    }

    /**
     * Spreads each symbol evenly round the wheel, as real wheels do: the joker and the logo opposite
     * each other, the rarer symbols placed first in the gaps left between the others.
     */
    private static List<Segment> layout() {
        int n = 54;
        Segment[] out = new Segment[n];
        out[0] = Segment.JOKER;
        out[n / 2] = Segment.LOGO;
        Segment[] order = {Segment.TWENTY, Segment.TEN, Segment.FIVE, Segment.TWO};
        for (Segment s : order) {
            double step = (double) n / s.count;
            // Start half a step in from the joker, so symbols sit between the ones placed before.
            for (int k = 0; k < s.count; k++) {
                int want = (int) Math.round(step / 2 + k * step) % n;
                int at = nearestFree(out, want);
                out[at] = s;
            }
        }
        for (int i = 0; i < n; i++) if (out[i] == null) out[i] = Segment.ONE;
        Map<Segment, Integer> check = new EnumMap<>(Segment.class);
        for (Segment s : out) check.merge(s, 1, Integer::sum);
        for (Segment s : Segment.values()) {
            if (check.getOrDefault(s, 0) != s.count) throw new IllegalStateException("big six layout " + check);
        }
        List<Segment> list = new ArrayList<>();
        Collections.addAll(list, out);
        return List.copyOf(list);
    }

    private static int nearestFree(Segment[] out, int want) {
        for (int d = 0; d < out.length; d++) {
            for (int sign : new int[] {1, -1}) {
                int i = Math.floorMod(want + sign * d, out.length);
                if (out[i] == null) return i;
            }
        }
        throw new IllegalStateException("wheel full");
    }
}
