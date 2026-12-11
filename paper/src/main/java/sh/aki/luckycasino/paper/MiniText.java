package sh.aki.luckycasino.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

/** MiniMessage text without italics, and escaping for values put into it. */
final class MiniText {
    private MiniText() {}

    static Component of(String mini) {
        return MiniMessage.miniMessage().deserialize(mini);
    }

    /** The text a player reads, without the tags. */
    static String plain(String mini) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(of(mini));
    }

    static String escape(String text) {
        return MiniMessage.miniMessage().escapeTags(text);
    }
}
