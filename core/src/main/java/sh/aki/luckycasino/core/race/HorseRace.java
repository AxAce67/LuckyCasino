package sh.aki.luckycasino.core.race;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import sh.aki.luckycasino.core.Wager;

/**
 * A horse race: five horses at fixed odds. Each horse's chance of winning is set so that every bet keeps the same
 * share for the house; the rest of the field finishes in an order drawn the same way among the horses left.
 */
public final class HorseRace {
    private HorseRace() {}

    /** What a win pays to one, horse by horse. */
    public static final int[] ODDS = {2, 3, 4, 5, 7};
    public static final int HORSES = ODDS.length;

    /** Each horse's chance of winning. */
    public static double chance(int horse) {
        double sum = 0;
        for (int o : ODDS) sum += 1.0 / (o + 1);
        return 1.0 / (ODDS[horse] + 1) / sum;
    }

    /** The share of every bet the house keeps. */
    public static double edge() {
        return 1 - chance(0) * (ODDS[0] + 1);
    }

    /** A race's finishing order: horse numbers from 0, the winner first. */
    public record Result(int[] order) {
        public int winner() {
            return order[0];
        }

        /** Where a horse finished, 0 for first. */
        public int place(int horse) {
            for (int i = 0; i < order.length; i++) if (order[i] == horse) return i;
            throw new IllegalArgumentException("no horse " + horse);
        }
    }

    public static Result run(RandomGenerator random) {
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < HORSES; i++) left.add(i);
        int[] order = new int[HORSES];
        for (int k = 0; k < HORSES; k++) {
            double total = 0;
            for (int h : left) total += chance(h);
            double x = random.nextDouble() * total;
            int pick = left.getLast();
            for (int h : left) {
                x -= chance(h);
                if (x < 0) {
                    pick = h;
                    break;
                }
            }
            order[k] = pick;
            left.remove(Integer.valueOf(pick));
        }
        return new Result(order);
    }

    /** A bet on one horse to win. */
    public record Bet(int horse) implements Wager<Result> {
        public Bet {
            if (horse < 0 || horse >= HORSES) throw new IllegalArgumentException("no horse " + horse);
        }

        @Override
        public String id() {
            return "horse-" + (horse + 1);
        }

        @Override
        public long payout(long amount, Result r) {
            return r.winner() == horse ? Math.multiplyExact(amount, ODDS[horse] + 1) : 0;
        }
    }
}
