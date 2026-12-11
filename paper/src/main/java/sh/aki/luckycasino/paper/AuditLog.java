package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/**
 * Every settled round, rebate and table change, one line each in plugins/LuckyCasino/logs/&lt;date&gt;.csv, for
 * looking into a complaint or a suspected cheat. Written on a thread of its own, so play never waits for the disk.
 */
final class AuditLog {
    static final String HEADER = "time,player,uuid,event,game,bet,paid,net,world,x,y,z";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** One line read back. */
    record Line(String time, String player, String event, String game, long bet, long paid) {}

    private final LuckyCasinoPlugin plugin;
    private final File dir;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LuckyCasino log");
        t.setDaemon(true);
        return t;
    });
    private boolean warned;
    /** The day last written, to prune old files when the date changes on a server that stays up. */
    private LocalDate lastDay;

    AuditLog(LuckyCasinoPlugin plugin, File dir) {
        this.plugin = plugin;
        this.dir = dir;
    }

    private Settings.LogSettings settings() {
        return plugin.settings().log();
    }

    void round(OfflinePlayer p, String game, long bet, long paid) {
        write(p, "round", game, bet, paid);
    }

    /** Anything else worth keeping: a rebate taken, a table placed or removed. */
    void write(OfflinePlayer p, String event, String game, long bet, long paid) {
        if (!settings().enabled()) return;
        LocalDateTime now = LocalDateTime.now();
        // Read where the player stands now, on the main thread.
        Location at = p instanceof Player online ? online.getLocation() : p != null && p.getPlayer() != null ? p.getPlayer().getLocation() : null;
        String line = String.join(",", TIME.format(now), csv(p == null ? "" : p.getName()), p == null ? "" : p.getUniqueId().toString(),
                event, csv(game), Long.toString(bet), Long.toString(paid), Long.toString(paid - bet),
                at == null ? "" : csv(at.getWorld().getName()),
                at == null ? "" : Integer.toString(at.getBlockX()), at == null ? "" : Integer.toString(at.getBlockY()), at == null ? "" : Integer.toString(at.getBlockZ()));
        LocalDate day = now.toLocalDate();
        writer.execute(() -> append(day, line));
    }

    private void append(LocalDate day, String line) {
        if (!day.equals(lastDay)) {
            lastDay = day;
            pruneNow();
        }
        try {
            Files.createDirectories(dir.toPath());
            Path f = dir.toPath().resolve(day + ".csv");
            String text = (Files.exists(f) ? "" : HEADER + "\n") + line + "\n";
            Files.writeString(f, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().log(Level.WARNING, "Could not write the play log in " + dir, e);
            }
        }
    }

    /** Deletes days older than the setting keeps. */
    void prune() {
        int keep = settings().keepDays();
        if (keep <= 0) return;
        writer.execute(this::pruneNow);
    }

    /** On the writer's thread. */
    private void pruneNow() {
        int keep = settings().keepDays();
        if (keep <= 0) return;
        LocalDate oldest = LocalDate.now().minusDays(keep);
        {
            File[] files = dir.listFiles((d, n) -> n.endsWith(".csv"));
            if (files == null) return;
            for (File f : files) {
                try {
                    if (LocalDate.parse(f.getName().substring(0, f.getName().length() - 4)).isBefore(oldest)) Files.deleteIfExists(f.toPath());
                } catch (DateTimeParseException | IOException ignored) {
                    // Not one of ours.
                }
            }
        }
    }

    /** A player's last {@code count} lines over the last {@code days} days, oldest first. Read off the main thread. */
    CompletableFuture<List<Line>> recent(String player, int count, int days) {
        String who = player.toLowerCase(Locale.ROOT);
        return CompletableFuture.supplyAsync(() -> {
            List<Line> out = new ArrayList<>();
            for (int d = 0; d < days && out.size() < count; d++) {
                Path f = dir.toPath().resolve(LocalDate.now().minusDays(d) + ".csv");
                if (!Files.exists(f)) continue;
                List<String> lines;
                try {
                    lines = Files.readAllLines(f, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    continue;
                }
                for (int i = lines.size() - 1; i >= 1 && out.size() < count; i--) {
                    String[] c = lines.get(i).split(",", -1);
                    if (c.length < 8) continue;
                    if (!c[1].toLowerCase(Locale.ROOT).equals(who) && !c[2].equalsIgnoreCase(who)) continue;
                    try {
                        out.add(new Line(c[0], c[1], c[3], c[4], Long.parseLong(c[5]), Long.parseLong(c[6])));
                    } catch (NumberFormatException ignored) {
                        // A line cut short by a crash.
                    }
                }
            }
            return out.reversed();
        }, writer);
    }

    private static String csv(String s) {
        if (s == null) return "";
        return s.replaceAll("[,\"\\r\\n]", "_");
    }

    void close() {
        writer.shutdown();
        try {
            writer.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
