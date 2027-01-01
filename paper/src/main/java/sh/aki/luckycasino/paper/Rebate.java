package sh.aki.luckycasino.paper;

import java.util.UUID;
import java.util.function.Supplier;
import sh.aki.luckycasino.core.Ranking;

/** Pending is durable before contacting Vault. Never replay an indeterminate payment. */
final class Rebate {
    private static final String CLAIMED = "vip-claimed-week", PAID = "vip-rebate-paid";
    enum Result { SUCCESS, DECLINED, PENDING, ALREADY }

    private Rebate() {}

    static boolean blocked(Stats s, UUID id, String week) {
        return week.equals(Ranking.normalizedWeek(s.playerString(id, CLAIMED))) || pending(s, id, week);
    }

    static boolean pending(Stats s, UUID id, String week) {
        return s.playerValue(id, "vip-pending." + week, 0) > 0;
    }

    static Result pay(Stats s, UUID id, String week, long amount, Supplier<Result> deposit) {
        if (pending(s, id, week)) return Result.PENDING;
        if (blocked(s, id, week) || amount <= 0) return Result.ALREADY;
        String key = "vip-pending." + week;
        s.setPlayerValue(id, key, amount);
        if (!s.save()) {
            s.setPlayerValue(id, key, null);
            return Result.DECLINED;
        }
        Result result = deposit.get();
        if (result == Result.SUCCESS) {
            s.setPlayerString(id, CLAIMED, week);
            s.setPlayerValue(id, PAID, Math.addExact(s.playerValue(id, PAID, 0), amount));
        } else if (result != Result.DECLINED) {
            return Result.PENDING;
        }
        s.setPlayerValue(id, key, null);
        if (!s.save()) {
            s.setPlayerValue(id, key, amount);
            return Result.PENDING;
        }
        return result;
    }
}
