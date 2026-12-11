package sh.aki.luckycasino.core.craps;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import sh.aki.luckycasino.core.Wager;

/**
 * A craps bet, as on a casino layout.
 *
 * <ul>
 *   <li>Pass and don't pass go down on the come-out roll and stay until the point is made or a seven comes.</li>
 *   <li>Come and don't come are the same bets made once there is a point: the next roll that sets a number moves
 *   the bet to that number ({@link #after}), where it waits for the number or a seven.</li>
 *   <li>Odds go behind a pass or don't pass bet once the point is set and pay the true odds: no house edge.
 *   Pass odds go up to 3, 4 and 5 times the line bet on 4 and 10, 5 and 9, 6 and 8; don't pass odds up to 6 times.</li>
 *   <li>Place bets (4, 5, 6, 8, 9, 10) work only once there is a point; big 6 and big 8 and the hardways work on
 *   every roll. The rest are one-roll bets.</li>
 * </ul>
 * Bets of the wrong size for their odds are paid rounded down, as a casino does.
 */
public record CrapsBet(Type type, int number) implements Wager<Craps.Roll> {
    public enum Type {
        PASS, DONT_PASS, COME, DONT_COME, PASS_ODDS, DONT_PASS_ODDS, FIELD, PLACE, BIG, HARD, ANY_SEVEN, ANY_CRAPS, YO, ACES, ACE_DEUCE, BOXCARS
    }

    public CrapsBet {
        boolean ok = switch (type) {
            case PLACE, PASS_ODDS, DONT_PASS_ODDS -> Craps.isPoint(number);
            case COME, DONT_COME -> number == 0 || Craps.isPoint(number);
            case BIG -> number == 6 || number == 8;
            case HARD -> number == 4 || number == 6 || number == 8 || number == 10;
            default -> number == 0;
        };
        if (!ok) throw new IllegalArgumentException(type + " " + number);
    }

    public static CrapsBet of(Type type) {
        return new CrapsBet(type, 0);
    }

    /** Every bet a player puts down themselves, in the order of the layout (not odds, nor come bets moved to a number). */
    public static List<CrapsBet> all() {
        List<CrapsBet> out = new ArrayList<>();
        out.add(of(Type.PASS));
        out.add(of(Type.DONT_PASS));
        out.add(of(Type.COME));
        out.add(of(Type.DONT_COME));
        out.add(of(Type.FIELD));
        for (int n : new int[] {4, 5, 6, 8, 9, 10}) out.add(new CrapsBet(Type.PLACE, n));
        out.add(new CrapsBet(Type.BIG, 6));
        out.add(new CrapsBet(Type.BIG, 8));
        for (int n : new int[] {4, 6, 8, 10}) out.add(new CrapsBet(Type.HARD, n));
        for (Type t : new Type[] {Type.ANY_SEVEN, Type.ANY_CRAPS, Type.YO, Type.ACES, Type.ACE_DEUCE, Type.BOXCARS}) out.add(of(t));
        return out;
    }

    @Override
    public String id() {
        String t = type.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return number == 0 ? t : t + "-" + number;
    }

    /** What the bet pays to one, as "numerator:denominator" ("7:6"). */
    public String pays() {
        return switch (type) {
            case PASS, DONT_PASS, COME, DONT_COME, FIELD, BIG -> "1:1";
            case PASS_ODDS -> number == 4 || number == 10 ? "2:1" : number == 5 || number == 9 ? "3:2" : "6:5";
            case DONT_PASS_ODDS -> number == 4 || number == 10 ? "1:2" : number == 5 || number == 9 ? "2:3" : "5:6";
            case PLACE -> number == 4 || number == 10 ? "9:5" : number == 5 || number == 9 ? "7:5" : "7:6";
            case HARD -> number == 4 || number == 10 ? "7:1" : "9:1";
            case ANY_SEVEN -> "4:1";
            case ANY_CRAPS -> "7:1";
            case YO, ACE_DEUCE -> "15:1";
            case ACES, BOXCARS -> "30:1";
        };
    }

    /** The most odds behind a line bet of {@code line} on this point. */
    public static long maxOdds(Type odds, int point, long line) {
        if (odds == Type.DONT_PASS_ODDS) return Math.multiplyExact(line, 6);
        return Math.multiplyExact(line, point == 4 || point == 10 ? 3 : point == 5 || point == 9 ? 4 : 5);
    }

    /** Pass and come bets can't be taken back once they have a point: the player has the edge from there. */
    @Override
    public boolean locks() {
        return type == Type.PASS || type == Type.COME;
    }

    @Override
    public boolean stays(Craps.Roll r) {
        int t = r.total();
        return switch (type) {
            case PASS, DONT_PASS -> r.comeOut() ? Craps.isPoint(t) : t != r.point() && t != 7;
            case COME, DONT_COME -> number == 0 ? Craps.isPoint(t) : t != number && t != 7;
            case PASS_ODDS, DONT_PASS_ODDS -> t != number && t != 7;
            case PLACE -> r.comeOut() || t != number && t != 7;
            case BIG, HARD -> t != number && t != 7;
            default -> false;
        };
    }

    /** The bet after a roll that leaves it up: a come bet moves to the number rolled. */
    public CrapsBet after(Craps.Roll r) {
        if ((type == Type.COME || type == Type.DONT_COME) && number == 0 && Craps.isPoint(r.total())) return new CrapsBet(type, r.total());
        return this;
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
            case COME -> number == 0 ? (t == 7 || t == 11 ? 2 * amount : 0) : t == number ? 2 * amount : 0;
            case DONT_COME -> {
                if (number == 0) yield t == 2 || t == 3 ? 2 * amount : t == 12 ? amount : 0;
                yield t == 7 ? 2 * amount : 0;
            }
            case PASS_ODDS -> t == number ? amount + odds(amount) : 0;
            case DONT_PASS_ODDS -> t == 7 ? amount + odds(amount) : 0;
            case FIELD -> t == 2 ? 3 * amount : t == 12 ? 4 * amount : t == 3 || t == 4 || t == 9 || t == 10 || t == 11 ? 2 * amount : 0;
            case PLACE -> t == number ? amount + odds(amount) : 0;
            case BIG -> t == number ? 2 * amount : 0;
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
