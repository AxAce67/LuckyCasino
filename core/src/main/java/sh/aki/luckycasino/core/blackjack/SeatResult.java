package sh.aki.luckycasino.core.blackjack;

import java.util.ArrayList;
import java.util.List;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Outcome;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Result;

/** The hands and amounts used for both payment and the table display. */
public record SeatResult(int seat, List<Outcome> hands, long staked, long paid, boolean natural) {
    public SeatResult {
        hands = List.copyOf(hands);
    }

    public static SeatResult of(List<Outcome> outcomes, int seat) {
        List<Outcome> hands = new ArrayList<>();
        long staked = 0, paid = 0;
        boolean natural = false;
        for (Outcome outcome : outcomes) {
            if (outcome.seat() != seat) continue;
            hands.add(outcome);
            staked += outcome.bet();
            paid += outcome.payout();
            natural |= outcome.result() == Result.BLACKJACK;
        }
        return new SeatResult(seat, hands, staked, paid, natural);
    }

    public long net() {
        return paid - staked;
    }
}
