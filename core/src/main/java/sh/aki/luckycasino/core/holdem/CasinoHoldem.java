package sh.aki.luckycasino.core.holdem;

import java.util.ArrayList;
import java.util.List;
import sh.aki.luckycasino.core.blackjack.Card;

/**
 * Casino hold'em against the dealer. The player antes, sees two cards and the flop, then folds
 * (losing the ante) or calls with twice the ante. The dealer needs a pair of fours or better to
 * qualify: if not, the ante is paid by the table below and the call comes back. Otherwise the better
 * hand wins: the ante by the table and the call even money.
 */
public final class CasinoHoldem {
    private CasinoHoldem() {}

    public enum Outcome { FOLD, NOT_QUALIFIED, WIN, PUSH, LOSE }

    /** What came of a hand, and what goes back to the player (bets included). */
    public record Result(Outcome outcome, PokerHand.Value player, PokerHand.Value dealer, long back) {}

    /** Ante pays by the player's hand: 100 to 1 for a royal flush down to even money. */
    public static int antePays(PokerHand.Category c) {
        return switch (c) {
            case ROYAL_FLUSH -> 100;
            case STRAIGHT_FLUSH -> 20;
            case FOUR_OF_A_KIND -> 10;
            case FULL_HOUSE -> 3;
            case FLUSH -> 2;
            default -> 1;
        };
    }

    public static boolean qualifies(PokerHand.Value dealer) {
        return dealer.category().ordinal() > PokerHand.Category.PAIR.ordinal()
                || dealer.category() == PokerHand.Category.PAIR && dealer.pairRank() >= 4;
    }

    /**
     * Settles a hand. {@code called} false is a fold; the call is twice the ante.
     */
    public static Result settle(List<Card> hole, List<Card> dealerHole, List<Card> board, long ante, boolean called) {
        List<Card> p = new ArrayList<>(hole), d = new ArrayList<>(dealerHole);
        p.addAll(board);
        d.addAll(board);
        PokerHand.Value pv = PokerHand.best(p), dv = PokerHand.best(d);
        if (!called) return new Result(Outcome.FOLD, pv, dv, 0);
        long call = 2 * ante;
        long anteWin = ante + Math.multiplyExact(ante, antePays(pv.category()));
        if (!qualifies(dv)) return new Result(Outcome.NOT_QUALIFIED, pv, dv, anteWin + call);
        int cmp = pv.compareTo(dv);
        if (cmp > 0) return new Result(Outcome.WIN, pv, dv, anteWin + 2 * call);
        if (cmp == 0) return new Result(Outcome.PUSH, pv, dv, ante + call);
        return new Result(Outcome.LOSE, pv, dv, 0);
    }
}
