package sh.aki.luckycasino.core;

/**
 * A progressive jackpot: a share of every bet goes into a pool, and the jackpot pays out the pool. The pool is kept
 * in hundredths, so a 1% share of a small bet still counts. A jackpot on less than the biggest bet wins the same
 * fraction of the pool as the bet is of the biggest bet; the rest stays. The pool never falls below the seed.
 */
public final class Progressive {
    private final double rate;
    private final long seed;
    private long hundredths;

    /** {@code rate}: share of each bet added, 0 to 1. {@code seed}: where the pool starts and goes back to. */
    public Progressive(double rate, long seed, long poolHundredths) {
        if (rate < 0 || rate > 1) throw new IllegalArgumentException("rate must be between 0 and 1");
        if (seed < 0) throw new IllegalArgumentException("seed cannot be negative");
        this.rate = rate;
        this.seed = seed;
        this.hundredths = Math.max(poolHundredths, Math.multiplyExact(seed, 100));
    }

    /** The pool in whole money, rounded down. */
    public long pool() {
        return hundredths / 100;
    }

    public long poolHundredths() {
        return hundredths;
    }

    public void contribute(long bet) {
        if (bet <= 0) return;
        hundredths = Math.addExact(hundredths, Math.round(bet * 100 * rate));
    }

    /** Puts the pool back as it was (a payout that could not be made). */
    public void restore(long poolHundredths) {
        hundredths = Math.max(poolHundredths, Math.multiplyExact(seed, 100));
    }

    /** Pays the jackpot on {@code bet} where the biggest bet is {@code maxBet}; returns what it pays. */
    public long win(long bet, long maxBet) {
        if (bet <= 0 || maxBet <= 0) return 0;
        long whole = pool();
        long paid = bet >= maxBet ? whole : (long) Math.floor((double) whole * bet / maxBet);
        hundredths -= paid * 100;
        if (hundredths < seed * 100) hundredths = seed * 100;
        return paid;
    }
}
