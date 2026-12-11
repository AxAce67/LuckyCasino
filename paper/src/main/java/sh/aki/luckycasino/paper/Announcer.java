package sh.aki.luckycasino.paper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * Tells the whole server about big wins (and the Discord channel behind a webhook, if one is set): a round that
 * wins at least a set amount, or pays a set multiple of its bet. Jackpots and new VIP ranks go to Discord too.
 */
final class Announcer {
    private final LuckyCasinoPlugin plugin;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LuckyCasino Discord");
        t.setDaemon(true);
        return t;
    });
    private HttpClient http;
    private boolean warned;

    Announcer(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    private Settings.AnnounceSettings settings() {
        return plugin.settings().announce();
    }

    /** Whether a round with this bet and pay is big enough to tell everyone. */
    boolean big(long bet, long paid) {
        Settings.AnnounceSettings s = settings();
        long won = paid - bet;
        if (won <= 0) return false;
        return s.minWin() > 0 && won >= s.minWin() || s.multiplier() > 0 && bet > 0 && paid / bet >= s.multiplier();
    }

    /** A round settled: if it was big, everyone hears. */
    void round(OfflinePlayer p, String game, long bet, long paid) {
        if (p == null || p.getName() == null || !big(bet, paid)) return;
        Lang lang = plugin.lang();
        String amount = plugin.money().format(paid - bet);
        String times = times(bet, paid);
        for (Player to : Bukkit.getOnlinePlayers()) {
            lang.send(to, "bigwin", Lang.tag("player", p.getName()), Lang.tag("game", lang.get(to, "game.name." + game)),
                    Lang.tag("amount", amount), Lang.tag("multiplier", times));
            if (!to.getUniqueId().equals(p.getUniqueId())) to.playSound(to, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.5f, 1.2f);
        }
        discord("discord.bigwin", p.getName(), Lang.tag("game", lang.get(Bukkit.getConsoleSender(), "game.name." + game)),
                Lang.tag("amount", amount), Lang.tag("multiplier", times));
    }

    /** "12.5" for a pay of 12.5 times the bet, "250" for 250 (rounded down to a tenth). */
    static String times(long bet, long paid) {
        if (bet <= 0) return "-";
        long tenths = paid * 10 / bet;
        return tenths % 10 == 0 ? String.format(java.util.Locale.ROOT, "%,d", tenths / 10)
                : String.format(java.util.Locale.ROOT, "%,d.%d", tenths / 10, tenths % 10);
    }

    /**
     * Posts a message to the Discord webhook, if one is set, in the server's language. The player's name is
     * escaped so underscores don't turn into italics, and no one is pinged.
     */
    void discord(String key, String player, TagResolver... tags) {
        String url = settings().webhook();
        if (url.isEmpty()) return;
        TagResolver[] all = new TagResolver[tags.length + 1];
        all[0] = Lang.tag("player", markdown(player));
        System.arraycopy(tags, 0, all, 1, tags.length);
        String text = PlainTextComponentSerializer.plainText().serialize(plugin.lang().get(Bukkit.getConsoleSender(), key, all));
        String body = "{\"username\":\"Lucky Casino\",\"content\":" + json(text) + ",\"allowed_mentions\":{\"parse\":[]}}";
        sender.execute(() -> post(url, body));
    }

    private void post(String url, String body) {
        try {
            if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 300 && !warned) {
                warned = true;
                plugin.getLogger().warning("The Discord webhook answered " + res.statusCode() + ": " + res.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().log(Level.WARNING, "Could not post to the Discord webhook", e);
            }
        }
    }

    static String markdown(String s) {
        return s == null ? "?" : s.replaceAll("([\\\\_*~`|>])", "\\\\$1");
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    void close() {
        sender.shutdown();
        try {
            sender.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
