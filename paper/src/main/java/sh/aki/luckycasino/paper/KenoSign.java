package sh.aki.luckycasino.paper;

import java.util.Arrays;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import sh.aki.luckycasino.core.keno.Keno;

/** A keno board standing in the world: the last numbers drawn. Click it to play. */
final class KenoSign extends Table {
    private TextDisplay board;
    private Interaction hit;
    private BukkitTask timer;
    private LuckyCasinoPlugin plugin;
    private int[] drawnShown;

    KenoSign(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "keno";
    }

    @Override
    boolean spawned() {
        return board != null && board.isValid();
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        board = text(plugin, at(w, 0, 1.0f, 0), 0.55f);
        board.setBillboard(Display.Billboard.VERTICAL);
        board.setLineWidth(300);
        hit = clickable(plugin, at(w, 0, 0, 0), 0.8f, 2.4f);
        drawnShown = null;
        draw(true);
        if (timer != null) timer.cancel();
        timer = Bukkit.getScheduler().runTaskTimer(plugin, () -> draw(false), 20, 20);
    }

    private void draw(boolean always) {
        if (!spawned()) {
            if (timer != null) timer.cancel();
            timer = null;
            return;
        }
        int[] last = plugin.keno().lastDraw();
        if (!always && last == drawnShown) return;
        drawnShown = last;
        StringBuilder s = new StringBuilder("<gold><b>KENO</b>\n<gray>Pick 1-10 of " + Keno.NUMBERS + ", " + Keno.DRAWN + " are drawn\n\n");
        if (last == null) {
            s.append("<gray>-");
        } else {
            int[] sorted = last.clone();
            Arrays.sort(sorted);
            for (int i = 0; i < sorted.length; i++) {
                s.append("<white><b>").append(sorted[i]).append("</b>").append(i == 4 ? "\n" : "  ");
            }
            s.append("\n<gray>").append(MiniText.escape(plugin.keno().lastPlayer()));
        }
        s.append("\n\n<yellow>Click to play");
        board.text(MiniText.of(s.toString()));
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        if (timer != null) timer.cancel();
        timer = null;
    }

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (part != hit) return;
        if (!p.hasPermission("luckycasino.play")) plugin.lang().send(p, "no-permission");
        else plugin.openGame(p, "keno");
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        use(plugin, p, part);
    }

    @Override
    protected void cleared() {
        board = null;
        hit = null;
    }
}
