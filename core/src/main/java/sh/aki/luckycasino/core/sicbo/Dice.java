package sh.aki.luckycasino.core.sicbo;

import java.util.random.RandomGenerator;

/** Three dice. */
public record Dice(int a, int b, int c) {
    public Dice {
        for (int d : new int[] {a, b, c}) if (d < 1 || d > 6) throw new IllegalArgumentException("die " + d);
    }

    public static Dice roll(RandomGenerator random) {
        return new Dice(random.nextInt(6) + 1, random.nextInt(6) + 1, random.nextInt(6) + 1);
    }

    public int total() {
        return a + b + c;
    }

    public boolean triple() {
        return a == b && b == c;
    }

    /** How many dice show {@code n}. */
    public int count(int n) {
        return (a == n ? 1 : 0) + (b == n ? 1 : 0) + (c == n ? 1 : 0);
    }

    public int[] values() {
        return new int[] {a, b, c};
    }
}
