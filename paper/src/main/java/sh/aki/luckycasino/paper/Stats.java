package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

/** Bets and pays so far, per game: the return players actually got. */
final class Stats {
    private final File file;
    private final Logger log;
    private final YamlConfiguration data;
    private boolean dirty;

    Stats(File file, Logger log) {
        this.file = file;
        this.log = log;
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    synchronized void add(String game, long bet, long paid) {
        data.set(game + ".bet", data.getLong(game + ".bet") + bet);
        data.set(game + ".paid", data.getLong(game + ".paid") + paid);
        data.set(game + ".plays", data.getLong(game + ".plays") + 1);
        dirty = true;
    }

    synchronized long bet(String game) {
        return data.getLong(game + ".bet");
    }

    synchronized long paid(String game) {
        return data.getLong(game + ".paid");
    }

    synchronized void save() {
        if (!dirty) return;
        try {
            data.save(file);
            dirty = false;
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not save " + file.getName(), e);
        }
    }
}
