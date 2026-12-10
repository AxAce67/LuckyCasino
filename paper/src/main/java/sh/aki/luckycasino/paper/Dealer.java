package sh.aki.luckycasino.paper;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The dealer behind a table: a model from the pack, or an armor stand in a black suit for players
 * without it. Turns to look at whoever is playing.
 */
final class Dealer {
    private static final float SCALE = 0.92f;

    private final Table table;
    private final Vector3f feet;
    private final ItemDisplay model;
    private final ArmorStand stand;

    Dealer(LuckyCasinoPlugin plugin, Table table, Location at, Vector3f feet) {
        this.table = table;
        this.feet = new Vector3f(feet);
        this.model = table.model(plugin, at, Settings.DEALER, feet, SCALE, 0);
        Location standAt = table.at(at.getWorld(), feet.x, feet.y, feet.z);
        standAt.setYaw(yaw(0));
        this.stand = at.getWorld().spawn(standAt, ArmorStand.class, s -> {
            plugin.tag(s, table.id);
            s.setPersistent(false);
            s.setInvulnerable(true);
            s.setGravity(false);
            s.setMarker(true);
            s.setBasePlate(false);
            s.setArms(true);
            s.setSilent(true);
            s.getEquipment().setItem(EquipmentSlot.HEAD, new ItemStack(Material.PLAYER_HEAD));
            s.getEquipment().setItem(EquipmentSlot.CHEST, suit(Material.LEATHER_CHESTPLATE));
            s.getEquipment().setItem(EquipmentSlot.LEGS, suit(Material.LEATHER_LEGGINGS));
            s.getEquipment().setItem(EquipmentSlot.FEET, suit(Material.LEATHER_BOOTS));
            for (EquipmentSlot slot : EquipmentSlot.values()) s.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
        });
        table.parts.add(stand);
        plugin.looks().plainOnly(stand);
    }

    private static ItemStack suit(Material m) {
        ItemStack item = new ItemStack(m);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        meta.setColor(Color.fromRGB(0x1c1c24));
        item.setItemMeta(meta);
        return item;
    }

    /** World yaw for a turn of {@code spin} radians in the table's frame. */
    private float yaw(float spin) {
        return table.facing + (float) Math.toDegrees(-spin);
    }

    /** Turns to face a point on the table (in the table's frame). */
    void look(float x, float z) {
        float spin = (float) Math.atan2(x - feet.x, z - feet.z);
        if (model.isValid()) {
            Transformation t = model.getTransformation();
            model.setInterpolationDelay(0);
            model.setInterpolationDuration(6);
            model.setTransformation(new Transformation(t.getTranslation(), new Quaternionf(table.turn()).rotateY(spin),
                    t.getScale(), new Quaternionf()));
        }
        if (stand.isValid()) stand.setRotation(yaw(spin), 0);
    }

    /** Looks straight ahead, at the players. */
    void rest() {
        look(feet.x, feet.z + 2);
    }
}
