package sh.aki.luckycasino.core.sicbo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import sh.aki.luckycasino.core.Wager;

/**
 * A place on the sic bo layout, with Macau pays. Small, big, odd and even all lose on a triple.
 *
 * @param a the number, total or first die the bet names (0 when it names none)
 * @param b the second die of a combination (0 otherwise)
 */
public record SicBoBet(Type type, int a, int b) implements Wager<Dice> {
    public enum Type { SMALL, BIG, ODD, EVEN, TOTAL, ANY_TRIPLE, TRIPLE, DOUBLE, COMBINATION, SINGLE }

    /** Pays for a total of 4 to 17, per unit. */
    private static final int[] TOTAL_PAYS = {0, 0, 0, 0, 60, 30, 17, 12, 8, 6, 6, 6, 6, 8, 12, 17, 30, 60};

    public SicBoBet {
        boolean ok = switch (type) {
            case SMALL, BIG, ODD, EVEN, ANY_TRIPLE -> a == 0 && b == 0;
            case TOTAL -> a >= 4 && a <= 17 && b == 0;
            case TRIPLE, DOUBLE, SINGLE -> a >= 1 && a <= 6 && b == 0;
            case COMBINATION -> a >= 1 && a < b && b <= 6;
        };
        if (!ok) throw new IllegalArgumentException(type + " " + a + " " + b);
    }

    public static SicBoBet of(Type type) {
        return new SicBoBet(type, 0, 0);
    }

    public static SicBoBet of(Type type, int n) {
        return new SicBoBet(type, n, 0);
    }

    public static SicBoBet combination(int a, int b) {
        return new SicBoBet(Type.COMBINATION, Math.min(a, b), Math.max(a, b));
    }

    /** Every bet on the layout. */
    public static List<SicBoBet> all() {
        List<SicBoBet> out = new ArrayList<>();
        for (Type t : new Type[] {Type.SMALL, Type.BIG, Type.ODD, Type.EVEN, Type.ANY_TRIPLE}) out.add(of(t));
        for (int n = 4; n <= 17; n++) out.add(of(Type.TOTAL, n));
        for (int n = 1; n <= 6; n++) out.add(of(Type.TRIPLE, n));
        for (int n = 1; n <= 6; n++) out.add(of(Type.DOUBLE, n));
        for (int x = 1; x <= 6; x++) for (int y = x + 1; y <= 6; y++) out.add(combination(x, y));
        for (int n = 1; n <= 6; n++) out.add(of(Type.SINGLE, n));
        return out;
    }

    /** Win per unit when the bet wins on {@code d} (singles pay by how many dice match). */
    public int pays(Dice d) {
        return switch (type) {
            case SMALL, BIG, ODD, EVEN -> 1;
            case TOTAL -> TOTAL_PAYS[a];
            case ANY_TRIPLE -> 30;
            case TRIPLE -> 180;
            case DOUBLE -> 10;
            case COMBINATION -> 5;
            case SINGLE -> d.count(a);
        };
    }

    public boolean wins(Dice d) {
        int t = d.total();
        return switch (type) {
            case SMALL -> !d.triple() && t <= 10;
            case BIG -> !d.triple() && t >= 11;
            case ODD -> !d.triple() && t % 2 == 1;
            case EVEN -> !d.triple() && t % 2 == 0;
            case TOTAL -> t == a;
            case ANY_TRIPLE -> d.triple();
            case TRIPLE -> d.triple() && d.a() == a;
            case DOUBLE -> d.count(a) >= 2;
            case COMBINATION -> d.count(a) >= 1 && d.count(b) >= 1;
            case SINGLE -> d.count(a) >= 1;
        };
    }

    @Override
    public long payout(long amount, Dice d) {
        return wins(d) ? Math.multiplyExact(amount, pays(d) + 1) : 0;
    }

    @Override
    public String id() {
        String t = type.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return a == 0 ? t : b == 0 ? t + "-" + a : t + "-" + a + "-" + b;
    }
}
