package sh.aki.luckycasino.core.baccarat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Shoe;

class BaccaratTest {
    private static List<Card> cards(int... ranks) {
        List<Card> out = new ArrayList<>();
        for (int r : ranks) out.add(new Card(r, Card.Suit.SPADES));
        return out;
    }

    @Test
    void pointsAreTheLastDigit() {
        assertEquals(0, Baccarat.points(cards(13, 10)));
        assertEquals(5, Baccarat.points(cards(7, 8)));
        assertEquals(9, Baccarat.points(cards(1, 8)));
    }

    @Test
    void naturalStopsTheDrawing() {
        // Player 9 (4+5), banker 3: nobody draws.
        Baccarat.Coup c = Baccarat.deal(Shoe.stacked(cards(4, 1, 5, 2, 7, 7)));
        assertEquals(2, c.player().size());
        assertEquals(2, c.banker().size());
        assertEquals(Baccarat.Winner.PLAYER, c.winner());
    }

    @Test
    void thirdCardTableau() {
        // Player 2+3 = 5 draws an 8; banker 1+2 = 3 stands against an 8.
        Baccarat.Coup c = Baccarat.deal(Shoe.stacked(cards(2, 1, 3, 2, 8, 9)));
        assertEquals(3, c.player().size());
        assertEquals(2, c.banker().size());
        // Player stands on 6 (3+3); banker 2+3 = 5 draws.
        c = Baccarat.deal(Shoe.stacked(cards(3, 2, 3, 3, 4)));
        assertEquals(2, c.player().size());
        assertEquals(3, c.banker().size());
        assertTrue(Baccarat.bankerDraws(6, 7));
        assertFalse(Baccarat.bankerDraws(6, 5));
        assertTrue(Baccarat.bankerDraws(4, 2));
        assertFalse(Baccarat.bankerDraws(4, 1));
        assertFalse(Baccarat.bankerDraws(7, 6));
    }

    @Test
    void paysAndCommission() {
        Baccarat.Coup bankerWins = new Baccarat.Coup(cards(2, 3), cards(4, 3));
        assertEquals(195, BaccaratBet.BANKER.payout(100, bankerWins));
        assertEquals(0, BaccaratBet.PLAYER.payout(100, bankerWins));
        Baccarat.Coup tie = new Baccarat.Coup(cards(5, 5), cards(10, 10));
        assertEquals(100, BaccaratBet.PLAYER.payout(100, tie));
        assertEquals(100, BaccaratBet.BANKER.payout(100, tie));
        assertEquals(900, BaccaratBet.TIE.payout(100, tie));
        assertEquals(1200, BaccaratBet.PLAYER_PAIR.payout(100, tie));
        assertEquals(1200, BaccaratBet.BANKER_PAIR.payout(100, tie));
    }

    @Test
    void houseEdgeIsAboutOnePercent() {
        Shoe shoe = new Shoe(8, 0.9, new SplittableRandom(7));
        long player = 0, banker = 0, n = 400_000;
        for (int i = 0; i < n; i++) {
            if (shoe.due()) shoe.shuffle();
            Baccarat.Coup c = Baccarat.deal(shoe);
            player += BaccaratBet.PLAYER.payout(1000, c);
            banker += BaccaratBet.BANKER.payout(1000, c);
        }
        double pr = player / (1000.0 * n), br = banker / (1000.0 * n);
        assertEquals(0.9876, pr, 0.006);
        assertEquals(0.9894, br, 0.006);
    }
}
