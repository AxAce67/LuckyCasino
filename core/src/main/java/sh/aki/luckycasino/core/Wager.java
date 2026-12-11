package sh.aki.luckycasino.core;

/**
 * A place to bet on a table where everyone bets on one shared outcome (baccarat, sic bo, big six, craps).
 *
 * @param <O> what the round comes out as
 */
public interface Wager<O> {
    /** Short name for language keys and saved bets, such as "banker" or "total-9". */
    String id();

    /** What {@code amount} on this bet gets back for {@code outcome}, bet included; 0 when it loses. */
    long payout(long amount, O outcome);

    /** Whether the bet is neither won nor lost by {@code outcome} and stays on the layout for the next one (craps). */
    default boolean stays(O outcome) {
        return false;
    }

    /** Whether the bet, once carried over a round, must stay until it is settled (craps' pass and come). */
    default boolean locks() {
        return true;
    }
}
