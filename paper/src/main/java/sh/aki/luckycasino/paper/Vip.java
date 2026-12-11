package sh.aki.luckycasino.paper;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.Ranking;

/**
 * VIP ranks, earned by how much a player has bet in all. Each rank gives back a share of what the player lost over
 * a week, wins taken off (a rebate), to take with /casino vip claim the week after. Paid on the week as a whole, a
 * rebate never makes play pay: a player who comes out ahead gets none. Ranks are never lost: the total bet only grows.
 */
final class Vip {
    private static final String CLAIMED = "vip-claimed-week", REBATE_PAID = "vip-rebate-paid";
    /** The rebate rate a player had in a week, kept per week ("vip-rate.2026-W50"): last week's is paid at its own. */
    private static final String RATE = "vip-rate";

    private final LuckyCasinoPlugin plugin;

    Vip(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    private Settings.VipSettings settings() {
        return plugin.settings().vip();
    }

    boolean enabled() {
        return settings().enabled() && !settings().ranks().isEmpty();
    }

    /** The rank for a total bet, -1 for none yet. */
    int index(long totalBet) {
        List<Settings.VipRank> ranks = settings().ranks();
        int i = -1;
        for (int k = 0; k < ranks.size(); k++) if (totalBet >= ranks.get(k).bet()) i = k;
        return i;
    }

    /** The player's rank, or null. */
    Settings.VipRank rank(UUID id) {
        if (!enabled()) return null;
        int i = index(plugin.stats().player(id, false).bet());
        return i < 0 ? null : settings().ranks().get(i);
    }

    /** The next rank up, or null at the top. */
    Settings.VipRank next(UUID id) {
        if (!enabled()) return null;
        int i = index(plugin.stats().player(id, false).bet()) + 1;
        return i < settings().ranks().size() ? settings().ranks().get(i) : null;
    }

    long totalBet(UUID id) {
        return plugin.stats().player(id, false).bet();
    }

    /** The rebate on a week's {bet, paid} at {@code rate}, in whole money. */
    private static long rebateOn(double rate, long[] week) {
        long lost = week[0] - week[1];
        return rate <= 0 || lost <= 0 ? 0 : (long) Math.floor(lost * rate);
    }

    /**
     * The rate a player had in a week: the lowest rank they held while playing in it (a rank reached late in the
     * week doesn't raise the rebate on what was lost before). 0 without a rank.
     */
    private double rate(UUID id, String week) {
        String v = plugin.stats().playerString(id, RATE + "." + week);
        try {
            return v.isEmpty() ? 0 : Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String thisWeekId() {
        return Ranking.week(LocalDate.now());
    }

    /** Rebate on last week waiting to be taken, in whole money. */
    long rebate(UUID id) {
        if (!enabled()) return 0;
        if (lastWeekId().equals(plugin.stats().playerString(id, CLAIMED))) return 0;
        return rebateOn(rate(id, lastWeekId()), plugin.stats().lastWeek(id));
    }

    private static String lastWeekId() {
        return Ranking.week(LocalDate.now().minusWeeks(1));
    }

    /** What this week's rebate comes to so far, to take next week. */
    long rebateThisWeek(UUID id) {
        if (!enabled()) return 0;
        Ranking.Entry e = plugin.stats().player(id, true);
        return rebateOn(rate(id, thisWeekId()), new long[] {e.bet(), e.paid()});
    }

    long rebatePaid(UUID id) {
        return plugin.stats().playerValue(id, REBATE_PAID, 0);
    }

    /** A round settled, its totals already counted: marks a new rank. */
    void round(OfflinePlayer p, long bet) {
        if (p == null || !enabled()) return;
        UUID id = p.getUniqueId();
        long total = totalBet(id);
        int now = index(total), before = index(total - bet);
        // The week's rate is the rank held when the week's first round began; a rank reached later counts from next week.
        String week = thisWeekId(), key = RATE + "." + week;
        Stats s = plugin.stats();
        if (s.playerString(id, key).isEmpty()) {
            double rate = before < 0 ? 0 : settings().ranks().get(before).rebate();
            s.setPlayerString(id, key, Double.toString(rate));
            // Only this week's and last week's are needed.
            String last = lastWeekId();
            var all = s.playerKeys(id, RATE);
            for (String w : all) if (!w.equals(week) && !w.equals(last)) s.setPlayerString(id, RATE + "." + w, null);
        }
        if (now > before) rankUp(p, settings().ranks().get(now));
    }

    private void rankUp(OfflinePlayer p, Settings.VipRank rank) {
        Lang lang = plugin.lang();
        Component name = MiniText.of(rank.name());
        Player online = p.getPlayer();
        if (online != null) {
            online.showTitle(Title.title(name, lang.get(online, "vip.up.subtitle")));
            online.playSound(online, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            lang.send(online, "vip.up", Lang.tag("rank", name), Lang.tag("rebate", Settings.percent(rank.rebate())));
        }
        if (settings().announce() && p.getName() != null) {
            for (Player to : Bukkit.getOnlinePlayers()) {
                if (to != online) lang.send(to, "vip.up.all", Lang.tag("player", p.getName()), Lang.tag("rank", name));
            }
            plugin.announcer().discord("discord.vip", p.getName(), Lang.tag("rank", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(name)));
        }
    }

    /** Pays last week's rebate, once. */
    void claim(Player p) {
        Lang lang = plugin.lang();
        UUID id = p.getUniqueId();
        long amount = rebate(id);
        if (amount <= 0) {
            lang.send(p, "vip.nothing");
            return;
        }
        // Marked taken and saved before paying, so a crash after the payment can't let it be taken twice.
        Stats s = plugin.stats();
        s.setPlayerString(id, CLAIMED, lastWeekId());
        if (!s.save()) {
            s.setPlayerString(id, CLAIMED, null);
            lang.send(p, "vip.failed");
            return;
        }
        if (!plugin.money().give(p, amount)) {
            s.setPlayerString(id, CLAIMED, null);
            s.save();
            lang.send(p, "vip.failed");
            return;
        }
        s.setPlayerValue(id, REBATE_PAID, s.playerValue(id, REBATE_PAID, 0) + amount);
        plugin.audit().write(p, "rebate", "vip", 0, amount);
        lang.send(p, "vip.claimed", Lang.tag("amount", plugin.money().format(amount)));
        p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.4f);
        p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
    }

    /** /casino vip: the rank, the way to the next, and the rebate waiting. */
    void show(Player p) {
        Lang lang = plugin.lang();
        if (!enabled()) {
            lang.send(p, "vip.off");
            return;
        }
        UUID id = p.getUniqueId();
        long total = totalBet(id);
        Settings.VipRank rank = rank(id), next = next(id);
        lang.send(p, "vip.header");
        lang.send(p, rank == null ? "vip.none" : "vip.rank", Lang.tag("rank", rank == null ? Component.empty() : MiniText.of(rank.name())),
                Lang.tag("rebate", rank == null ? "0%" : Settings.percent(rank.rebate())));
        if (next != null) {
            long from = rank == null ? 0 : rank.bet();
            lang.send(p, "vip.next", Lang.tag("bar", MiniText.of(bar(total - from, next.bet() - from, 20))),
                    Lang.tag("rank", MiniText.of(next.name())), Lang.tag("amount", plugin.money().format(Math.max(0, next.bet() - total))),
                    Lang.tag("rebate", Settings.percent(next.rebate())));
        } else {
            lang.send(p, "vip.top");
        }
        long waiting = rebate(id);
        if (waiting > 0) lang.send(p, "vip.waiting", Lang.tag("amount", plugin.money().format(waiting)));
        else if (rank != null) lang.send(p, "vip.waiting-none");
        if (rank != null) lang.send(p, "vip.week", Lang.tag("amount", plugin.money().format(rebateThisWeek(id))));
        lang.send(p, "vip.ranks");
        for (Settings.VipRank r : settings().ranks()) {
            lang.send(p, "vip.ranks.line", Lang.tag("rank", MiniText.of(r.name())), Lang.tag("amount", plugin.money().format(r.bet())),
                    Lang.tag("rebate", Settings.percent(r.rebate())), Lang.tag("mark", r == rank ? "◀" : ""));
        }
    }

    /** A bar of {@code width} blocks, filled as far as {@code done} of {@code of}. */
    static String bar(long done, long of, int width) {
        int n = of <= 0 ? width : (int) Math.max(0, Math.min(width, done * width / of));
        return "<green>" + "|".repeat(n) + "<dark_gray>" + "|".repeat(width - n);
    }
}
