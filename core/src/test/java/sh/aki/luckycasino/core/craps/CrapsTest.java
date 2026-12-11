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
    void layoutHasNineteenBetsAndUniqueIds() {
        assertEquals(19, CrapsBet.all().size());
        assertEquals(19, CrapsBet.all().stream().map(CrapsBet::id).distinct().count());
    }

    /**
     * Expected return per unit staked, playing the bet until it is settled. Only pass and don't pass care how the
     * point moves; for the rest a roll that leaves the bet up is simply rolled again.
     */
    private static double value(CrapsBet bet, int point) {
        boolean follow = bet.type() == CrapsBet.Type.PASS || bet.type() == CrapsBet.Type.DONT_PASS;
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
    }
}
