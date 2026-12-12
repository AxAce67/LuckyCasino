package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A game placed in the world, built from display entities. The entities are not saved with the
 * chunk: they are made when the chunk loads and dropped when it unloads, so nothing is left behind.
 *
 * <p>Layout is in the table's own frame: x to its right, y up, z out of its front (towards the
 * players), origin at the middle of the block it stands in. {@link #facing} turns that frame to the world.
 */
abstract class Table {
    /**
     * How long a round's result stays on the table before it is cleared for the next one. Any bet or click that
     * starts the next round clears it at once.
     */
    static final int RESULT_TICKS = 60;

    final UUID id;
    final String world;
    final int x, y, z;
    /** Degrees, a multiple of 90: 0 faces south (+z), 90 west, 180 north, 270 east. */
    final int facing;

    protected final List<Entity> parts = new ArrayList<>();
    /**
     * The barriers this table last put down, as offsets from its base, saved with it: when its shape changes in an
     * update, the old ones are taken away even where the new shape has none. Null for tables saved before this.
     */
    List<int[]> barriers;

    Table(UUID id, String world, int x, int y, int z, int facing) {
        this.id = id;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = Math.floorMod(facing, 360);
    }

    /** The game's name in tables.yml and commands. */
    abstract String game();

    abstract boolean spawned();

    /** Makes the entities. Called with the chunk loaded and nothing spawned. */
    protected abstract void build(LuckyCasinoPlugin plugin, World w, Location at);

    /** Ends any game in progress now and pays (chunk unload, removal, plugin stop). */
    abstract void finish(LuckyCasinoPlugin plugin);

    /**
     * Ends the table for good (removed, server stopping): like {@link #finish}, and whatever is still on it is settled
     * now. {@link #finish} alone (chunk unloading, a reload) may leave bets that can't be taken back on the table,
     * since the table comes back.
     */
    void close(LuckyCasinoPlugin plugin) {
        finish(plugin);
    }

    /** Right-click on one of the table's clickable parts. */
    abstract void use(LuckyCasinoPlugin plugin, Player p, Entity part);

    /** Left-click on one of the table's clickable parts. */
    abstract void hit(LuckyCasinoPlugin plugin, Player p, Entity part);

    /** Sneak + right-click, the same at every table: the chips to bet with, and this table's own buttons. */
    void sneak(LuckyCasinoPlugin plugin, Player p, Entity part) {
        new ChipMenu(plugin, p, () -> chipChanged(plugin, p), extras(plugin, p)).open();
    }

    /** A chip was picked in the menu. */
    protected void chipChanged(LuckyCasinoPlugin plugin, Player p) {
        p.sendActionBar(plugin.lang().get(p, "status", Lang.tag("amount", plugin.money().format(plugin.money().balance(p))),
                Lang.tag("bet", plugin.money().format(plugin.chips().get(p)))));
    }

    /** Buttons of this table's own under the chips. */
    protected java.util.List<ChipMenu.Extra> extras(LuckyCasinoPlugin plugin, Player p) {
        return java.util.List.of();
    }

    /** Forgets references to the entities once they are removed. */
    protected void cleared() {}

    final void spawn(LuckyCasinoPlugin plugin) {
        World w = Bukkit.getWorld(world);
        // Built, not "valid": a table's entities stop being valid while its chunk is only partly loaded (a player
        // a little way off), and building again then would leave the first set standing beside the second.
        if (w == null || built) return;
        despawn();
        sweep(plugin, w);
        built = true;
        try {
            build(plugin, w, base(w));
        } catch (RuntimeException e) {
            // One broken table must not stop the plugin or leave half its entities behind.
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Could not build the " + game() + " at " + x + " " + y + " " + z, e);
            despawn();
            return;
        }
        // Not while the chunk is still loading.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (placeBarriers(w)) plugin.tables().save();
        });
    }

    /**
     * A solid part of the table, in its frame: blocks whose centre falls inside get a barrier, from {@code from}
     * blocks above the base up to {@code to}. Display entities have no collision; barriers stop players walking
     * through and keep clicks from reaching the ground behind.
     */
    protected record Solid(float x0, float z0, float x1, float z1, int from, int to) {}

    protected List<Solid> solids() {
        return List.of();
    }

    /** The blocks this table fills with barriers. */
    final List<org.bukkit.block.Block> footprint(World w) {
        List<org.bukkit.block.Block> out = new ArrayList<>();
        Quaternionf back = new Quaternionf(turn()).conjugate();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Vector3f local = new Vector3f(dx, 0, dz).rotate(back);
                for (Solid s : solids()) {
                    if (local.x < s.x0() - 1e-3 || local.x > s.x1() + 1e-3 || local.z < s.z0() - 1e-3 || local.z > s.z1() + 1e-3) continue;
                    for (int h = s.from(); h < s.to(); h++) out.add(w.getBlockAt(x + dx, y + h, z + dz));
                }
            }
        }
        return out;
    }

    /**
     * Barriers go only where there is air, so nothing built there is lost; ones left from an older shape go.
     * Returns whether the record of them changed.
     */
    final boolean placeBarriers(World w) {
        List<org.bukkit.block.Block> now = footprint(w);
        java.util.Set<org.bukkit.block.Block> keep = new java.util.HashSet<>(now);
        if (barriers != null) {
            for (int[] o : barriers) {
                org.bukkit.block.Block b = w.getBlockAt(x + o[0], y + o[1], z + o[2]);
                if (!keep.contains(b) && b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
            }
        }
        List<int[]> placed = new ArrayList<>();
        for (org.bukkit.block.Block b : now) {
            if (b.getType().isAir()) b.setType(Material.BARRIER, false);
            if (b.getType() == Material.BARRIER) placed.add(new int[] {b.getX() - x, b.getY() - y, b.getZ() - z});
        }
        boolean changed = barriers == null || !same(barriers, placed);
        barriers = placed;
        return changed;
    }

    private static boolean same(List<int[]> a, List<int[]> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!java.util.Arrays.equals(a.get(i), b.get(i))) return false;
        return true;
    }

    final void clearBarriers(World w) {
        for (org.bukkit.block.Block b : footprint(w)) {
            if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
        }
        if (barriers != null) {
            for (int[] o : barriers) {
                org.bukkit.block.Block b = w.getBlockAt(x + o[0], y + o[1], z + o[2]);
                if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
            }
        }
    }

    /** Whether a block is part of the table, or the ground under it: not to be broken or built on. */
    final boolean covers(org.bukkit.block.Block block) {
        if (!block.getWorld().getName().equals(world)) return false;
        int dx = block.getX() - x, dy = block.getY() - y, dz = block.getZ() - z;
        if (Math.abs(dx) > 4 || Math.abs(dz) > 4 || dy < -1 || dy > 2) return false;
        Vector3f local = new Vector3f(dx, 0, dz).rotate(new Quaternionf(turn()).conjugate());
        for (Solid s : solids()) {
            if (local.x >= s.x0() - 1e-3 && local.x <= s.x1() + 1e-3 && local.z >= s.z0() - 1e-3 && local.z <= s.z1() + 1e-3) return true;
        }
        return false;
    }

    /** Whether this table's entities are out in the world (they may be paused, with the chunk partly loaded). */
    private boolean built;

    final void despawn() {
        // Every part, valid or not: a paused one would otherwise stay behind.
        for (Entity e : parts) if (!e.isDead()) e.remove();
        parts.clear();
        built = false;
        cleared();
    }

    /** Takes away any parts of this table still in the chunks around it, from before. */
    private void sweep(LuckyCasinoPlugin plugin, World w) {
        String mine = id.toString();
        for (int cx = (x >> 4) - 1; cx <= (x >> 4) + 1; cx++) {
            for (int cz = (z >> 4) - 1; cz <= (z >> 4) + 1; cz++) {
                if (!w.isChunkLoaded(cx, cz)) continue;
                for (Entity e : w.getChunkAt(cx, cz).getEntities()) {
                    if (mine.equals(plugin.tableId(e))) e.remove();
                }
            }
        }
    }

    boolean inChunk(World w, int chunkX, int chunkZ) {
        return w.getName().equals(world) && x >> 4 == chunkX && z >> 4 == chunkZ;
    }

    Location base(World w) {
        return new Location(w, x + 0.5, y, z + 0.5);
    }

    /** A point in the table's frame, in the world. */
    Location at(World w, float lx, float ly, float lz) {
        Vector3f v = new Vector3f(lx, ly, lz).rotate(turn());
        return base(w).add(v.x, v.y, v.z);
    }

    Quaternionf turn() {
        // Facing 0 keeps the front on +z; each 90 degrees turns the front clockwise seen from above (south, west, north, east).
        return new Quaternionf().rotationY((float) Math.toRadians(-facing));
    }

    /** A box of a block, centred at {@code c} with size {@code s}, optionally tipped about {@code pivot} around x. */
    protected Transformation box(Vector3f c, Vector3f s, Vector3f pivot, float tip) {
        Quaternionf turn = turn();
        Quaternionf tipRot = new Quaternionf().rotationX(tip);
        // Block models span 0..1 from their corner, so move the corner to c - s/2 (then tip about the pivot).
        Vector3f corner = new Vector3f(c).sub(new Vector3f(s).mul(0.5f));
        Vector3f local = pivot == null ? corner : new Vector3f(corner).sub(pivot).rotate(tipRot).add(pivot);
        Vector3f t = local.rotate(new Quaternionf(turn));
        Quaternionf left = new Quaternionf(turn).mul(tipRot);
        return new Transformation(t, left, new Vector3f(s), new Quaternionf());
    }

    /** An item standing upright, facing the front. */
    protected Transformation item(Vector3f c, float scale) {
        Quaternionf turn = turn();
        return new Transformation(new Vector3f(c).rotate(new Quaternionf(turn)), turn, new Vector3f(scale), new Quaternionf());
    }

    /** An item lying flat on a surface, its top towards the back of the table, turned by {@code spin} radians. */
    protected Transformation flat(Vector3f c, float scale, float spin) {
        Quaternionf turn = turn();
        Quaternionf rot = new Quaternionf(turn).rotateY(spin).rotateX((float) -Math.PI / 2);
        return new Transformation(new Vector3f(c).rotate(new Quaternionf(turn)), rot, new Vector3f(scale), new Quaternionf());
    }

    /** Moves a display smoothly to {@code to} over {@code ticks} (shown by the client between the two states). */
    protected static void glide(Display d, Transformation to, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(to);
    }

    protected void prepare(LuckyCasinoPlugin plugin, Display d) {
        plugin.tag(d, id);
        d.setPersistent(false);
        d.setViewRange(0.6f);
        // Lit evenly, so the table reads the same in a dark hall.
        d.setBrightness(new Display.Brightness(15, 15));
    }

    /**
     * A block part seen only without the pack, centred on {@code c} and turned by {@code yaw} radians about y
     * (turning +z towards +x).
     */
    protected BlockDisplay plainTurned(LuckyCasinoPlugin plugin, Location at, Material m, Vector3f c, Vector3f s, float yaw) {
        Quaternionf spin = new Quaternionf().rotationY(yaw);
        Vector3f corner = new Vector3f(s).mul(-0.5f).rotate(spin).add(c).rotate(turn());
        Transformation t = new Transformation(corner, new Quaternionf(turn()).mul(spin), new Vector3f(s), new Quaternionf());
        BlockData data = m.createBlockData();
        BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, b -> {
            prepare(plugin, b);
            b.setBlock(data);
            b.setTransformation(t);
        });
        parts.add(d);
        return plugin.looks().plainOnly(d);
    }

    protected BlockDisplay block(LuckyCasinoPlugin plugin, Location at, Material m, Vector3f c, Vector3f s) {
        BlockData data = m.createBlockData();
        Transformation t = box(c, s, null, 0);
        BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, b -> {
            prepare(plugin, b);
            b.setBlock(data);
            b.setTransformation(t);
        });
        parts.add(d);
        return d;
    }

    protected ItemDisplay itemDisplay(LuckyCasinoPlugin plugin, Location at, ItemStack stack, Transformation t) {
        ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, i -> {
            prepare(plugin, i);
            i.setItemStack(stack);
            i.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            i.setTransformation(t);
        });
        parts.add(d);
        return d;
    }

    /**
     * A model from the pack, seen only by players who loaded it. Its bottom centre sits at {@code bottom}
     * (item displays centre a model, so it is lifted by half a block), turned by {@code spin} radians.
     */
    ItemDisplay model(LuckyCasinoPlugin plugin, Location at, String model, Vector3f bottom, float scale, float spin) {
        Vector3f c = new Vector3f(bottom).add(0, 0.5f * scale, 0).rotate(turn());
        Transformation t = new Transformation(c, new Quaternionf(turn()).rotateY(spin), new Vector3f(scale), new Quaternionf());
        return plugin.looks().packOnly(itemDisplay(plugin, at, plugin.picture(model), t));
    }

    /** A block part seen only by players without the pack (the pack's model replaces it). */
    protected BlockDisplay plainBlock(LuckyCasinoPlugin plugin, Location at, Material m, Vector3f c, Vector3f s) {
        return plugin.looks().plainOnly(block(plugin, at, m, c, s));
    }

    protected TextDisplay text(LuckyCasinoPlugin plugin, Location at, float scale) {
        TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, t -> {
            prepare(plugin, t);
            t.setBillboard(Display.Billboard.CENTER);
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
        parts.add(d);
        return d;
    }

    protected Interaction clickable(LuckyCasinoPlugin plugin, Location at, float width, float height) {
        Interaction i = at.getWorld().spawn(at, Interaction.class, e -> {
            plugin.tag(e, id);
            e.setPersistent(false);
            e.setInteractionWidth(width);
            e.setInteractionHeight(height);
            e.setResponsive(true);
        });
        parts.add(i);
        return i;
    }

    /**
     * Words on a sign at the table, in the server's language (everyone around sees the same sign): the message
     * {@code key} with each {@code <name>} in {@code namesAndValues} put in. Casino terms printed on the felt (PLAYER,
     * PASS LINE, JOKER) stay as they are, as at a casino.
     */
    static String sign(LuckyCasinoPlugin plugin, String key, Object... namesAndValues) {
        String s = plugin.lang().raw(Bukkit.getConsoleSender(), key);
        for (int i = 0; i + 1 < namesAndValues.length; i += 2) {
            s = s.replace("<" + namesAndValues[i] + ">", String.valueOf(namesAndValues[i + 1]));
        }
        return s;
    }

    // --- Paying out on the table, shared by every game ---

    /**
     * A stack of chips at {@code spot} making up {@code amount} as a cashier would: the biggest chips at the bottom,
     * then smaller ones, at most {@link #PILE} high (a big amount shows its biggest chips only).
     */
    protected List<ItemDisplay> chipPile(LuckyCasinoPlugin plugin, Location at, List<Long> values, Vector3f spot, long amount, float size) {
        List<Integer> colours = new ArrayList<>();
        long left = amount;
        for (int i = values.size() - 1; i >= 0 && colours.size() < PILE; i--) {
            long v = values.get(i);
            while (left >= v && colours.size() < PILE) {
                colours.add(i);
                left -= v;
            }
        }
        if (colours.isEmpty()) colours.add(0);
        List<ItemDisplay> out = new ArrayList<>();
        for (int h = 0; h < colours.size(); h++) {
            out.add(itemDisplay(plugin, at, Blackjack.picture(plugin.settings().blackjack().chipItem(), Settings.chipModel(colours.get(h)),
                    Component.text("chip")), flat(new Vector3f(spot).add(0, 0.008f * h, 0), size, h * 0.7f)));
        }
        return out;
    }

    /** The most chips in one stack on the felt. */
    protected static final int PILE = 8;

    /** Moves a stack of chips to {@code spot}, keeping its height, over {@code ticks}. */
    protected void slidePile(List<ItemDisplay> pile, Vector3f spot, float size, int ticks) {
        for (int h = 0; h < pile.size(); h++) glide(pile.get(h), flat(new Vector3f(spot).add(0, 0.008f * h, 0), size, h * 0.7f), ticks);
    }

    /**
     * Settles one stake on the felt: lost, the chips at {@code spot} go to the dealer's {@code tray}; won, the
     * winnings come from the tray and stop beside them. {@code order} staggers one stake after another.
     * Returns what it put on the table, to be cleared with the round.
     */
    protected List<Entity> settleStake(LuckyCasinoPlugin plugin, Location at, List<Long> values, Vector3f spot, float size,
            long amount, long back, Vector3f tray, int order) {
        List<Entity> out = new ArrayList<>();
        List<ItemDisplay> stake = chipPile(plugin, at, values, spot, amount, size);
        out.addAll(stake);
        if (back <= 0) {
            later(plugin, () -> slidePile(stake, tray, size, 6), 6 + 2L * order);
            later(plugin, () -> stake.forEach(Entity::remove), 14 + 2L * order);
        } else if (back > amount) {
            List<ItemDisplay> win = chipPile(plugin, at, values, tray, back - amount, size);
            out.addAll(win);
            Vector3f beside = new Vector3f(spot).add(size * 0.65f, 0, 0.02f);
            later(plugin, () -> slidePile(win, beside, size, 6), 14 + 3L * order);
        }
        return out;
    }

    /** The sounds of the dealer taking chips in and paying out, after {@link #settleStake}. */
    protected void chipSounds(LuckyCasinoPlugin plugin, World w, boolean swept, boolean paid) {
        if (swept) later(plugin, () -> {
            if (spawned()) w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_CHAIN_BREAK, 0.6f, 1.2f);
        }, 8);
        if (paid) later(plugin, () -> {
            if (spawned()) w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.5f);
        }, 16);
    }

    /** The dealer's hands at the settling: sweeping the losing chips in, then pushing the winnings out. */
    protected void dealerSettles(LuckyCasinoPlugin plugin, Dealer dealer, Vector3f lost, Vector3f won) {
        if (dealer == null) return;
        if (lost != null) later(plugin, () -> {
            if (spawned()) dealer.sweep(lost.x, lost.z);
        }, 4);
        if (won != null) later(plugin, () -> {
            if (spawned()) dealer.reach(won.x, won.z);
        }, lost != null ? 16 : 12);
    }

    /** A glowing gold plate over a winning place on the felt, with a little sparkle. */
    protected BlockDisplay winPlate(LuckyCasinoPlugin plugin, Location at, float x, float y, float z, float width, float depth) {
        BlockDisplay glow = block(plugin, at, Material.YELLOW_STAINED_GLASS, new Vector3f(x, y + 0.004f, z), new Vector3f(width, 0.002f, depth));
        glow.setGlowing(true);
        glow.setGlowColorOverride(Color.fromRGB(0xffc83a));
        at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at(at.getWorld(), x, y + 0.1f, z), 5, width / 3, 0.03, depth / 3, 0);
        return glow;
    }

    /** The winners' take ("Name +amount" lines), growing in and rising over the table. */
    protected TextDisplay winText(LuckyCasinoPlugin plugin, Location over, List<String> lines, float scale) {
        TextDisplay t = text(plugin, over, 0.1f);
        t.text(MiniText.of(String.join("\n", lines.subList(0, Math.min(4, lines.size())))));
        // A billboard turns its offset with the viewer, so it grows in place and rises by teleporting.
        t.setTeleportDuration(10);
        later(plugin, () -> {
            if (!t.isValid()) return;
            glide(t, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()), 6);
            t.teleport(t.getLocation().add(0, 0.25, 0));
        }, 2);
        return t;
    }

    /** A word over the table (a hand, a total), popping in. */
    protected TextDisplay popText(LuckyCasinoPlugin plugin, Location over, String mini, float scale) {
        TextDisplay t = text(plugin, over, 0.05f);
        t.text(MiniText.of(mini));
        later(plugin, () -> glide(t, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()), 4), 2);
        return t;
    }

    /** Fireworks and a fanfare for a big win. */
    protected static void bigWin(Location over) {
        World w = over.getWorld();
        w.spawnParticle(Particle.FIREWORK, over, 40, 0.6, 0.3, 0.6, 0.08);
        w.playSound(over, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1f);
        w.playSound(over, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.4f);
    }

    /**
     * Turns a card lying at {@code spot} over: it lifts onto its long edge, shows {@code face}, and lies flat again.
     */
    protected void flipCard(LuckyCasinoPlugin plugin, ItemDisplay card, Vector3f spot, float scale, float spin, ItemStack face) {
        if (card == null || !card.isValid() || !spawned()) return;
        Vector3f lifted = new Vector3f(spot).add(0, 0.07f, 0).rotate(turn());
        Quaternionf edge = new Quaternionf(turn()).rotateY(spin).rotateX((float) -Math.PI / 2).rotateY((float) Math.PI / 2);
        glide(card, new Transformation(lifted, edge, new Vector3f(scale), new Quaternionf()), 3);
        later(plugin, () -> {
            if (!card.isValid()) return;
            card.setItemStack(face);
            glide(card, flat(spot, scale, spin), 3);
        }, 3);
        card.getWorld().playSound(card.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 0.9f);
    }

    // --- The table lamp: a small light on a post at the back corner, showing how the table stands ---

    protected enum Lamp { IDLE, BETTING, PLAYING, WIN }

    private BlockDisplay lampHead;
    private Lamp lampState;
    private org.bukkit.scheduler.BukkitTask lampFlash;

    /** Where the lamp's post stands, in the table's frame; null for none. By default the back left corner. */
    protected Vector3f lampSpot() {
        List<Solid> s = solids();
        if (s.isEmpty()) return null;
        Solid b = s.get(0);
        return new Vector3f(b.x0() + 0.07f, b.to() - 0.04f, b.z0() + 0.07f);
    }

    /** Sets the lamp: grey when the table is free, green while bets are open, amber in play, flashing gold on a win. */
    protected void lamp(LuckyCasinoPlugin plugin, Lamp state) {
        if (!spawned() || plugin == null) return;
        Vector3f spot = lampSpot();
        if (spot == null) return;
        if (lampHead == null || !lampHead.isValid()) {
            World w = Bukkit.getWorld(world);
            if (w == null) return;
            Location at = base(w);
            block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(spot.x, spot.y + 0.17f, spot.z), new Vector3f(0.025f, 0.34f, 0.025f));
            block(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(spot.x, spot.y + 0.01f, spot.z), new Vector3f(0.08f, 0.02f, 0.08f));
            lampState = null;
            lampHead = block(plugin, at, Material.LIGHT_GRAY_CONCRETE, new Vector3f(spot.x, spot.y + 0.39f, spot.z), new Vector3f(0.09f, 0.1f, 0.09f));
        }
        if (state == null || state == lampState && state != Lamp.WIN) return;
        lampState = state;
        if (lampFlash != null) lampFlash.cancel();
        lampFlash = null;
        switch (state) {
            case IDLE -> lampHead.setBlock(Material.LIGHT_GRAY_CONCRETE.createBlockData());
            case BETTING -> lampHead.setBlock(Material.LIME_CONCRETE.createBlockData());
            case PLAYING -> lampHead.setBlock(Material.ORANGE_CONCRETE.createBlockData());
            case WIN -> {
                BlockDisplay head = lampHead;
                int[] n = {0};
                lampFlash = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                    if (!head.isValid() || n[0] >= 12) {
                        if (lampFlash != null) lampFlash.cancel();
                        lampFlash = null;
                        return;
                    }
                    head.setBlock((n[0]++ % 2 == 0 ? Material.GOLD_BLOCK : Material.YELLOW_CONCRETE).createBlockData());
                }, 0, 4);
            }
        }
    }

    /**
     * Every two seconds while a player is near: what the table does on its own (a dealer shuffling or looking
     * round, chips clicking while bets are down). {@code beat} counts up.
     */
    void ambient(LuckyCasinoPlugin plugin, int beat) {}

    /** Chips clicking somewhere on the table, now and then. */
    protected void clatter(World w) {
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        if (r.nextInt(3) == 0) return;
        w.playSound(base(w).add(r.nextDouble(-0.8, 0.8), 1, r.nextDouble(-0.4, 0.4)), Sound.BLOCK_STONE_BUTTON_CLICK_ON,
                0.12f, 1.7f + 0.3f * r.nextFloat());
    }

    /** The last seconds of betting tick away aloud. */
    protected void tickAloud(World w, int left) {
        if (left <= 3 && spawned()) w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, left == 1 ? 2f : 1.6f);
    }

    /** "No more bets": the dealer rings the table closed. */
    protected void closeBell(World w) {
        if (spawned()) w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.2f);
    }

    protected static void later(LuckyCasinoPlugin plugin, Runnable r, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    static boolean isPart(LuckyCasinoPlugin plugin, Entity e) {
        return e.getPersistentDataContainer().has(plugin.tableKey(), PersistentDataType.STRING);
    }
}
