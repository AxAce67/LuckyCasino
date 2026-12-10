package sh.aki.luckycasino.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

final class MiniText {
    private MiniText() {}

    static Component of(String mini) {
        return MiniMessage.miniMessage().deserialize(mini);
    }

    static String escape(String text) {
        return MiniMessage.miniMessage().escapeTags(text);
    }
}
