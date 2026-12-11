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

    /** The language for what everyone sees at once (signs, the leaderboard, Discord): "en", "ja", or null for the server's. */
    private volatile String server;

    void server(String language) {
        server = language == null || language.equals("auto") ? null : language;
    }

    private Properties table(Audience to) {
        if (!(to instanceof Player) && server != null) return server.equals("ja") ? ja : en;
        Locale locale = to instanceof Player p ? p.locale() : Locale.getDefault();
        return locale.getLanguage().equals("ja") ? ja : en;
    }

    String raw(Audience to, String key) {
        String s = table(to).getProperty(key);
        return s != null ? s : en.getProperty(key, key);
    }

    Component get(Audience to, String key, TagResolver... tags) {
        return MiniMessage.miniMessage().deserialize(raw(to, key), tags)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    void send(Audience to, String key, TagResolver... tags) {
        to.sendMessage(get(to, key, tags));
    }

    static TagResolver tag(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    static TagResolver tag(String name, Component value) {
        return Placeholder.component(name, value);
    }
}
