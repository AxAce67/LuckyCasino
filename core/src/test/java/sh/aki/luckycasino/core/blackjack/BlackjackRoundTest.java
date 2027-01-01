package sh.aki.luckycasino.core.blackjack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Action;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Outcome;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Result;

class BlackjackRoundTest {
    static final BlackjackRules RULES = BlackjackRules.STANDARD;

    /** Cards like "as 10h kd 7c". */
    static Shoe shoe(String cards) {
        List<Card> out = new ArrayList<>();
        for (String s : cards.split(" ")) {
            String rank = s.substring(0, s.length() - 1);
            int r = switch (rank) {
                case "a" -> 1;
                case "j" -> 11;
                case "q" -> 12;
                case "k" -> 13;
                default -> Integer.parseInt(rank);
            };
            Card.Suit suit = switch (s.charAt(s.length() - 1)) {
                case 's' -> Card.Suit.SPADES;
                case 'h' -> Card.Suit.HEARTS;
                case 'd' -> Card.Suit.DIAMONDS;
                default -> Card.Suit.CLUBS;
            };
            out.add(new Card(r, suit));
        }
        return Shoe.stacked(out);
    }

    // One seat: player, dealer up, player, dealer hole, then the rest in order.
    static BlackjackRound round(String cards) {
        BlackjackRound r = new BlackjackRound(RULES, shoe(cards), List.of(100L));
        r.deal();
        return r;
    }

    static Outcome only(BlackjackRound r) {
        r.playDealer();
        List<Outcome> o = r.outcomes();
        assertEquals(1, o.size());
        return o.getFirst();
    }

    @Test
    void totals() {
        Hand h = new Hand(1);
        h.cards.addAll(List.of(new Card(1, Card.Suit.SPADES), new Card(13, Card.Suit.SPADES)));
        assertEquals(21, h.total());
        assertTrue(h.soft());
        assertTrue(h.blackjack());
        h.cards.add(new Card(9, Card.Suit.HEARTS));
        assertEquals(20, h.total());
        assertFalse(h.soft());
        h.cards.add(new Card(5, Card.Suit.HEARTS));
        assertTrue(h.bust());
    }

    @Test
    void blackjackPaysThreeToTwo() {
        BlackjackRound r = round("as 9h kd 7c 5s");
        assertTrue(r.playersDone());
        Outcome o = only(r);
        assertEquals(Result.BLACKJACK, o.result());
        assertEquals(250, o.payout());
        assertEquals(2, r.dealer().cards().size()); // nobody left to play against
    }

    @Test
    void dealerBlackjackEndsTheRound() {
        BlackjackRound r = round("10s ah 9s kh");
        assertTrue(r.playersDone());
        assertTrue(r.drain().stream().anyMatch(e -> e instanceof BlackjackRound.Revealed));
        Outcome o = only(r);
        assertEquals(Result.LOSE, o.result());
        assertEquals(0, o.payout());
    }

    @Test
    void doubleGetsOneCard() {
        BlackjackRound r = round("5s 6h 6d 10c kc 9s");
        assertTrue(r.allowed().contains(Action.DOUBLE));
        assertEquals(100, r.cost(Action.DOUBLE));
        r.act(Action.DOUBLE);
        assertTrue(r.playersDone());
        Outcome o = only(r);
        assertEquals(Result.WIN, o.result()); // 21 against a dealer bust
        assertEquals(200, o.bet());
        assertEquals(400, o.payout());
    }

    @Test
    void splitPlaysTwoHands() {
        BlackjackRound r = round("8s 10h 8d 7c 3s ks 9c");
        assertTrue(r.allowed().contains(Action.SPLIT));
        r.act(Action.SPLIT);
        assertEquals(0, r.hand());
        assertEquals(11, r.current().total());
        r.act(Action.HIT); // 9c: 20
        r.act(Action.STAND);
        assertEquals(1, r.hand());
        assertEquals(18, r.current().total());
        r.act(Action.STAND);
        r.playDealer();
        List<Outcome> o = r.outcomes();
        assertEquals(List.of(Result.WIN, Result.WIN), o.stream().map(Outcome::result).toList());
        assertEquals(400, o.stream().mapToLong(Outcome::payout).sum());
    }

    @Test
    void splitAcesGetOneCardAndNoBlackjack() {
        BlackjackRound r = round("as 9h ad 8c ks 5d");
        r.act(Action.SPLIT);
        assertTrue(r.playersDone());
        r.playDealer();
        List<Outcome> o = r.outcomes();
        assertEquals(Result.WIN, o.get(0).result()); // 21, paid 1:1
        assertEquals(200, o.get(0).payout());
        assertEquals(Result.LOSE, o.get(1).result()); // soft 16 against 17
    }

    @Test
    void dealerSoft17() {
        BlackjackRound stands = round("10s 6h 8d ac");
        stands.act(Action.STAND);
        assertEquals(Result.WIN, only(stands).result()); // 18 against soft 17
        BlackjackRules h17 = new BlackjackRules(6, 0.75, true, 3, 2, true, 4);
        BlackjackRound hits = new BlackjackRound(h17, shoe("10s 6h 8d ac 3c"), List.of(100L));
        hits.deal();
        hits.act(Action.STAND);
        hits.playDealer();
        assertEquals(Result.LOSE, hits.outcomes().getFirst().result()); // dealer draws to 20
    }

    @Test
    void refusesActionsNotAllowed() {
        BlackjackRound r = round("10s 6h 9d 10c");
        assertFalse(r.allowed().contains(Action.SPLIT));
        assertThrows(IllegalStateException.class, () -> r.act(Action.SPLIT));
        assertThrows(IllegalStateException.class, r::playDealer);
    }

    @Test
    void seatsPlayInOrder() {
        // Seat 0, seat 1, dealer up, seat 0, seat 1, dealer hole.
        BlackjackRound r = new BlackjackRound(RULES, shoe("10s 9s 6h 7d 8d 10c"), List.of(10L, 20L));
        r.deal();
        assertEquals(0, r.seat());
        r.act(Action.STAND);
        assertEquals(1, r.seat());
        r.act(Action.STAND);
        assertTrue(r.playersDone());
    }

    @Test
    void cancelledEstimateStopsBeforeTheNextRoundAndDiscardsPartialResults() {
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        double edge = BasicStrategy.houseEdge(RULES, 5000, new SplittableRandom(7),
                () -> checks.incrementAndGet() == 10);
        assertTrue(Double.isNaN(edge));
        assertEquals(10, checks.get());
    }

    @Test
    void basicStrategyReturnsAboutNinetyNinePointFivePercent() {
        // Published house edge for these rules is about 0.4% of the first bet.
        double edge = BasicStrategy.houseEdge(RULES, 1_000_000, new SplittableRandom(7));
        assertTrue(edge > 0.0 && edge < 0.01, "edge " + edge);
    }
}
