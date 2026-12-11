package sh.aki.luckycasino.core.baccarat;

import java.util.Locale;
import sh.aki.luckycasino.core.Wager;

/**
 * The bets: player pays even money, banker even money less 5% commission, tie 8 to 1 (player and
 * banker bets are returned on a tie), and either pair 11 to 1.
 */
public enum BaccaratBet implements Wager<Baccarat.Coup> {
    PLAYER, BANKER, TIE, PLAYER_PAIR, BANKER_PAIR;

    @Override
    public String id() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    @Override
    public long payout(long amount, Baccarat.Coup c) {
        Baccarat.Winner w = c.winner();
        return switch (this) {
            case PLAYER -> w == Baccarat.Winner.PLAYER ? 2 * amount : w == Baccarat.Winner.TIE ? amount : 0;
            case BANKER -> w == Baccarat.Winner.BANKER ? amount + amount * 95 / 100 : w == Baccarat.Winner.TIE ? amount : 0;
            case TIE -> w == Baccarat.Winner.TIE ? 9 * amount : 0;
            case PLAYER_PAIR -> c.playerPair() ? 12 * amount : 0;
            case BANKER_PAIR -> c.bankerPair() ? 12 * amount : 0;
        };
    }
}
