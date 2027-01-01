package sh.aki.luckycasino.core.blackjack;

import java.util.List;
import java.util.random.RandomGenerator;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Action;

/**
 * The textbook play for six decks, dealer standing on soft 17, doubling after a split. Close enough
 * for other rules to measure what a careful player loses.
 */
public final class BasicStrategy {
    private BasicStrategy() {}

    public static Action decide(BlackjackRound r) {
        Hand h = r.current();
        int up = r.dealer().cards().getFirst().points();
        int u = up == 1 ? 11 : up;
        var allowed = r.allowed();
        List<Card> c = h.cards();
        if (allowed.contains(Action.SPLIT)) {
            int p = c.get(0).points();
            boolean split = switch (p) {
                case 1, 8 -> true;
                case 2, 3, 7 -> u <= 7;
                case 4 -> u == 5 || u == 6;
                case 6 -> u <= 6;
                case 9 -> u <= 9 && u != 7;
                default -> false;
            };
            if (split) return Action.SPLIT;
        }
        int t = h.total();
        boolean canDouble = allowed.contains(Action.DOUBLE);
        if (h.soft() && t <= 21) {
            if (t >= 19) return Action.STAND;
            if (t == 18) {
                if (u >= 3 && u <= 6) return canDouble ? Action.DOUBLE : Action.STAND;
                return u <= 8 ? Action.STAND : Action.HIT;
            }
            int low = switch (t) {
                case 13, 14 -> 5;
                case 15, 16 -> 4;
                default -> 3;
            };
            return u >= low && u <= 6 && canDouble ? Action.DOUBLE : Action.HIT;
        }
        if (t >= 17) return Action.STAND;
        if (t >= 13) return u <= 6 ? Action.STAND : Action.HIT;
        if (t == 12) return u >= 4 && u <= 6 ? Action.STAND : Action.HIT;
        if (t == 11) return u <= 10 && canDouble ? Action.DOUBLE : Action.HIT;
        if (t == 10) return u <= 9 && canDouble ? Action.DOUBLE : Action.HIT;
        if (t == 9) return u >= 3 && u <= 6 && canDouble ? Action.DOUBLE : Action.HIT;
        return Action.HIT;
    }


    /** Share of the first bet a basic-strategy player loses per round, measured over {@code rounds} rounds. */
    public static double houseEdge(BlackjackRules rules, int rounds, RandomGenerator random) {
        return houseEdge(rules, rounds, random, () -> false);
    }

    /** Returns NaN if cancelled. Never publish an estimate based on a partial sample. */
    public static double houseEdge(BlackjackRules rules, int rounds, RandomGenerator random,
                                   java.util.function.BooleanSupplier cancelled) {
        Shoe shoe = new Shoe(rules.decks(), rules.penetration(), random);
        long first = 0, staked = 0, paid = 0;
        for (int i = 0; i < rounds; i++) {
            if (cancelled.getAsBoolean()) return Double.NaN;
            if (shoe.due()) shoe.shuffle();
            BlackjackRound r = new BlackjackRound(rules, shoe, List.of(100L));
            r.deal();
            first += 100;
            while (!r.playersDone()) r.act(decide(r));
            r.playDealer();
            for (BlackjackRound.Outcome o : r.outcomes()) {
                staked += o.bet();
                paid += o.payout();
            }
        }
        return (double) (staked - paid) / first;
    }
}
