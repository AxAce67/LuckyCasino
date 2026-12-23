package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.TreeMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * How an item says which picture of the pack it shows. From 1.21.4 on it carries the picture's name, and the pack has
 * an item definition that looks for it. Before that Minecraft only knew numbers, looked up in the item's own model.
 */
final class Pictures {
    /** Whether this server's Minecraft can pick a picture by name. */
    static final boolean BY_NAME = byName(Bukkit.getMinecraftVersion());

    private Pictures() {
    }

    static boolean byName(String minecraft) {
        String[] v = minecraft.split("[.\\-]");
        return !v[0].equals("1") || Integer.parseInt(v[1]) > 21 || v.length > 2 && v[1].equals("21") && Integer.parseInt(v[2]) >= 4;
    }

    static void set(ItemMeta meta, String model) {
        if (BY_NAME) {
            NamedModel.set(meta, model);
        } else {
            meta.setCustomModelData(number(model));
        }
    }

    /** Always the same for one name, as tables that stand in the world keep it. Below 2^24, which a float holds exactly. */
    static int number(String model) {
        return (model.hashCode() & 0x7fffff) + 1;
    }

    /**
     * The model of a plain item before 1.21.4, with its pictures added: what the pack puts in place of the game's own,
     * so it has to look like that one too.
     */
    static String itemModel(Material item, List<String> models) {
        TreeMap<Integer, String> byNumber = new TreeMap<>(); // the game takes the last one that is not above the item's number
        for (String model : models) byNumber.put(number(model), model);
        StringBuilder cases = new StringBuilder();
        byNumber.forEach((number, model) -> {
            if (!cases.isEmpty()) cases.append(',');
            cases.append("{\"predicate\":{\"custom_model_data\":").append(number).append("},\"model\":\"").append(Pack.modelPath(model)).append("\"}");
        });
        String name = item.getKey().getKey();
        String look = item.isBlock() && item.isOccluding() ? "\"parent\":\"minecraft:block/" + name + "\""
                : "\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/" + name + "\"}";
        return "{" + look + ",\"overrides\":[" + cases + "]}";
    }
}
