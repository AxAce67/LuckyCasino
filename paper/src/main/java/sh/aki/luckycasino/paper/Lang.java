package sh.aki.luckycasino.paper;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

/** Messages in English and Japanese, picked by each player's game language. */
final class Lang {
    private final Properties en = load("en");
    private final Properties ja = load("ja");

    private static Properties load(String name) {
        Properties p = new Properties();
        try (InputStream in = Lang.class.getResourceAsStream("/lang/" + name + ".properties")) {
            if (in == null) throw new IllegalStateException("missing lang/" + name);
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return p;
    }

    /**
     * The language set in config.yml: "en" or "ja" for everything, chat and menus too; null (auto) for each player's
     * own game language, and the server's for what everyone sees at once (signs, the boards, Discord).
     */
    private volatile String server;

    void server(String language) {
        server = language == null || language.equals("auto") ? null : language;
    }

    private Properties table(Audience to) {
        if (server != null) return server.equals("ja") ? ja : en;
        Locale locale = to instanceof Player p ? p.locale() : Locale.getDefault();
        return locale.getLanguage().equals("ja") ? ja : en;
    }

    /** Whether the message exists (in English, which has every key). */
    boolean has(String key) {
        return en.containsKey(key);
    }

    String raw(Audience to, String key) {
        String s = table(to).getProperty(key);
        return s != null ? s : en.getProperty(key, key);
    }

    Component get(Audience to, String key, TagResolver... tags) {
        return MiniMessage.miniMessage().deserialize(raw(to, key), tags)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * Chat, all in one look: each message starts with the casino's mark, and the lines of a list (/casino stats,
     * top, odds, vip, log, limit) under their heading with a bar instead, so a block reads as one.
     */
    void send(Audience to, String key, TagResolver... tags) {
        to.sendMessage(Component.text().append(row(key) ? get(to, "chat.row") : prefix(to)).append(get(to, key, tags)).build());
    }

    Component prefix(Audience to) {
        return get(to, "chat.prefix");
    }

    private static final java.util.Set<String> ROWS = java.util.Set.of(
            "me.week", "me.all", "top.line", "top.empty", "odds.line", "odds.stats", "odds.jackpot", "log.line",
            "limits.own-is", "limits.own-none", "limits.server-bet", "limits.server-loss");

    private static boolean row(String key) {
        if (ROWS.contains(key)) return true;
        if (key.startsWith("stats.")) return !key.equals("stats.header") && !key.equals("stats.unknown");
        if (key.startsWith("vip.")) {
            return switch (key) {
                case "vip.header", "vip.up", "vip.up.all", "vip.claimed", "vip.failed", "vip.nothing", "vip.off" -> false;
                default -> true;
            };
        }
        return false;
    }

    static TagResolver tag(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    static TagResolver tag(String name, Component value) {
        return Placeholder.component(name, value);
    }
}
