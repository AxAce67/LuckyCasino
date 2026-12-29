package sh.aki.luckycasino.core.blackjack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeatResultTest {
    @Test
    void splitHandsAreCountedOnceAndNeverIncludeAnotherSeat() {
        var outcomes = java.util.List.of(
                new BlackjackRound.Outcome(0, 0, BlackjackRound.Result.WIN, 10, 20),
                new BlackjackRound.Outcome(1, 0, BlackjackRound.Result.BLACKJACK, 20, 50),
                new BlackjackRound.Outcome(0, 1, BlackjackRound.Result.LOSE, 20, 0));
        var a = SeatResult.of(outcomes, 0);
        assertEquals(2, a.hands().size());
        assertEquals(30, a.staked());
        assertEquals(-10, a.net());
        assertFalse(a.natural());
        assertTrue(SeatResult.of(outcomes, 1).natural());
        assertThrows(UnsupportedOperationException.class, () -> a.hands().clear());
    }
}
