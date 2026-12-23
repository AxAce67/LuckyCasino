package sh.aki.luckycasino.paper;

import java.util.List;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

/** Picks a picture by its name, which Minecraft can do from 1.21.4 on. Only {@link Pictures} uses it. */
final class NamedModel {
    private NamedModel() {
    }

    static void set(ItemMeta meta, String model) {
        CustomModelDataComponent data = meta.getCustomModelDataComponent();
        data.setStrings(List.of(model));
        meta.setCustomModelDataComponent(data);
    }
}
