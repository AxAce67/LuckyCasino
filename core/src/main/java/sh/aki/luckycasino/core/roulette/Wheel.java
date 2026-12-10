package sh.aki.luckycasino.core.roulette;

import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/** A European wheel: one zero, the numbers in their real order. */
public final class Wheel {
    /** Pockets clockwise from zero, as on a real wheel. */
    public static final List<Integer> ORDER = List.of(0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23,
            10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26);

    private static final Set<Integer> RED = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);

    private Wheel() {}

    public static boolean red(int n) {
        return RED.contains(n);
    }

    public static boolean black(int n) {
        return n != 0 && !RED.contains(n);
    }

    public static int spin(RandomGenerator random) {
        return random.nextInt(37);
    }

    /** Where {@code n} is on the wheel, 0-36 counting clockwise from zero. */
    public static int pocket(int n) {
        return ORDER.indexOf(n);
    }
}
