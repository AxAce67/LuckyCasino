package sh.aki.luckycasino.paper;

import com.destroystokyo.paper.profile.PlayerProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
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
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.Ranking;

/**
 * A leaderboard standing in the world (or, {@code vip}, the VIP board: the biggest bettors with their ranks, and
 * the ranks with what they take and give back, in violet and ice blue): a black board in a gold frame on two posts, ringed with chasing bulbs.
 * Two columns, this week's biggest winners and the biggest single wins, ten each, the top three with their
 * heads; refreshed every half minute. Right-click it for this week in chat, left-click for the biggest wins.
 */
final class TopBoard extends Table {
    private static final int SHOWN = 10;
    /**
     * The board: half its width, its bottom and top above the ground, and where text goes: in front of the red band and
     * gold rules (whose faces stand to 0.056), or they hide it.
     */
    private static final float HALF = 2.0f, BOTTOM = 0.85f, TOP = 2.95f, FACE = 0.066f;
    /** Rows of names: text scale, height of a line (10 pixels of 1/40 block), and the top of the first. */
    private static final float ROW_SCALE = 0.42f, ROW = 0.25f * ROW_SCALE, ROWS_TOP = TOP - 0.84f;
    private static final float BULB_STEP = 0.25f;
    private final Material lit_, dim, band;
    private final String key;
    /** The VIP board instead of the leaderboard. */
    final boolean vip;
    private static final String[] MEDAL = {"<#ffc83a>", "<#d0d6dc>", "<#d08a4a>"};
    /** Heads with their skins, fetched once a server run. */
    private static final Map<UUID, PlayerProfile> PROFILES = new ConcurrentHashMap<>();
    /** When a skin lookup last failed or began, so it isn't asked for again too soon. */
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<>();
    private static final long RETRY_MILLIS = 30 * 60_000;

    private LuckyCasinoPlugin plugin;
    private final List<Interaction> hits = new ArrayList<>();
    private final List<BlockDisplay> bulbs = new ArrayList<>();
    private final List<Boolean> lit = new ArrayList<>();
    /** Per column: ranks, names, amounts. */
    private final TextDisplay[][] cols = new TextDisplay[2][3];
    private final ItemDisplay[][] heads = new ItemDisplay[2][3];
    private final UUID[][] headOf = new UUID[2][3];
    private TextDisplay title;
    private BukkitTask timer, lights;
    private int phase;

    TopBoard(UUID id, String world, int x, int y, int z, int facing) {
        this(id, world, x, y, z, facing, false);
    }

    TopBoard(UUID id, String world, int x, int y, int z, int facing, boolean vip) {
        super(id, world, x, y, z, facing);
        this.vip = vip;
        lit_ = vip ? Material.LIGHT_BLUE_CONCRETE : Material.YELLOW_CONCRETE;
        dim = vip ? Material.PURPLE_CONCRETE : Material.BROWN_CONCRETE;
        band = vip ? Material.PURPLE_CONCRETE : Material.RED_CONCRETE;
        key = vip ? "board.vip." : "board.";
    }

    @Override
    String game() {
        return vip ? "vip" : "top";
    }

    @Override
    boolean spawned() {
        return title != null && title.isValid();
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF, -0.15f, HALF, 0.15f, 0, 3));
    }

    /** Left and right edge of a column. */
    private static float x0(int c) {
        return c == 0 ? -HALF + 0.08f : 0.06f;
    }

    private static float x1(int c) {
        return c == 0 ? -0.06f : HALF - 0.08f;
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        // Posts and feet.
        for (float px : new float[] {-1.45f, 1.45f}) {
            block(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(px, 0.03f, 0), new Vector3f(0.42f, 0.06f, 0.42f));
            block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(px, BOTTOM / 2, 0), new Vector3f(0.13f, BOTTOM, 0.13f));
            block(plugin, at, Material.GOLD_BLOCK, new Vector3f(px, 0.08f, 0), new Vector3f(0.17f, 0.04f, 0.17f));
        }
        float h = TOP - BOTTOM, mid = (TOP + BOTTOM) / 2, t = 0.045f;
        // The board, its gold frame, a dark red band behind the title, and gold rules.
        block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, mid, 0), new Vector3f(2 * HALF, h, 0.1f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, TOP - t / 2, 0), new Vector3f(2 * HALF + 0.02f, t, 0.13f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, BOTTOM + t / 2, 0), new Vector3f(2 * HALF + 0.02f, t, 0.13f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(-HALF + t / 2, mid, 0), new Vector3f(t, h, 0.13f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(HALF - t / 2, mid, 0), new Vector3f(t, h, 0.13f));
        BlockDisplay bandBlock = block(plugin, at, band, new Vector3f(0, TOP - 0.29f, 0.004f), new Vector3f(2 * HALF - 2 * t, 0.5f, 0.1f));
        bandBlock.setBrightness(new Display.Brightness(9, 9));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, TOP - 0.555f, 0.006f), new Vector3f(2 * HALF - 2 * t, 0.018f, 0.1f));
        float ruleTop = ROWS_TOP + 0.2f, ruleBottom = BOTTOM + 0.14f;
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, (ruleTop + ruleBottom) / 2, 0.006f), new Vector3f(0.012f, ruleTop - ruleBottom, 0.1f));
        bulbs(plugin, at);

        Lang lang = plugin.lang();
        var server = Bukkit.getConsoleSender();
        title = face(plugin, at, 0, TOP - 0.3f, 0.9f);
        title.text(lang.get(server, key + "title"));
        face(plugin, at, 0, TOP - 0.5f, 0.4f).text(lang.get(server, key + "subtitle"));
        for (int c = 0; c < 2; c++) {
            face(plugin, at, (x0(c) + x1(c)) / 2, ROWS_TOP + 0.06f, 0.45f).text(lang.get(server, key + (c == 0 ? "left" : "right")));
            cols[c][0] = face(plugin, at, x0(c) + 0.12f, ROWS_TOP, ROW_SCALE);
            cols[c][1] = face(plugin, at, x0(c) + 0.42f, ROWS_TOP, ROW_SCALE);
            cols[c][1].setAlignment(TextDisplay.TextAlignment.LEFT);
            cols[c][2] = face(plugin, at, x1(c) - 0.04f, ROWS_TOP, ROW_SCALE);
            cols[c][2].setAlignment(TextDisplay.TextAlignment.RIGHT);
        }
        face(plugin, at, 0, BOTTOM + 0.065f, 0.3f).text(lang.get(server, key + "footer"));
        for (float cx : new float[] {-1.3f, 0, 1.3f}) hits.add(clickable(plugin, at(w, cx, BOTTOM, 0), 1.3f, h));
        draw();
        if (timer != null) timer.cancel();
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::draw, 600, 600);
        if (lights != null) lights.cancel();
        lights = Bukkit.getScheduler().runTaskTimer(plugin, this::chase, 6, 6);
    }

    /** Small bulbs all round the frame, in order, for the lights to chase round. */
    private void bulbs(LuckyCasinoPlugin plugin, Location at) {
        List<Vector3f> spots = new ArrayList<>();
        float inset = 0.022f, z = 0.075f;
        for (float x = -HALF + 0.1f; x <= HALF - 0.1f + 1e-3f; x += BULB_STEP) spots.add(new Vector3f(x, TOP - inset, z));
        for (float y = TOP - 0.15f; y >= BOTTOM + 0.15f - 1e-3f; y -= BULB_STEP) spots.add(new Vector3f(HALF - inset, y, z));
        for (float x = HALF - 0.1f; x >= -HALF + 0.1f - 1e-3f; x -= BULB_STEP) spots.add(new Vector3f(x, BOTTOM + inset, z));
        for (float y = BOTTOM + 0.15f; y <= TOP - 0.15f + 1e-3f; y += BULB_STEP) spots.add(new Vector3f(-HALF + inset, y, z));
        for (Vector3f s : spots) {
            bulbs.add(block(plugin, at, dim, s, new Vector3f(0.055f)));
            lit.add(false);
        }
    }

    /** Moves the lights on a step, while someone is near enough to see. */
    private void chase() {
        if (!spawned()) {
            if (lights != null) lights.cancel();
            lights = null;
            return;
        }
        Location c = title.getLocation();
        boolean seen = false;
        for (Player p : c.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(c) < 24 * 24) {
                seen = true;
                break;
            }
        }
        if (!seen) return;
        phase++;
        BlockData on = lit_.createBlockData(), off = dim.createBlockData();
        for (int i = 0; i < bulbs.size(); i++) {
            boolean now = Math.floorMod(i - phase, 3) == 0;
            if (now == lit.get(i)) continue;
            lit.set(i, now);
            BlockDisplay b = bulbs.get(i);
            if (b.isValid()) b.setBlock(now ? on : off);
        }
    }

    /** Text on the face of the board, centred on {@code x} with its bottom at {@code y}. */
    private TextDisplay face(LuckyCasinoPlugin plugin, Location at, float x, float y, float scale) {
        TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, t -> {
            prepare(plugin, t);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(true);
            t.setLineWidth(1000);
            t.setTransformation(spot(x, y, scale));
        });
        parts.add(d);
        return d;
    }

    private Transformation spot(float x, float y, float scale) {
        return new Transformation(new Vector3f(x, y, FACE).rotate(turn()), turn(), new Vector3f(scale), new Quaternionf());
    }

    /**
     * Sets rows of text hanging from the top row, by {@code edge}: their left edge there ({@code side} -1), their
     * right edge (1), or centred (0). The client centres a block of text on its spot, so it is moved by half its width.
     */
    private void rows(TextDisplay d, List<String> lines, float edge, int side) {
        if (d == null || !d.isValid()) return;
        int widest = 0;
        for (String l : lines) widest = Math.max(widest, width(MiniText.plain(l)));
        float half = widest * 0.025f * ROW_SCALE / 2;
        d.setTransformation(spot(edge - side * half, ROWS_TOP - lines.size() * ROW, ROW_SCALE));
        d.text(MiniText.of(String.join("\n", lines)));
    }

    /** Width in pixels of text in Minecraft's default font (near enough for names and amounts). */
    static int width(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            w += switch (c) {
                case 'i', '!', '.', ',', ':', ';', '|', '\'' -> 2;
                case 'l', '`' -> 3;
                case 'I', 't', '[', ']', ' ', '"', '(', ')', '*', '{', '}' -> 4;
                case '<', '>', 'f', 'k' -> 5;
                case '@', '~' -> 7;
                case '…' -> 8;
                default -> c >= 0x2E80 ? 9 : 6;
            };
        }
        return w;
    }

    private void draw() {
        if (!spawned()) {
            if (timer != null) timer.cancel();
            timer = null;
            return;
        }
        Stats stats = plugin.stats();
        if (vip) {
            drawVip(stats);
            return;
        }
        column(0, Ranking.top(stats.players(true), Ranking.By.NET, SHOWN), true);
        column(1, Ranking.top(stats.players(false), Ranking.By.BEST, SHOWN), false);
    }

    /** Left, the biggest bettors of all time in their rank's colour; right, the ranks and how many hold each. */
    private void drawVip(Stats stats) {
        Vip v = plugin.vip();
        List<Settings.VipRank> all = plugin.settings().vip().ranks();
        List<Ranking.Entry> players = new ArrayList<>(stats.players(false));
        players.removeIf(e -> e.bet() <= 0);
        players.sort((a, b) -> Long.compare(b.bet(), a.bet()));
        int[] members = new int[all.size()];
        for (Ranking.Entry e : players) {
            int i = v.index(e.bet());
            if (i >= 0) members[i]++;
        }
        List<Ranking.Entry> top = players.subList(0, Math.min(SHOWN, players.size()));
        List<String> ranks = new ArrayList<>(), names = new ArrayList<>(), amounts = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            Ranking.Entry e = top.get(i);
            int r = v.index(e.bet());
            ranks.add((i < 3 ? MEDAL[i] : "<gray>") + (i + 1));
            String name = e.name().length() > 13 ? e.name().substring(0, 12) + "…" : e.name();
            names.add((r < 0 ? "<gray>" : colour(all.get(r).name())) + MiniText.escape(name));
            amounts.add("<white>" + MiniText.escape(money(e.bet())));
        }
        fill(0, ranks, names, amounts, top, x0(0) + 0.42f);
        ranks = new ArrayList<>();
        names = new ArrayList<>();
        amounts = new ArrayList<>();
        // Top rank first, two lines each: the name and its rebate, then where it starts and how many hold it.
        for (int i = all.size() - 1; i >= 0 && names.size() + 2 <= SHOWN; i--) {
            Settings.VipRank r = all.get(i);
            ranks.add(colour(r.name()) + "◆");
            ranks.add(" ");
            names.add("<b>" + r.name());
            names.add(sign(plugin, "board.vip.from", "amount", MiniText.escape(money(r.bet()))));
            amounts.add(sign(plugin, "board.vip.rebate", "rebate", Settings.percent(r.rebate())));
            amounts.add(sign(plugin, "board.vip.members", "count", members[i]));
        }
        fill(1, ranks, names, amounts, List.of(), x0(1) + 0.28f);
    }

    /** The colour tag a rank's name starts with ("<#ffc83a>"), or white. */
    private static String colour(String rankName) {
        var m = java.util.regex.Pattern.compile("^(<[^/][^>]*>)").matcher(rankName);
        return m.find() ? m.group(1) : "<white>";
    }

    private String money(long amount) {
        return plugin.money() == null ? String.format(java.util.Locale.ROOT, "%,d", amount) : plugin.money().format(amount);
    }

    private void column(int c, List<Ranking.Entry> top, boolean net) {
        List<String> ranks = new ArrayList<>(), names = new ArrayList<>(), amounts = new ArrayList<>();
        Money money = plugin.money();
        for (int i = 0; i < top.size(); i++) {
            Ranking.Entry e = top.get(i);
            String colour = i < 3 ? MEDAL[i] : "<gray>";
            ranks.add(colour + (i + 1));
            String name = e.name().length() > 13 ? e.name().substring(0, 12) + "…" : e.name();
            names.add((i < 3 ? colour : "<white>") + MiniText.escape(name));
            long v = net ? e.net() : e.best();
            String amount = money == null ? Long.toString(Math.abs(v)) : money.format(Math.abs(v));
            amounts.add((v >= 0 ? "<green>+" : "<red>-") + MiniText.escape(amount));
        }
        fill(c, ranks, names, amounts, top, x0(c) + 0.42f);
    }

    /** Puts rows in column {@code c}, with heads for the first three of {@code withHeads}. */
    private void fill(int c, List<String> ranks, List<String> names, List<String> amounts, List<Ranking.Entry> withHeads, float nameEdge) {
        if (names.isEmpty()) {
            ranks.add(" ");
            names.add(plugin.lang().raw(Bukkit.getConsoleSender(), "board.empty"));
            amounts.add(" ");
        }
        rows(cols[c][0], ranks, x0(c) + 0.12f, 0);
        rows(cols[c][1], names, nameEdge, -1);
        rows(cols[c][2], amounts, x1(c) - 0.04f, 1);
        for (int i = 0; i < 3; i++) head(c, i, i < withHeads.size() ? withHeads.get(i) : null);
    }

    /** The head of the player in place {@code i} of column {@code c}, between the rank and the name. */
    private void head(int c, int i, Ranking.Entry e) {
        UUID who = e == null ? null : e.id();
        if (heads[c][i] != null && heads[c][i].isValid() && Objects.equals(headOf[c][i], who)) {
            // The skin may have come in since (fetched for another head), or may be worth asking for again.
            if (e != null) skin(heads[c][i], e);
            return;
        }
        if (heads[c][i] != null) {
            heads[c][i].remove();
            parts.remove(heads[c][i]);
            heads[c][i] = null;
        }
        headOf[c][i] = who;
        if (e == null) return;
        float y = ROWS_TOP - (i + 0.5f) * ROW;
        ItemDisplay d = itemDisplay(plugin, base(title.getWorld()), new ItemStack(Material.PLAYER_HEAD),
                item(new Vector3f(x0(c) + 0.3f, y, FACE + 0.035f), 0.16f));
        heads[c][i] = d;
        skin(d, e);
    }

    /** Puts the player's skin on a head: at once if known, else once fetched off the main thread. */
    private void skin(ItemDisplay d, Ranking.Entry e) {
        PlayerProfile known = PROFILES.get(e.id());
        Player online = Bukkit.getPlayer(e.id());
        if (known == null && online != null) {
            known = online.getPlayerProfile();
            PROFILES.put(e.id(), known);
        }
        if (known != null) {
            wear(d, known);
            return;
        }
        // One lookup at a time per player, and not again for half an hour (offline servers behind a proxy may still
        // have skins to fetch, so they are asked too, just rarely).
        long now = System.currentTimeMillis();
        Long asked = ASKED.get(e.id());
        if (asked != null && now - asked < RETRY_MILLIS) return;
        ASKED.put(e.id(), now);
        PlayerProfile profile = Bukkit.createProfile(e.id(), e.name());
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean done;
            try {
                done = profile.complete(true) && profile.hasTextures();
            } catch (RuntimeException ignored) {
                done = false;
            }
            // A lookup that failed (offline servers, Mojang busy) keeps the plain head; it is asked again after the wait.
            if (!done) return;
            PROFILES.put(e.id(), profile);
            // Every head of this player on the board, not just the one that asked.
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> {
                for (int c = 0; c < 2; c++) {
                    for (int i = 0; i < 3; i++) if (heads[c][i] != null && e.id().equals(headOf[c][i])) wear(heads[c][i], profile);
                }
            });
        });
    }

    private static void wear(ItemDisplay d, PlayerProfile profile) {
        if (!d.isValid()) return;
        if (d.getItemStack().getItemMeta() instanceof SkullMeta worn && worn.getPlayerProfile() != null
                && Objects.equals(worn.getPlayerProfile().getId(), profile.getId()) && worn.getPlayerProfile().hasTextures()) return;
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        if (stack.getItemMeta() instanceof SkullMeta meta) {
            meta.setPlayerProfile(profile);
            stack.setItemMeta(meta);
        }
        d.setItemStack(stack);
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        if (timer != null) timer.cancel();
        if (lights != null) lights.cancel();
        timer = null;
        lights = null;
    }

    /** Nothing to bet here: sneaking is just a click. */
    @Override
    void sneak(LuckyCasinoPlugin plugin, Player p, Entity part) {
        use(plugin, p, part);
    }

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (!hits.contains(part)) return;
        if (vip) {
            if (plugin.money() != null) plugin.vip().show(p);
        } else {
            CasinoCommand.top(plugin, p, "week");
        }
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (!hits.contains(part)) return;
        if (vip) CasinoCommand.top(plugin, p, "all");
        else CasinoCommand.top(plugin, p, "best");
    }

    @Override
    protected void cleared() {
        title = null;
        hits.clear();
        bulbs.clear();
        lit.clear();
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < 3; i++) {
                cols[c][i] = null;
                heads[c][i] = null;
                headOf[c][i] = null;
            }
        }
    }
}
