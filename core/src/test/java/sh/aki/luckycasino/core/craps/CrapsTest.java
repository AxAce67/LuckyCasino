package sh.aki.luckycasino.core.craps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CrapsTest {
    private static Craps.Roll r(int a, int b, int point) {
        return new Craps.Roll(a, b, point);
    }

    @Test
    void thePoint() {
        assertEquals(6, r(2, 4, 0).nextPoint());
        assertEquals(0, r(3, 4, 0).nextPoint());
        assertEquals(0, r(1, 1, 0).nextPoint());
        assertEquals(0, r(3, 3, 6).nextPoint());
        assertEquals(0, r(3, 4, 6).nextPoint());
        assertEquals(6, r(4, 5, 6).nextPoint());
    }

    @Test
    void passLine() {
        CrapsBet pass = CrapsBet.of(CrapsBet.Type.PASS);
        assertEquals(20, pass.payout(10, r(3, 4, 0)));
        assertEquals(20, pass.payout(10, r(5, 6, 0)));
        assertEquals(0, pass.payout(10, r(1, 2, 0)));
        assertTrue(pass.stays(r(2, 2, 0)));
        assertTrue(pass.stays(r(5, 6, 4)));
        assertEquals(20, pass.payout(10, r(1, 3, 4)));
        assertEquals(0, pass.payout(10, r(3, 4, 4)));
    }

    @Test
    void dontPassBarsTwelve() {
        CrapsBet dp = CrapsBet.of(CrapsBet.Type.DONT_PASS);
        assertEquals(10, dp.payout(10, r(6, 6, 0)));
        assertEquals(20, dp.payout(10, r(1, 2, 0)));
        assertEquals(0, dp.payout(10, r(5, 6, 0)));
        assertEquals(20, dp.payout(10, r(3, 4, 8)));
    }

    @Test
    void placeBetsAreOffOnTheComeOut() {
        CrapsBet six = new CrapsBet(CrapsBet.Type.PLACE, 6);
        assertTrue(six.stays(r(3, 4, 0)));
        assertTrue(six.stays(r(3, 3, 0)));
        assertEquals(12 + 14, six.payout(12, r(2, 4, 8)));
        assertEquals(0, six.payout(12, r(3, 4, 8)));
        assertEquals(10 + 18, new CrapsBet(CrapsBet.Type.PLACE, 4).payout(10, r(1, 3, 9)));
    }

    @Test
    void hardways() {
        CrapsBet hard8 = new CrapsBet(CrapsBet.Type.HARD, 8);
        assertEquals(100, hard8.payout(10, r(4, 4, 0)));
        assertEquals(0, hard8.payout(10, r(3, 5, 0)));
        assertFalse(hard8.stays(r(3, 5, 0)));
        assertTrue(hard8.stays(r(3, 3, 0)));
    }

    @Test
    void layoutHasItsBetsWithUniqueIds() {
        assertEquals(23, CrapsBet.all().size());
        assertEquals(23, CrapsBet.all().stream().map(CrapsBet::id).distinct().count());
    }

    @Test
    void comeBetsMoveToTheirNumber() {
        CrapsBet come = CrapsBet.of(CrapsBet.Type.COME);
        assertEquals(20, come.payout(10, r(3, 4, 6)));
        assertEquals(0, come.payout(10, r(1, 1, 6)));
        assertTrue(come.stays(r(4, 5, 6)));
        CrapsBet nine = come.after(r(4, 5, 6));
        assertEquals(new CrapsBet(CrapsBet.Type.COME, 9), nine);
        assertEquals(20, nine.payout(10, r(3, 6, 0)));
        assertEquals(0, nine.payout(10, r(3, 4, 0)));
        assertTrue(nine.stays(r(3, 3, 6)));
        assertEquals(nine, nine.after(r(3, 3, 6)));
        CrapsBet dc = CrapsBet.of(CrapsBet.Type.DONT_COME);
        assertEquals(10, dc.payout(10, r(6, 6, 6)));
        assertEquals(20, new CrapsBet(CrapsBet.Type.DONT_COME, 4).payout(10, r(3, 4, 5)));
        assertTrue(come.locks());
        assertFalse(dc.locks());
    }

    @Test
    void oddsPayTrueOdds() {
        assertEquals(10 + 20, new CrapsBet(CrapsBet.Type.PASS_ODDS, 4).payout(10, r(2, 2, 4)));
        assertEquals(10 + 15, new CrapsBet(CrapsBet.Type.PASS_ODDS, 9).payout(10, r(4, 5, 9)));
        assertEquals(10 + 12, new CrapsBet(CrapsBet.Type.PASS_ODDS, 6).payout(10, r(2, 4, 6)));
        assertEquals(0, new CrapsBet(CrapsBet.Type.PASS_ODDS, 6).payout(10, r(3, 4, 6)));
        assertEquals(20 + 10, new CrapsBet(CrapsBet.Type.DONT_PASS_ODDS, 10).payout(20, r(3, 4, 10)));
        assertEquals(30, CrapsBet.maxOdds(CrapsBet.Type.PASS_ODDS, 4, 10));
        assertEquals(50, CrapsBet.maxOdds(CrapsBet.Type.PASS_ODDS, 8, 10));
        assertEquals(60, CrapsBet.maxOdds(CrapsBet.Type.DONT_PASS_ODDS, 5, 10));
    }

    /**
     * Expected return per unit staked, playing the bet until it is settled. Only pass and don't pass care how the
     * point moves; for the rest a roll that leaves the bet up is simply rolled again.
     */
    private static double value(CrapsBet bet, int point) {
        boolean follow = bet.type() == CrapsBet.Type.PASS || bet.type() == CrapsBet.Type.DONT_PASS;
        boolean moves = bet.after(r(1, 3, point)) != bet || bet.after(r(3, 3, point)) != bet;
        double sum = 0, pMoves = 0;
        for (int a = 1; a <= 6; a++) {
            for (int b = 1; b <= 6; b++) {
                Craps.Roll roll = r(a, b, point);
                if (!bet.stays(roll)) {
                    sum += bet.payout(6000, roll) / 6000.0 / 36;
                    pMoves += 1.0 / 36;
                } else if (follow && roll.nextPoint() != point) {
                    sum += value(bet, roll.nextPoint()) / 36;
                    pMoves += 1.0 / 36;
                } else if (moves) {
                    sum += value(bet.after(roll), point) / 36;
                    pMoves += 1.0 / 36;
                }
            }
        }
        return sum / pMoves;
    }

    @Test
    void houseEdges() {
        assertEquals(1 - 0.0141, value(CrapsBet.of(CrapsBet.Type.PASS), 0), 0.0001);
        assertEquals(1 - 0.0136, value(CrapsBet.of(CrapsBet.Type.DONT_PASS), 0), 0.0001);
        assertEquals(1 - 0.0278, value(CrapsBet.of(CrapsBet.Type.FIELD), 0), 0.0001);
        assertEquals(1 - 0.0152, value(new CrapsBet(CrapsBet.Type.PLACE, 6), 6), 0.0001);
        assertEquals(1 - 0.0667, value(new CrapsBet(CrapsBet.Type.PLACE, 4), 4), 0.0001);
        assertEquals(1 - 0.0909, value(new CrapsBet(CrapsBet.Type.HARD, 8), 0), 0.0001);
        assertEquals(1 - 0.1667, value(CrapsBet.of(CrapsBet.Type.ANY_SEVEN), 0), 0.0001);
        assertEquals(1 - 0.1111, value(CrapsBet.of(CrapsBet.Type.ANY_CRAPS), 0), 0.0001);
        assertEquals(1 - 0.1111, value(CrapsBet.of(CrapsBet.Type.YO), 0), 0.0001);
        assertEquals(1 - 0.1389, value(CrapsBet.of(CrapsBet.Type.ACES), 0), 0.0001);
        assertEquals(1 - 0.0141, value(CrapsBet.of(CrapsBet.Type.COME), 6), 0.0001);
        assertEquals(1 - 0.0136, value(CrapsBet.of(CrapsBet.Type.DONT_COME), 6), 0.0001);
        assertEquals(1 - 0.0909, value(new CrapsBet(CrapsBet.Type.BIG, 6), 0), 0.0001);
        for (int n : new int[] {4, 5, 6, 8, 9, 10}) {
            assertEquals(1, value(new CrapsBet(CrapsBet.Type.PASS_ODDS, n), n), 1e-9, "pass odds " + n);
            // Laying odds of 6 on a 6: a bet sized to the odds has no edge.
            assertEquals(1, value(new CrapsBet(CrapsBet.Type.DONT_PASS_ODDS, n), n), 0.002, "don't pass odds " + n);
        }
    }
}
