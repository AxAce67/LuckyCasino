package sh.aki.luckycasino.core.craps;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import sh.aki.luckycasino.core.Wager;

/**
 * A craps bet. Pass and don't pass go down on the come-out roll and stay until the point is made or a seven
 * comes. Place bets (on 4, 5, 6, 8, 9, 10) work only once there is a point; hardways work on every roll. The
 * rest are one-roll bets. Place bets pay their odds rounded down, as a casino pays a bet of the wrong size.
 */
public record CrapsBet(Type type, int number) implements Wager<Craps.Roll> {
    public enum Type { PASS, DONT_PASS, FIELD, PLACE, HARD, ANY_SEVEN, ANY_CRAPS, YO, ACES, ACE_DEUCE, BOXCARS }

    public CrapsBet {
        boolean ok = switch (type) {
            case PLACE -> Craps.isPoint(number);
            case HARD -> number == 4 || number == 6 || number == 8 || number == 10;
            default -> number == 0;
        };
        if (!ok) throw new IllegalArgumentException(type + " " + number);
    }

    public static CrapsBet of(Type type) {
        return new CrapsBet(type, 0);
    }

    /** Every bet, in the order of the layout. */
    public static List<CrapsBet> all() {
        List<CrapsBet> out = new ArrayList<>();
        out.add(of(Type.PASS));
        out.add(of(Type.DONT_PASS));
        out.add(of(Type.FIELD));
        for (int n : new int[] {4, 5, 6, 8, 9, 10}) out.add(new CrapsBet(Type.PLACE, n));
        for (int n : new int[] {4, 6, 8, 10}) out.add(new CrapsBet(Type.HARD, n));
        for (Type t : new Type[] {Type.ANY_SEVEN, Type.ANY_CRAPS, Type.YO, Type.ACES, Type.ACE_DEUCE, Type.BOXCARS}) out.add(of(t));
        return out;
    }

    @Override
    public String id() {
        String t = type.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return number == 0 ? t : t + "-" + number;
    }

    /** What the bet pays to one, as "numerator:denominator" ("7:6"); the field shows its 1 to 1. */
    public String pays() {
        return switch (type) {
            case PASS, DONT_PASS, FIELD -> "1:1";
            case PLACE -> number == 4 || number == 10 ? "9:5" : number == 5 || number == 9 ? "7:5" : "7:6";
            case HARD -> number == 4 || number == 10 ? "7:1" : "9:1";
            case ANY_SEVEN -> "4:1";
            case ANY_CRAPS -> "7:1";
            case YO, ACE_DEUCE -> "15:1";
            case ACES, BOXCARS -> "30:1";
        };
    }

    @Override
    public boolean stays(Craps.Roll r) {
        int t = r.total();
        return switch (type) {
            case PASS -> r.comeOut() ? Craps.isPoint(t) : t != r.point() && t != 7;
            case DONT_PASS -> r.comeOut() ? Craps.isPoint(t) : t != r.point() && t != 7;
            case PLACE -> r.comeOut() || t != number && t != 7;
            case HARD -> t != number && t != 7;
            default -> false;
        };
    }

    @Override
    public long payout(long amount, Craps.Roll r) {
        if (stays(r)) return 0;
        int t = r.total();
        return switch (type) {
            case PASS -> (r.comeOut() ? t == 7 || t == 11 : t == r.point()) ? 2 * amount : 0;
            case DONT_PASS -> {
                if (r.comeOut()) yield t == 2 || t == 3 ? 2 * amount : t == 12 ? amount : 0;
                yield t == 7 ? 2 * amount : 0;
            }
            case FIELD -> t == 2 ? 3 * amount : t == 12 ? 4 * amount : t == 3 || t == 4 || t == 9 || t == 10 || t == 11 ? 2 * amount : 0;
            case PLACE -> t == number ? amount + odds(amount) : 0;
            case HARD -> t == number && r.hard() ? amount + odds(amount) : 0;
            case ANY_SEVEN -> t == 7 ? 5 * amount : 0;
            case ANY_CRAPS -> t == 2 || t == 3 || t == 12 ? 8 * amount : 0;
            case YO -> t == 11 ? 16 * amount : 0;
            case ACES -> t == 2 ? 31 * amount : 0;
            case ACE_DEUCE -> t == 3 ? 16 * amount : 0;
            case BOXCARS -> t == 12 ? 31 * amount : 0;
        };
    }

    /** The winnings at this bet's odds, rounded down. */
    private long odds(long amount) {
        String[] p = pays().split(":");
        return Math.multiplyExact(amount, Long.parseLong(p[0])) / Long.parseLong(p[1]);
    }
}
