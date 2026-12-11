package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import sh.aki.luckycasino.core.Ranking;

/**
 * A leaderboard standing in the world: this week's biggest winners and the biggest single wins, refreshed every
 * half minute. Right-click it for the full lists in chat.
 */
final class TopBoard extends Table {
    private static final int SHOWN = 5;
    private TextDisplay board;
    private org.bukkit.entity.Interaction hit;
    private BukkitTask timer;
    private LuckyCasinoPlugin plugin;

    TopBoard(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "top";
    }

    @Override
    boolean spawned() {
        return board != null && board.isValid();
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        board = text(plugin, at(w, 0, 1.0f, 0), 0.5f);
        board.setBillboard(Display.Billboard.VERTICAL);
        board.setLineWidth(400);
        hit = clickable(plugin, at(w, 0, 0, 0), 0.8f, 2.6f);
        draw();
        if (timer != null) timer.cancel();
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::draw, 600, 600);
    }

    private void draw() {
        if (!spawned()) {
            if (timer != null) timer.cancel();
            timer = null;
            return;
        }
        Stats stats = plugin.stats();
        StringBuilder s = new StringBuilder("<gold><b>LUCKY CASINO</b>\n<yellow>This week's winners\n");
        list(s, Ranking.top(stats.players(true), Ranking.By.NET, SHOWN), true);
        s.append("\n<yellow>Biggest wins\n");
        list(s, Ranking.top(stats.players(false), Ranking.By.BEST, SHOWN), false);
        board.text(MiniText.of(s.toString().trim()));
    }

    private void list(StringBuilder s, List<Ranking.Entry> top, boolean net) {
        if (top.isEmpty()) {
            s.append("<gray>-\n");
            return;
        }
        int i = 1;
        for (Ranking.Entry e : top) {
            long v = net ? e.net() : e.best();
            s.append("<gray>").append(i++).append(". <white>").append(MiniText.escape(e.name())).append(' ')
                    .append(v >= 0 ? "<green>+" : "<red>-").append(MiniText.escape(plugin.money().format(Math.abs(v)))).append('\n');
        }
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        if (timer != null) timer.cancel();
        timer = null;
    }

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (part == hit) CasinoCommand.top(plugin, p, "week");
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (part == hit) CasinoCommand.top(plugin, p, "best");
    }

    @Override
    protected void cleared() {
        board = null;
        hit = null;
    }
}
