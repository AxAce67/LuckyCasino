package sh.aki.luckycasino.core.roulette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RouletteTest {
    @Test
    void wheelHasEveryNumberOnce() {
        assertEquals(37, Wheel.ORDER.size());
        assertEquals(37, new HashSet<>(Wheel.ORDER).size());
        assertEquals(18, Wheel.ORDER.stream().filter(Wheel::red).count());
        assertEquals(18, Wheel.ORDER.stream().filter(Wheel::black).count());
        // Colours alternate round the wheel after zero.
        for (int i = 1; i < 36; i++) assertTrue(Wheel.red(Wheel.ORDER.get(i)) != Wheel.red(Wheel.ORDER.get(i + 1)));
    }

    @Test
    void everyBetReturnsThirtySixOverThirtySeven() {
        List<Bet> bets = new java.util.ArrayList<>();
        for (int n = 0; n <= 36; n++) bets.add(Bet.straight(n));
        for (Bet.Type t : Bet.Type.values()) if (t != Bet.Type.STRAIGHT) bets.add(Bet.of(t));
        for (Bet b : bets) {
            long back = 0;
            for (int n = 0; n <= 36; n++) back += b.payout(100, n);
            assertEquals(3600, back, b.id()); // 37 spins of 100: 2.7% kept
        }
    }

    @Test
    void outsideBets() {
        assertTrue(Bet.of(Bet.Type.RED).covers(32));
        assertFalse(Bet.of(Bet.Type.RED).covers(0));
        assertFalse(Bet.of(Bet.Type.EVEN).covers(0));
        assertTrue(Bet.of(Bet.Type.COLUMN_1).covers(34));
        assertTrue(Bet.of(Bet.Type.DOZEN_3).covers(25));
        assertEquals(3600, Bet.straight(17).payout(100, 17));
        assertEquals(300, Bet.of(Bet.Type.DOZEN_2).payout(100, 13));
    }

    @Test
    void ids() {
        Set<String> seen = new HashSet<>();
        for (Bet.Type t : Bet.Type.values()) {
            Bet b = t == Bet.Type.STRAIGHT ? Bet.straight(7) : Bet.of(t);
            assertEquals(b, Bet.parse(b.id()));
            assertTrue(seen.add(b.id()));
        }
        assertThrows(IllegalArgumentException.class, () -> Bet.straight(37));
        assertThrows(IllegalArgumentException.class, () -> Bet.parse("purple"));
    }
}
