package sh.aki.luckycasino.core.holdem;

import java.util.ArrayList;
import java.util.List;
import sh.aki.luckycasino.core.blackjack.Card;

/** Poker hand values: the best five of any number of cards, as a number where bigger beats smaller. */
public final class PokerHand {
    private PokerHand() {}

    public enum Category {
        HIGH_CARD, PAIR, TWO_PAIR, THREE_OF_A_KIND, STRAIGHT, FLUSH, FULL_HOUSE, FOUR_OF_A_KIND, STRAIGHT_FLUSH, ROYAL_FLUSH
    }

    /** A hand's value and its five cards. */
    public record Value(long score, Category category, List<Card> best) implements Comparable<Value> {
        @Override
        public int compareTo(Value o) {
            return Long.compare(score, o.score);
        }

        /** Rank of the pair, for "pair of fours or better": 2 to 14. */
        public int pairRank() {
            return (int) (score >> 16 & 0xF);
        }
    }

    /** Aces high: 2 to 14. */
    static int high(Card c) {
        return c.rank() == 1 ? 14 : c.rank();
    }

    /** The best five-card hand among {@code cards} (five to seven of them). */
    public static Value best(List<Card> cards) {
        if (cards.size() < 5) throw new IllegalArgumentException("need five cards");
        Value best = null;
        int n = cards.size();
        int[] idx = new int[5];
        for (idx[0] = 0; idx[0] < n; idx[0]++)
            for (idx[1] = idx[0] + 1; idx[1] < n; idx[1]++)
                for (idx[2] = idx[1] + 1; idx[2] < n; idx[2]++)
                    for (idx[3] = idx[2] + 1; idx[3] < n; idx[3]++)
                        for (idx[4] = idx[3] + 1; idx[4] < n; idx[4]++) {
                            List<Card> five = new ArrayList<>(5);
                            for (int i : idx) five.add(cards.get(i));
                            Value v = five(five);
                            if (best == null || v.score > best.score) best = v;
                        }
        return best;
    }

    /**
     * Five cards. The score is the category, then up to five ranks in the order they count (the
     * set before the kickers), four bits each.
     */
    static Value five(List<Card> cards) {
        int[] count = new int[15];
        boolean flush = true;
        for (Card c : cards) {
            count[high(c)]++;
            if (c.suit() != cards.get(0).suit()) flush = false;
        }
        // Ranks ordered by how many there are, then by rank.
        List<Integer> ranks = new ArrayList<>();
        for (int k = 4; k >= 1; k--) for (int r = 14; r >= 2; r--) if (count[r] == k) ranks.add(r);
        int straightHigh = 0;
        if (ranks.size() == 5) {
            if (ranks.get(0) - ranks.get(4) == 4) straightHigh = ranks.get(0);
            else if (ranks.get(0) == 14 && ranks.get(1) == 5) straightHigh = 5; // the wheel: A-2-3-4-5
        }
        Category cat;
        int first = count[ranks.get(0)];
        if (straightHigh > 0 && flush) cat = straightHigh == 14 ? Category.ROYAL_FLUSH : Category.STRAIGHT_FLUSH;
        else if (first == 4) cat = Category.FOUR_OF_A_KIND;
        else if (first == 3 && ranks.size() == 2) cat = Category.FULL_HOUSE;
        else if (flush) cat = Category.FLUSH;
        else if (straightHigh > 0) cat = Category.STRAIGHT;
        else if (first == 3) cat = Category.THREE_OF_A_KIND;
        else if (first == 2 && ranks.size() == 3) cat = Category.TWO_PAIR;
        else if (first == 2) cat = Category.PAIR;
        else cat = Category.HIGH_CARD;
        long score = cat.ordinal();
        if (straightHigh > 0) {
            score = score << 20 | (long) straightHigh << 16;
        } else {
            for (int i = 0; i < 5; i++) score = score << 4 | (i < ranks.size() ? ranks.get(i) : 0);
        }
        return new Value(score, cat, List.copyOf(cards));
    }
}
