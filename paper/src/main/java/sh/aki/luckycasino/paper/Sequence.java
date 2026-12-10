package sh.aki.luckycasino.paper;

import java.util.ArrayDeque;
import java.util.Deque;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Steps run one after another with pauses between them, for dealing cards one at a time.
 * {@link #flush} runs whatever is left at once, when the game has to end now.
 */
final class Sequence {
    private record Step(int delay, Runnable run) {}

    private final Plugin plugin;
    private final Deque<Step> steps = new ArrayDeque<>();
    private BukkitTask task;
    private int wait;
    private boolean flushing;

    Sequence(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Runs {@code run} {@code delay} ticks after the step before it. */
    Sequence then(int delay, Runnable run) {
        steps.add(new Step(delay, run));
        if (task == null && !flushing) {
            wait = steps.peek().delay;
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        }
        return this;
    }

    boolean busy() {
        return task != null;
    }

    private void tick() {
        if (--wait > 0) return;
        Step s = steps.poll();
        if (s != null) s.run.run();
        Step next = steps.peek();
        if (next == null) {
            stop();
        } else {
            wait = next.delay;
        }
    }

    /** Runs every step left now, including steps they add. */
    void flush() {
        stop();
        flushing = true;
        try {
            Step s;
            while ((s = steps.poll()) != null) s.run.run();
        } finally {
            flushing = false;
        }
    }

    void cancel() {
        stop();
        steps.clear();
    }

    private void stop() {
        if (task != null) task.cancel();
        task = null;
    }
}
