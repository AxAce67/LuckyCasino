package sh.aki.luckycasino.paper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * Limits on play, checked before every bet against today's settled rounds: the server's daily caps on bets
 * and losses, a player's own daily loss limit, and breaks players give themselves. A player's own limit can
 * be lowered at once; raising or removing it waits until tomorrow, so it can't be undone in the heat of play.
 */
final class Limits {
    private static final String OWN = "limit", NEXT = "limit-next", NEXT_FROM = "limit-next-from", PAUSE = "pause-until";
    /** {@link #NEXT} value meaning "no limit from then". */
    private static final long NONE = -1;

    private final LuckyCasinoPlugin plugin;
    /** Players just refused a bet: the caller should not also say they lack the money. */
    private final Set<UUID> refused = new HashSet<>();
    /**
     * Money each player has down on rounds not settled yet. Counted against the caps as if lost, so chips spread
     * over many places in one round can't go past a cap.
     */
    private final java.util.Map<UUID, Long> pending = new java.util.concurrent.ConcurrentHashMap<>();

    /** A bet was taken. */
    void staked(UUID id, long amount) {
        if (amount > 0) pending.merge(id, amount, Long::sum);
    }

    /** A bet was settled or given back. */
    void released(UUID id, long amount) {
        if (amount <= 0) return;
        pending.computeIfPresent(id, (k, v) -> v - amount > 0 ? v - amount : null);
    }

    long pending(UUID id) {
        return pending.getOrDefault(id, 0L);
    }

    Limits(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    private Settings.LimitSettings settings() {
        return plugin.settings().limits();
    }

    private static long today() {
        return LocalDate.now(ZoneId.systemDefault()).toEpochDay();
    }

    /** The player's own daily loss limit in force today, 0 for none. Applies a raise that was waiting. */
    long own(UUID id) {
        Stats s = plugin.stats();
        long from = s.playerValue(id, NEXT_FROM, 0);
        if (from > 0 && today() >= from) {
            long next = s.playerValue(id, NEXT, NONE);
            s.setPlayerValue(id, OWN, next == NONE ? null : next);
            s.setPlayerValue(id, NEXT, null);
            s.setPlayerValue(id, NEXT_FROM, null);
        }
        return s.playerValue(id, OWN, 0);
    }

    /** Milliseconds left of the player's break, 0 when none. */
    long pauseLeft(UUID id) {
        long until = plugin.stats().playerValue(id, PAUSE, 0);
        return Math.max(0, until - System.currentTimeMillis());
    }

    /** Whether to refuse a bet of {@code amount}; if so the player has been told why. */
    boolean refuse(Player p, long amount) {
        refused.remove(p.getUniqueId());
        String key = reason(p.getUniqueId(), amount);
        if (key == null) return false;
        refused.add(p.getUniqueId());
        Lang lang = plugin.lang();
        Settings.LimitSettings s = settings();
        long[] day = plugin.stats().today(p.getUniqueId());
        // Bets still on the table count as lost until their round is settled.
        long down = pending(p.getUniqueId()), lost = Math.max(0, day[0] - day[1]) + down;
        switch (key) {
            case "limits.paused" -> lang.send(p, key, Lang.tag("time", hours(pauseLeft(p.getUniqueId()))));
            case "limits.daily-bet" -> lang.send(p, key, Lang.tag("amount", money(s.dailyBet())), Lang.tag("bet", money(day[0] + down)));
            case "limits.daily-loss" -> lang.send(p, key, Lang.tag("amount", money(s.dailyLoss())), Lang.tag("bet", money(lost)));
            default -> lang.send(p, key, Lang.tag("amount", money(own(p.getUniqueId()))), Lang.tag("bet", money(lost)));
        }
        p.playSound(p, org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.5f);
        return true;
    }

    /** The message key for why a bet is refused, or null. */
    String reason(UUID id, long amount) {
        if (pauseLeft(id) > 0) return "limits.paused";
        Settings.LimitSettings s = settings();
        long[] day = plugin.stats().today(id);
        long down = pending(id);
        long lost = Math.max(0, day[0] - day[1]) + down;
        if (s.dailyBet() > 0 && day[0] + down + amount > s.dailyBet()) return "limits.daily-bet";
        if (s.dailyLoss() > 0 && lost + amount > s.dailyLoss()) return "limits.daily-loss";
        long own = own(id);
        if (own > 0 && lost + amount > own) return "limits.own";
        return null;
    }

    /** True once, right after {@link #refuse} said no to this player. */
    boolean justRefused(Player p) {
        return refused.remove(p.getUniqueId());
    }

    // --- Commands ---

    void command(Player p, String[] args) {
        Lang lang = plugin.lang();
        if (!settings().self()) {
            lang.send(p, "limits.self-off");
            return;
        }
        UUID id = p.getUniqueId();
        Stats s = plugin.stats();
        if (args.length < 2) {
            show(p);
            return;
        }
        String arg = args[1].toLowerCase(java.util.Locale.ROOT);
        long current = own(id);
        long want;
        if (arg.equals("off") || arg.equals("none") || arg.equals("0")) {
            want = 0;
        } else {
            try {
                want = Long.parseLong(arg.replace(",", "").replace("_", ""));
            } catch (NumberFormatException e) {
                lang.send(p, "limits.usage");
                return;
            }
            if (want <= 0) {
                lang.send(p, "limits.usage");
                return;
            }
        }
        boolean lower = want > 0 && (current == 0 || want < current);
        if (lower) {
            s.setPlayerValue(id, OWN, want);
            s.setPlayerValue(id, NEXT, null);
            s.setPlayerValue(id, NEXT_FROM, null);
            lang.send(p, "limits.set", Lang.tag("amount", money(want)));
        } else if (want == current) {
            show(p);
        } else {
            s.setPlayerValue(id, NEXT, want == 0 ? NONE : want);
            s.setPlayerValue(id, NEXT_FROM, today() + 1);
            if (want == 0) lang.send(p, "limits.off-tomorrow");
            else lang.send(p, "limits.raise-tomorrow", Lang.tag("amount", money(want)));
        }
    }

    void pause(Player p, String[] args) {
        Lang lang = plugin.lang();
        if (!settings().self()) {
            lang.send(p, "limits.self-off");
            return;
        }
        if (args.length < 2) {
            lang.send(p, "limits.pause-usage", Lang.tag("max", settings().maxPauseHours()));
            return;
        }
        int hours;
        try {
            hours = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            lang.send(p, "limits.pause-usage", Lang.tag("max", settings().maxPauseHours()));
            return;
        }
        if (hours < 1 || hours > settings().maxPauseHours()) {
            lang.send(p, "limits.pause-usage", Lang.tag("max", settings().maxPauseHours()));
            return;
        }
        long until = Math.max(System.currentTimeMillis() + hours * 3_600_000L, plugin.stats().playerValue(p.getUniqueId(), PAUSE, 0));
        plugin.stats().setPlayerValue(p.getUniqueId(), PAUSE, until);
        lang.send(p, "limits.paused-now", Lang.tag("time", hours(until - System.currentTimeMillis())));
    }

    private void show(Player p) {
        Lang lang = plugin.lang();
        UUID id = p.getUniqueId();
        long[] day = plugin.stats().today(id);
        long own = own(id);
        lang.send(p, "limits.today", Lang.tag("bet", money(day[0])), Lang.tag("amount", money(Math.max(0, day[0] - day[1]))));
        lang.send(p, own > 0 ? "limits.own-is" : "limits.own-none", Lang.tag("amount", money(own)));
        long next = plugin.stats().playerValue(id, NEXT, 0);
        if (plugin.stats().playerValue(id, NEXT_FROM, 0) > 0) {
            lang.send(p, next == NONE ? "limits.off-tomorrow" : "limits.raise-tomorrow", Lang.tag("amount", money(next)));
        }
        Settings.LimitSettings s = settings();
        if (s.dailyBet() > 0) lang.send(p, "limits.server-bet", Lang.tag("amount", money(s.dailyBet())));
        if (s.dailyLoss() > 0) lang.send(p, "limits.server-loss", Lang.tag("amount", money(s.dailyLoss())));
        if (pauseLeft(id) > 0) lang.send(p, "limits.paused", Lang.tag("time", hours(pauseLeft(id))));
    }

    private String money(long amount) {
        return plugin.money().format(amount);
    }

    /** "3h 20m". */
    static String hours(long millis) {
        long minutes = (millis + 59_999) / 60_000;
        return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
    }
}
