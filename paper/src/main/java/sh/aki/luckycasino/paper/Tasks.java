package sh.aki.luckycasino.paper;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Work for later on the main thread. While the plugin is being switched off nothing can be scheduled any more (the
 * server throws), but games in progress still have to be settled then: what they would do afterwards, all of it
 * for the eye, is left out instead.
 */
final class Tasks {
    private Tasks() {}

    static BukkitTask next(Plugin plugin, Runnable run) {
        return plugin.isEnabled() ? Bukkit.getScheduler().runTask(plugin, run) : new Never(plugin);
    }

    static BukkitTask later(Plugin plugin, Runnable run, long ticks) {
        return plugin.isEnabled() ? Bukkit.getScheduler().runTaskLater(plugin, run, ticks) : new Never(plugin);
    }

    static BukkitTask timer(Plugin plugin, Runnable run, long delay, long period) {
        return plugin.isEnabled() ? Bukkit.getScheduler().runTaskTimer(plugin, run, delay, period) : new Never(plugin);
    }

    /** A task that will not run. */
    private record Never(Plugin plugin) implements BukkitTask {
        @Override
        public int getTaskId() {
            return -1;
        }

        @Override
        public Plugin getOwner() {
            return plugin;
        }

        @Override
        public boolean isSync() {
            return true;
        }

        @Override
        public boolean isCancelled() {
            return true;
        }

        @Override
        public void cancel() {}
    }
}
