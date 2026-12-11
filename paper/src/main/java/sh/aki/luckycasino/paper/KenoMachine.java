package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.keno.Keno;

/**
 * A video keno machine, as in a casino: a cabinet whose screen is the keno board, 80 numbers in eight rows of ten.
 * Click it to play in a menu; while the draw runs the numbers light up on the screen one by one, the player's marks
 * in green and the hits in gold. Idle, it shows the last draw anyone made. Same numbers as tools/draw-tables.py.
 */
final class KenoMachine extends Table {
    /** The screen's middle, in the machine's frame, and the board's cells. */
    private static final float SCREEN_Y = 1.21f, SCREEN_Z = 0.025f, PITCH = 0.062f, CELL_SCALE = 0.2f;
    private static final int COLUMNS = 10, ROWS = Keno.NUMBERS / COLUMNS;
    private static final Color OFF = Color.fromARGB(255, 28, 30, 40), DRAWN = Color.fromARGB(255, 225, 225, 230),
            HIT = Color.fromARGB(255, 245, 190, 40), MARK = Color.fromARGB(255, 30, 90, 45);

    private final TextDisplay[] cells = new TextDisplay[Keno.NUMBERS + 1];
    private TextDisplay caption;
    private Interaction low, top;
    private LuckyCasinoPlugin plugin;
    private BukkitTask timer, idle;
    /** What the screen shows: the marks of the game playing (empty when idle) and how much of the draw is out. */
    private Set<Integer> marks = Set.of();
    private int[] drawn;
    private int out;
    private String who;

    KenoMachine(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "keno";
    }

    @Override
    boolean spawned() {
        return caption != null && caption.isValid();
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        model(plugin, at, Settings.KENO_MACHINE, new Vector3f(), 2f, 0);
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.43f, 0), new Vector3f(0.72f, 0.86f, 0.6f));
        plainBlock(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(0, 1.205f, -0.15f), new Vector3f(0.76f, 0.69f, 0.3f));
        plainBlock(plugin, at, Material.RED_CONCRETE, new Vector3f(0, 1.665f, -0.14f), new Vector3f(0.76f, 0.23f, 0.32f));
        TextDisplay sign = text(plugin, at, 1f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.text(MiniText.of("<gold><b>KENO"));
        sign.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        sign.setTransformation(face(new Vector3f(0, 1.6f, 0.025f), 0.55f));
        for (int n = 1; n <= Keno.NUMBERS; n++) {
            TextDisplay t = text(plugin, at, 1f);
            t.setBillboard(Display.Billboard.FIXED);
            int row = (n - 1) / COLUMNS, col = (n - 1) % COLUMNS;
            float x = (col - (COLUMNS - 1) / 2f) * PITCH, y = SCREEN_Y + ((ROWS - 1) / 2f - row) * PITCH - 0.03f * CELL_SCALE;
            t.setTransformation(face(new Vector3f(x, y, SCREEN_Z), CELL_SCALE));
            cells[n] = t;
        }
        caption = text(plugin, at, 1f);
        caption.setBillboard(Display.Billboard.FIXED);
        caption.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        caption.setTransformation(face(new Vector3f(0, 0.9f, 0.31f), 0.22f));
        low = clickable(plugin, at(w, 0, 0, 0), 0.84f, 0.98f);
        top = clickable(plugin, at(w, 0, 1.0f, 0), 1.04f, 0.82f);
        int[] last = plugin.keno().lastDraw();
        showIdle(last);
        if (idle != null) idle.cancel();
        idle = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!spawned()) {
                idle.cancel();
                return;
            }
            if (timer == null && plugin.keno().lastDraw() != drawn) showIdle(plugin.keno().lastDraw());
        }, 40, 40);
    }

    /** Text standing on the machine's front, facing the player. */
    private Transformation face(Vector3f c, float scale) {
        return new Transformation(new Vector3f(c).rotate(turn()), new Quaternionf(turn()), new Vector3f(scale), new Quaternionf());
    }

    private void showIdle(int[] last) {
        marks = Set.of();
        drawn = last;
        out = last == null ? 0 : last.length;
        who = plugin.keno().lastPlayer();
        render();
    }

    /** Plays a draw on the screen: one number every {@code step} ticks, as the menu does. */
    void show(KenoGame.Play play, int step) {
        if (!spawned()) return;
        if (timer != null) timer.cancel();
        marks = new TreeSet<>(play.marks);
        drawn = play.drawn;
        out = 0;
        who = play.player.getName();
        render();
        World w = caption.getWorld();
        timer = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!spawned()) {
                stop();
                return;
            }
            out++;
            boolean hit = marks.contains(drawn[out - 1]);
            w.playSound(at(w, 0, SCREEN_Y, 0.3f), hit ? Sound.BLOCK_NOTE_BLOCK_BELL : Sound.BLOCK_NOTE_BLOCK_HAT, hit ? 0.7f : 0.3f, hit ? 1.6f : 1.3f);
            render();
            if (out >= drawn.length) {
                stop();
                // Keep this player's card up a while before going back to idle.
                idleAfter(200);
            }
        }, step, step);
    }

    private void idleAfter(long ticks) {
        int[] mine = drawn;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (spawned() && timer == null && drawn == mine) {
                marks = Set.of();
                render();
            }
        }, ticks);
    }

    private void stop() {
        if (timer != null) timer.cancel();
        timer = null;
    }

    private void render() {
        if (!spawned()) return;
        Set<Integer> lit = new java.util.HashSet<>();
        for (int i = 0; i < out && drawn != null; i++) lit.add(drawn[i]);
        int hits = 0;
        for (int n = 1; n <= Keno.NUMBERS; n++) {
            TextDisplay t = cells[n];
            if (t == null || !t.isValid()) continue;
            boolean on = lit.contains(n), mark = marks.contains(n);
            if (on && mark) hits++;
            t.setBackgroundColor(on && mark ? HIT : on ? DRAWN : mark ? MARK : OFF);
            String colour = on ? "<black>" : mark ? "<white>" : "<gray>";
            t.text(MiniText.of(colour + "<b>" + (n < 10 ? " " + n + " " : Integer.toString(n))));
        }
        String line;
        if (drawn == null) line = "<gray>Click to play";
        else if (marks.isEmpty()) line = "<gray>Last draw" + (who == null ? "" : ": <white>" + MiniText.escape(who)) + "  <yellow>Click to play";
        else line = "<white>" + MiniText.escape(who) + "  <gold>" + hits + " / " + marks.size() + " hit  <gray>" + out + " / " + Keno.DRAWN;
        caption.text(MiniText.of(line));
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        stop();
        if (idle != null) idle.cancel();
        idle = null;
    }

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (part != low && part != top) return;
        if (!p.hasPermission("luckycasino.play")) {
            plugin.lang().send(p, "no-permission");
            return;
        }
        if (plugin.money() == null) {
            plugin.lang().send(p, "no-economy");
            return;
        }
        new KenoMenu(plugin, p, this).open();
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        use(plugin, p, part);
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-0.45f, -0.35f, 0.45f, 0.35f, 1, 2));
    }

    @Override
    protected void cleared() {
        java.util.Arrays.fill(cells, null);
        caption = null;
        low = top = null;
    }
}
