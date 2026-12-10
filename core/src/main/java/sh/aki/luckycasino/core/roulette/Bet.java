package sh.aki.luckycasino.core.roulette;

import java.util.Locale;

/**
 * A place on the layout. Straight bets name one number; the outside bets cover 12 or 18 numbers.
 * Zero loses every outside bet.
 */
public record Bet(Type type, int number) {
    public enum Type {
        STRAIGHT(35), RED(1), BLACK(1), ODD(1), EVEN(1), LOW(1), HIGH(1),
        DOZEN_1(2), DOZEN_2(2), DOZEN_3(2), COLUMN_1(2), COLUMN_2(2), COLUMN_3(2);

        /** Win per unit bet, the bet itself returned on top. */
        public final int pays;

        Type(int pays) {
            this.pays = pays;
        }
    }

    public Bet {
        if (type == Type.STRAIGHT ? number < 0 || number > 36 : number != 0) throw new IllegalArgumentException(type + " " + number);
    }

    public static Bet straight(int n) {
        return new Bet(Type.STRAIGHT, n);
    }

    public static Bet of(Type type) {
        return new Bet(type, 0);
    }

    public boolean covers(int n) {
        if (type == Type.STRAIGHT) return n == number;
        if (n == 0) return false;
        return switch (type) {
            case RED -> Wheel.red(n);
            case BLACK -> Wheel.black(n);
            case ODD -> n % 2 == 1;
            case EVEN -> n % 2 == 0;
            case LOW -> n <= 18;
            case HIGH -> n >= 19;
            case DOZEN_1 -> n <= 12;
            case DOZEN_2 -> n >= 13 && n <= 24;
            case DOZEN_3 -> n >= 25;
            // Columns run along the layout: 1, 4, 7 ... 34 is the first.
            case COLUMN_1 -> n % 3 == 1;
            case COLUMN_2 -> n % 3 == 2;
            case COLUMN_3 -> n % 3 == 0;
            case STRAIGHT -> false;
        };
    }

    /** What {@code amount} on this bet gets back when {@code n} comes up, bet included (0 when it loses). */
    public long payout(long amount, int n) {
        return covers(n) ? Math.multiplyExact(amount, type.pays + 1) : 0;
    }

    /** Short name for commands and saved bets, such as "17" or "red". */
    public String id() {
        return type == Type.STRAIGHT ? Integer.toString(number) : type.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static Bet parse(String id) {
        String s = id.trim().toLowerCase(Locale.ROOT);
        if (s.matches("\\d{1,2}")) return straight(Integer.parseInt(s));
        return of(Type.valueOf(s.toUpperCase(Locale.ROOT).replace('-', '_')));
    }
}
