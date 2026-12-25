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
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
        return MiniMessage.miniMessage().deserialize(mini, TagResolver.resolver(TagResolver.resolver(tags), look(to)))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * Besides MiniMessage's own tags, messages use these, so that all of them look the same:
     * <ul>
     * <li>{@code <ok>}, {@code <warn>}, {@code <no>} and {@code <info>} start a message with a mark: done, look out,
     * not possible, for your information. {@code <row>} indents a line under a heading.
     * <li>{@code <cmd:'/casino vip'>} is a command that runs when clicked; {@code <suggest:'/casino limit 1000'>} goes
     * into the chat box. A second argument is what is shown, a third is for when the pointer rests on it.
     * <li>{@code <button:'/casino vip':'See it'>} and {@code <fill:'/casino limit ':'Change'>} do the same as buttons.
     * <li>{@code <link:'https://...':'Label'>} is a button that opens a page; the address is shown on it.
     * </ul>
     * The console cannot click and may lack the marks, so it gets coloured text and the commands themselves.
     */
    private TagResolver look(Audience to) {
        return look(to instanceof Player, raw(to, "chat.run"), raw(to, "chat.fill"));
    }

    static TagResolver look(boolean player, String runHint, String fillHint) {
        return TagResolver.resolver(
                mark(player, "ok", "✔ ", NamedTextColor.GREEN),
                mark(player, "warn", "⚠ ", NamedTextColor.YELLOW),
                mark(player, "no", "✖ ", NamedTextColor.RED),
                mark(player, "info", "● ", NamedTextColor.GRAY),
                TagResolver.resolver("row", Tag.selfClosingInserting(Component.text("  "))),
                command(player, "cmd", true, false, runHint),
                command(player, "suggest", false, false, fillHint),
                command(player, "button", true, true, runHint),
                command(player, "fill", false, true, fillHint),
                link(player));
    }

    private static TagResolver mark(boolean player, String name, String mark, TextColor color) {
        return TagResolver.resolver(name, player
                ? Tag.inserting(Component.text().color(NamedTextColor.WHITE).append(Component.text(mark, color)).build())
                : Tag.styling(color));
    }

    private static TagResolver link(boolean player) {
        return TagResolver.resolver("link", (given, ctx) -> {
            String url = PlainTextComponentSerializer.plainText()
                    .serialize(ctx.deserialize(given.popOr("link needs an address").value()));
            String label = given.hasNext() ? given.pop().value() : url;
            return Tag.selfClosingInserting(player
                    ? Component.text("[" + label + "]", NamedTextColor.AQUA).clickEvent(ClickEvent.openUrl(url))
                            .hoverEvent(HoverEvent.showText(Component.text(url, NamedTextColor.GRAY)))
                    : Component.text(url, NamedTextColor.YELLOW));
        });
    }

    private static TagResolver command(boolean player, String name, boolean run, boolean button, String hint) {
        return TagResolver.resolver(name, (args, ctx) -> {
            String command = args.popOr(name + " needs a command").value();
            String label = args.hasNext() ? args.pop().value() : command.strip();
            String hover = args.hasNext() ? args.pop().value() : hint;
            if (!player) {
                return Tag.selfClosingInserting(Component.text(button ? "(" + command.strip() + ")" : label, NamedTextColor.YELLOW));
            }
            return Tag.selfClosingInserting(Component.text(button ? "[" + label + "]" : label, button ? NamedTextColor.AQUA : NamedTextColor.YELLOW)
                    .clickEvent(run ? ClickEvent.runCommand(command) : ClickEvent.suggestCommand(command))
                    .hoverEvent(HoverEvent.showText(Component.text(hover, NamedTextColor.GRAY))));
        });
    }

    /**
     * Chat, all in one look: the lines of a list (/casino stats, top, odds, vip, log, limit) stand a little to the
     * right under their heading, so a block reads as one.
     */
    void send(Audience to, String key, TagResolver... tags) {
        String[] lines = raw(to, key).split("\n");
        String hint = has(key + ".hint") ? raw(to, key + ".hint") : null;
        Component first = text(to, lines[0], tags);
        // How to play: under the message the first time, after that when the pointer rests on it.
        if (hint != null) first = first.hoverEvent(HoverEvent.showText(text(to, hint.replace("\n", "<newline>"), tags)));
        to.sendMessage(Component.text().append(row(key) ? get(to, "chat.row") : Component.empty()).append(first).build());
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
