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
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.Tag;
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
        return text(to, raw(to, key), tags);
    }

    private Component text(Audience to, String mini, TagResolver... tags) {
        return MiniMessage.miniMessage().deserialize(mini, TagResolver.resolver(TagResolver.resolver(tags), commands(to)))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * {@code <cmd:'/casino vip'>} runs the command when clicked, {@code <suggest:'/casino limit ':'/casino limit amount'>}
     * puts it in the chat box; the second argument, if any, is what is shown.
     */
    private TagResolver commands(Audience to) {
        return TagResolver.resolver(command("cmd", true, raw(to, "chat.click.run")), command("suggest", false, raw(to, "chat.click.suggest")));
    }

    private static TagResolver command(String name, boolean run, String hover) {
        return TagResolver.resolver(name, (args, ctx) -> {
            String command = args.popOr(name + " needs a command").value();
            String label = args.hasNext() ? args.pop().value() : command.strip();
            return Tag.selfClosingInserting(Component.text(label, NamedTextColor.YELLOW)
                    .decorate(TextDecoration.UNDERLINED)
                    .clickEvent(run ? ClickEvent.runCommand(command) : ClickEvent.suggestCommand(command))
                    .hoverEvent(HoverEvent.showText(Component.text(hover, NamedTextColor.GRAY))));
        });
    }

    /**
     * Chat, all in one look: each message starts with the casino's mark, and the lines of a list (/casino stats,
     * top, odds, vip, log, limit) under their heading with a bar instead, so a block reads as one.
     */
    void send(Audience to, String key, TagResolver... tags) {
        String[] lines = raw(to, key).split("\n");
        String hint = has(key + ".hint") ? raw(to, key + ".hint") : null;
        Component first = text(to, lines[0], tags);
        // How to play: under the message the first time, after that when the pointer rests on it.
        if (hint != null) first = first.hoverEvent(HoverEvent.showText(text(to, hint.replace("\n", "<newline>"), tags)));
        to.sendMessage(Component.text().append(row(key) ? get(to, "chat.row") : prefix(to)).append(first).build());
        for (int i = 1; i < lines.length; i++) rowLine(to, lines[i], tags);
        if (hint != null && shown(to, key)) {
            for (String line : hint.split("\n")) rowLine(to, line, tags);
        }
    }

    private void rowLine(Audience to, String mini, TagResolver... tags) {
        to.sendMessage(Component.text().append(get(to, "chat.row")).append(text(to, mini, tags)).build());
    }

    private static final org.bukkit.NamespacedKey HINTS = new org.bukkit.NamespacedKey("luckycasino", "hints");

    /** Whether to print a message's hint this time: only the first time ever for each player, kept with the player. */
    private boolean shown(Audience to, String key) {
        if (!(to instanceof Player p)) return true;
        var data = p.getPersistentDataContainer();
        String seen = data.getOrDefault(HINTS, org.bukkit.persistence.PersistentDataType.STRING, "");
        if (java.util.Arrays.asList(seen.split(",")).contains(key)) return false;
        data.set(HINTS, org.bukkit.persistence.PersistentDataType.STRING, seen.isEmpty() ? key : seen + "," + key);
        return true;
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

    /** {@code <money>}: what a round did to the player's money, in one form for every game (win +, loss -, even). */
    TagResolver money(Audience to, long staked, long paid, java.util.function.LongFunction<String> format) {
        long net = paid - staked;
        String key = net > 0 ? "result.up" : net == 0 ? "result.even" : "result.down";
        return tag("money", get(to, key, tag("amount", format.apply(Math.abs(net)))));
    }

    static TagResolver tag(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    static TagResolver tag(String name, Component value) {
        return Placeholder.component(name, value);
    }
}
