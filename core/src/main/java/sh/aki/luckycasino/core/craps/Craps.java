package sh.aki.luckycasino.core.craps;

import java.util.random.RandomGenerator;

/** Craps: two dice, and the point that a come-out roll of 4, 5, 6, 8, 9 or 10 sets. */
public final class Craps {
    private Craps() {}

    /** A roll of the dice, with the point as it was before the roll (0: a come-out roll). */
    public record Roll(int a, int b, int point) {
        public Roll {
            if (a < 1 || a > 6 || b < 1 || b > 6) throw new IllegalArgumentException("dice are 1 to 6");
            if (point != 0 && !isPoint(point)) throw new IllegalArgumentException("no such point " + point);
        }

        public int total() {
            return a + b;
        }

        public boolean comeOut() {
            return point == 0;
        }

        public boolean hard() {
            return a == b;
        }

        /** The point after this roll. */
        public int nextPoint() {
            int t = total();
            if (point == 0) return isPoint(t) ? t : 0;
            return t == point || t == 7 ? 0 : point;
        }
    }

    public static boolean isPoint(int n) {
        return n == 4 || n == 5 || n == 6 || n == 8 || n == 9 || n == 10;
    }

    public static Roll roll(RandomGenerator random, int point) {
        return new Roll(1 + random.nextInt(6), 1 + random.nextInt(6), point);
    }
}
