package sh.aki.luckycasino.core.blackjack;

/**
 * @param decks              decks in the shoe
 * @param penetration        share of the shoe dealt before a reshuffle
 * @param dealerHitsSoft17   the dealer draws on soft 17 (worse for players)
 * @param blackjackNumerator blackjack pays numerator/denominator times the bet, usually 3:2
 * @param doubleAfterSplit   a split hand may double
 * @param maxHands           hands one player can have by splitting
 */
public record BlackjackRules(int decks, double penetration, boolean dealerHitsSoft17,
                             int blackjackNumerator, int blackjackDenominator,
                             boolean doubleAfterSplit, int maxHands) {
    public static final BlackjackRules STANDARD = new BlackjackRules(6, 0.75, false, 3, 2, true, 4);

    public BlackjackRules {
        if (blackjackNumerator < 1 || blackjackDenominator < 1) throw new IllegalArgumentException("blackjack pay must be positive");
        if (maxHands < 1 || maxHands > 4) throw new IllegalArgumentException("max hands must be 1-4");
    }

    /** What a winning blackjack pays on top of the returned bet. */
    public long blackjackWin(long bet) {
        return Math.multiplyExact(bet, blackjackNumerator) / blackjackDenominator;
    }
}
