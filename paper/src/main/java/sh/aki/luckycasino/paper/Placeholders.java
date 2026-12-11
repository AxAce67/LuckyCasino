package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import sh.aki.luckycasino.core.Ranking;

/**
 * PlaceholderAPI placeholders, for scoreboards, tab lists and other plugins. Loaded only when PlaceholderAPI is.
 *
 * <ul>
 *   <li>{@code %luckycasino_jackpot%}, {@code _jackpot_raw}: the slots' progressive jackpot</li>
 *   <li>{@code _week_net}, {@code _all_net}, {@code _best}, {@code _plays}, {@code _week_plays} (add {@code _raw} for a plain number):
 *       the player's own totals</li>
 *   <li>{@code _today_bet}, {@code _today_lost}, {@code _limit}: today's play and the player's own loss limit</li>
 *   <li>{@code _top_<week|all|best>_<1-10>_name}, {@code _amount}, {@code _amount_raw}: the leaderboards</li>
 * </ul>
 */
final class Placeholders extends PlaceholderExpansion {
    private static final long CACHE_MILLIS = 10_000;

    private final LuckyCasinoPlugin plugin;
    private final java.util.Map<String, List<Ranking.Entry>> tops = new java.util.HashMap<>();
    private long cached;

    private Placeholders(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    static void register(LuckyCasinoPlugin plugin) {
        if (new Placeholders(plugin).register()) plugin.getLogger().info("PlaceholderAPI placeholders registered (%luckycasino_...%)");
    }

    /** § codes with hex colours as Spigot writes them (§x§r§r§g§g§b§b), which scoreboard and tab plugins read. */
    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer LEGACY =
            net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('§').hexColors()
                    .useUnusualXRepeatedCharacterHexFormat().build();

    @Override
    public String getIdentifier() {
        return "luckycasino";
    }

    @Override
    public String getAuthor() {
        return "AxAce67";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer p, String params) {
        if (plugin.money() == null) return "";
        String key = params.toLowerCase(Locale.ROOT);
        boolean raw = key.endsWith("_raw");
        if (raw) key = key.substring(0, key.length() - 4);
        if (key.equals("jackpot")) return money(plugin.jackpot().pool(), raw);
        if (key.startsWith("top_")) return top(key.substring(4), raw);
        if (p == null) return "";
        Stats stats = plugin.stats();
        return switch (key) {
            case "week_net" -> money(stats.player(p.getUniqueId(), true).net(), raw);
            case "all_net" -> money(stats.player(p.getUniqueId(), false).net(), raw);
            case "best" -> money(Math.max(0, stats.player(p.getUniqueId(), false).best()), raw);
            case "plays" -> Long.toString(stats.player(p.getUniqueId(), false).plays());
            case "week_plays" -> Long.toString(stats.player(p.getUniqueId(), true).plays());
            case "today_bet" -> money(stats.today(p.getUniqueId())[0], raw);
            case "today_lost" -> {
                long[] d = stats.today(p.getUniqueId());
                yield money(Math.max(0, d[0] - d[1]), raw);
            }
            case "limit" -> {
                long own = plugin.limits().own(p.getUniqueId());
                yield own > 0 ? money(own, raw) : raw ? "0" : "-";
            }
            case "vip" -> {
                Settings.VipRank r = plugin.vip().rank(p.getUniqueId());
                yield r == null ? "" : LEGACY.serialize(MiniText.of(r.name()));
            }
            case "vip_plain" -> {
                Settings.VipRank r = plugin.vip().rank(p.getUniqueId());
                yield r == null ? "" : net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(MiniText.of(r.name()));
            }
            case "vip_id" -> {
                Settings.VipRank r = plugin.vip().rank(p.getUniqueId());
                yield r == null ? "" : r.id();
            }
            case "vip_next" -> {
                Settings.VipRank r = plugin.vip().next(p.getUniqueId());
                yield r == null ? "" : money(Math.max(0, r.bet() - plugin.vip().totalBet(p.getUniqueId())), raw);
            }
            case "rebate" -> money(plugin.vip().rebate(p.getUniqueId()), raw);
            default -> null;
        };
    }

    /** "week_1_name", "best_3_amount" and so on. */
    private String top(String rest, boolean raw) {
        String[] parts = rest.split("_");
        if (parts.length != 3) return null;
        String which = parts[0];
        if (!which.equals("week") && !which.equals("all") && !which.equals("best")) return null;
        int rank;
        try {
            rank = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (rank < 1 || rank > 10) return null;
        List<Ranking.Entry> list = top(which);
        if (rank > list.size()) return parts[2].equals("name") ? "-" : raw ? "0" : "";
        Ranking.Entry e = list.get(rank - 1);
        return switch (parts[2]) {
            case "name" -> e.name();
            case "amount" -> money(which.equals("best") ? e.best() : e.net(), raw);
            default -> null;
        };
    }

    private synchronized List<Ranking.Entry> top(String which) {
        long now = System.currentTimeMillis();
        if (now - cached > CACHE_MILLIS) {
            tops.clear();
            cached = now;
        }
        return tops.computeIfAbsent(which, w -> Ranking.top(plugin.stats().players(w.equals("week")),
                w.equals("best") ? Ranking.By.BEST : Ranking.By.NET, 10));
    }

    private String money(long amount, boolean raw) {
        if (raw) return Long.toString(amount);
        return (amount < 0 ? "-" : "") + plugin.money().format(Math.abs(amount));
    }
}
