package sh.aki.luckycasino.core.holdem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import sh.aki.luckycasino.core.blackjack.Card;

class HoldemTest {
    /** "as kd 10h": rank then suit letter. */
    static List<Card> cards(String s) {
        List<Card> out = new ArrayList<>();
        for (String t : s.split(" ")) {
            String r = t.substring(0, t.length() - 1);
            int rank = switch (r) {
                case "a" -> 1;
                case "j" -> 11;
                case "q" -> 12;
                case "k" -> 13;
                default -> Integer.parseInt(r);
            };
            Card.Suit suit = switch (t.charAt(t.length() - 1)) {
                case 's' -> Card.Suit.SPADES;
                case 'h' -> Card.Suit.HEARTS;
                case 'd' -> Card.Suit.DIAMONDS;
                default -> Card.Suit.CLUBS;
            };
            out.add(new Card(rank, suit));
        }
        return out;
    }

    static PokerHand.Category cat(String s) {
        return PokerHand.best(cards(s)).category();
    }

    @Test
    void categories() {
        assertEquals(PokerHand.Category.ROYAL_FLUSH, cat("as ks qs js 10s 2d 3c"));
        assertEquals(PokerHand.Category.STRAIGHT_FLUSH, cat("9h 8h 7h 6h 5h ad ac"));
        assertEquals(PokerHand.Category.FOUR_OF_A_KIND, cat("7s 7h 7d 7c 2s 3s 4s"));
        assertEquals(PokerHand.Category.FULL_HOUSE, cat("7s 7h 7d 2c 2s 3s 4d"));
        assertEquals(PokerHand.Category.FLUSH, cat("as 9s 7s 4s 2s kd kc"));
        assertEquals(PokerHand.Category.STRAIGHT, cat("ad 2s 3h 4c 5d 9c 9h"));
        assertEquals(PokerHand.Category.THREE_OF_A_KIND, cat("qs qh qd 2c 7s 9d 3h"));
        assertEquals(PokerHand.Category.TWO_PAIR, cat("qs qh 2d 2c 7s 9d 3h"));
        assertEquals(PokerHand.Category.PAIR, cat("qs qh 4d 2c 7s 9d 3h"));
        assertEquals(PokerHand.Category.HIGH_CARD, cat("qs jh 4d 2c 7s 9d 3h"));
    }

    @Test
    void kickersAndWheel() {
        PokerHand.Value a = PokerHand.best(cards("as ah kd 7c 4s 3d 2h"));
        PokerHand.Value b = PokerHand.best(cards("as ah qd 7c 4s 3d 2h"));
        assertTrue(a.compareTo(b) > 0);
        PokerHand.Value wheel = PokerHand.best(cards("ad 2s 3h 4c 5d"));
        PokerHand.Value six = PokerHand.best(cards("6d 2s 3h 4c 5d"));
        assertTrue(six.compareTo(wheel) > 0);
    }

    @Test
    void dealerQualifiesWithFoursOrBetter() {
        assertFalse(CasinoHoldem.qualifies(PokerHand.best(cards("3s 3h kd 9c 7s"))));
        assertTrue(CasinoHoldem.qualifies(PokerHand.best(cards("4s 4h kd 9c 7s"))));
        assertTrue(CasinoHoldem.qualifies(PokerHand.best(cards("2s 2h kd kc 7s"))));
    }

    @Test
    void settling() {
        List<Card> board = cards("ks 9d 5c 2h 7s");
        // Player pairs kings, dealer has ace high: no qualify, ante paid 1:1, call back.
        CasinoHoldem.Result r = CasinoHoldem.settle(cards("kh 3d"), cards("ac 8d"), board, 10, true);
        assertEquals(CasinoHoldem.Outcome.NOT_QUALIFIED, r.outcome());
        assertEquals(20 + 20, r.back());
        // Dealer pairs nines, player pairs kings: ante 1:1 and call 1:1.
        r = CasinoHoldem.settle(cards("kh 3d"), cards("9c 8d"), board, 10, true);
        assertEquals(CasinoHoldem.Outcome.WIN, r.outcome());
        assertEquals(20 + 40, r.back());
        // Player flush: ante 2:1.
        r = CasinoHoldem.settle(cards("as 3s"), cards("9c 9h"), cards("ks 9s 5c 2h 7s"), 10, true);
        assertEquals(30 + 40, r.back());
        r = CasinoHoldem.settle(cards("3h 4d"), cards("9c 8d"), board, 10, true);
        assertEquals(CasinoHoldem.Outcome.LOSE, r.outcome());
        assertEquals(0, r.back());
        r = CasinoHoldem.settle(cards("3h 4d"), cards("9c 8d"), board, 10, false);
        assertEquals(CasinoHoldem.Outcome.FOLD, r.outcome());
    }
}
