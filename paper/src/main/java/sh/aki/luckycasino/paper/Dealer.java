package sh.aki.luckycasino.paper;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The dealer behind a table: a model from the pack, or an armor stand in a black suit for players
 * without it. Turns to look at whoever is playing, and reaches over the table to deal, take chips in and pay.
 *
 * <p>With the pack the arms are models of their own, turned about the shoulder; the armor stand poses its arms.
 */
final class Dealer {
    private static final float SCALE = 0.92f;
    /** Felt height of the tables, where the hands go. */
    private static final float FELT = 0.96f;
    private static final EulerAngle DOWN = new EulerAngle(0, 0, 0);

    private final LuckyCasinoPlugin plugin;
    private final Table table;
    private final Vector3f feet;
    private final ItemDisplay model;
    private final ItemDisplay[] arms = new ItemDisplay[2];
    private final ArmorStand stand;
    private float spin;
    /** Where each hand is reaching, in the table's frame, or null when it hangs at the side. */
    private final Vector3f[] reach = new Vector3f[2];
    private BukkitTask lower;

    Dealer(LuckyCasinoPlugin plugin, Table table, Location at, Vector3f feet) {
        this.plugin = plugin;
        this.table = table;
        this.feet = new Vector3f(feet);
        this.model = table.model(plugin, at, Settings.DEALER, feet, SCALE, 0);
        for (int i = 0; i < 2; i++) {
            arms[i] = plugin.looks().packOnly(table.itemDisplay(plugin, at, plugin.picture(Settings.DEALER_ARM), armPose(i, 0)));
        }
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

    /** Shoulder {@code i} (0 on the dealer's right as the players see it, 1 on the left) in the table's frame. */
    private Vector3f shoulder(int i, float spin) {
        Vector3f side = new Vector3f(i == 0 ? 0.375f * SCALE : -0.375f * SCALE, 0, 0).rotate(new Quaternionf().rotationY(spin));
        return new Vector3f(feet).add(0, 1.5f * SCALE, 0).add(side);
    }

    /** Arm {@code i}: hanging, or pointing at its {@link #reach} spot. */
    private Transformation armPose(int i, float spin) {
        Vector3f s = shoulder(i, spin);
        Quaternionf aim = new Quaternionf();
        if (reach[i] != null) {
            Vector3f to = new Vector3f(reach[i]).sub(s);
            if (to.lengthSquared() > 1e-4f) aim.rotationTo(new Vector3f(0, -1, 0), to.normalize());
        }
        Quaternionf turn = table.turn();
        Quaternionf rot = new Quaternionf(turn).mul(aim).rotateY(spin);
        return new Transformation(new Vector3f(s).rotate(new Quaternionf(turn)), rot, new Vector3f(SCALE), new Quaternionf());
    }

    private void pose(int ticks) {
        for (int i = 0; i < 2; i++) Table.glide(arms[i], armPose(i, spin), ticks);
        if (stand.isValid()) {
            stand.setRightArmPose(standArm(0));
            stand.setLeftArmPose(standArm(1));
        }
    }

    /** The armor stand's arm raised towards its reach spot: forward by the drop from the shoulder. */
    private EulerAngle standArm(int i) {
        if (reach[i] == null) return DOWN;
        Vector3f s = shoulder(i, spin), to = new Vector3f(reach[i]).sub(s);
        double flat = Math.hypot(to.x, to.z);
        double pitch = Math.atan2(flat, -to.y); // 0 hanging, pi/2 straight out
        return new EulerAngle(-pitch, 0, 0);
    }

    /** Turns to face a point on the table (in the table's frame). */
    void look(float x, float z) {
        spin = (float) Math.atan2(x - feet.x, z - feet.z);
        if (model.isValid()) {
            Transformation t = model.getTransformation();
            model.setInterpolationDelay(0);
            model.setInterpolationDuration(6);
            model.setTransformation(new Transformation(t.getTranslation(), new Quaternionf(table.turn()).rotateY(spin),
                    t.getScale(), new Quaternionf()));
        }
        if (stand.isValid()) stand.setRotation(yaw(spin), 0);
        pose(6);
    }

    /** Looks straight ahead, at the players, hands down. */
    void rest() {
        drop();
        look(feet.x, feet.z + 2);
    }

    /** Reaches out to a spot on the felt with the nearer hand (to deal a card, move chips), then lowers it. */
    void reach(float x, float z) {
        look(x, z);
        int hand = shoulder(0, spin).distanceSquared(x, FELT, z) <= shoulder(1, spin).distanceSquared(x, FELT, z) ? 0 : 1;
        reach[hand] = new Vector3f(x, FELT + 0.05f, z);
        reach[1 - hand] = null;
        pose(4);
        lowerAfter(10);
    }

    /** Both hands sweep over a spot on the felt: taking chips in. */
    void sweep(float x, float z) {
        look(x, z);
        reach[0] = new Vector3f(x + 0.15f, FELT + 0.03f, z);
        reach[1] = new Vector3f(x - 0.15f, FELT + 0.03f, z);
        pose(5);
        lowerAfter(14);
    }

    /** "No more bets": a hand held out flat over the layout. */
    void wave() {
        look(feet.x, feet.z + 2);
        Vector3f s = shoulder(0, spin);
        reach[0] = new Vector3f(s.x, s.y - 0.15f, s.z + 1);
        reach[1] = null;
        pose(4);
        lowerAfter(20);
    }

    /** Hands together in front, cards riffled between them: shuffling while the table waits. Lowers by itself. */
    void shuffle() {
        rest();
        for (int beat = 0; beat < 4; beat++) {
            boolean up = beat % 2 == 0;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!model.isValid() && !stand.isValid()) return;
                Vector3f front = new Vector3f(feet).add(0, 0, 0.5f);
                reach[0] = new Vector3f(front.x + 0.1f, FELT + (up ? 0.16f : 0.06f), front.z);
                reach[1] = new Vector3f(front.x - 0.1f, FELT + (up ? 0.06f : 0.16f), front.z);
                pose(4);
            }, 2L + 5L * beat);
        }
        lowerAfter(24);
    }

    /** Glances along the players' side of the table. */
    void glance() {
        float x = (float) (java.util.concurrent.ThreadLocalRandom.current().nextDouble(-1.2, 1.2));
        look(feet.x + x, feet.z + 2);
    }

    /** Hands back down. */
    void drop() {
        if (lower != null) lower.cancel();
        lower = null;
        reach[0] = reach[1] = null;
        pose(6);
    }

    private void lowerAfter(int ticks) {
        if (lower != null) lower.cancel();
        lower = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            lower = null;
            reach[0] = reach[1] = null;
            pose(6);
        }, ticks);
    }
}
