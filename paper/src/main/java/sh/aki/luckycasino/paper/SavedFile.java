package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Reading and writing the plugin's own YAML files without losing what is in them. */
final class SavedFile {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private SavedFile() {}

    /**
     * What the file holds, empty if there is none. One that can't be read is moved aside first
     * ("tables.yml.broken-20260102-030405"): the next save would write over it, and with it all it still holds.
     */
    static YamlConfiguration read(File file, Logger log) {
        return read(file, log, file.toPath().resolveSibling(file.getName() + ".broken-" + LocalDateTime.now().format(STAMP)));
    }

    static YamlConfiguration read(File file, Logger log, Path aside) {
        YamlConfiguration yaml = new YamlConfiguration();
        if (Files.notExists(file.toPath())) return yaml;
        try {
            yaml.load(file);
            return yaml;
        } catch (IOException | InvalidConfigurationException e) {
            try {
                Files.move(file.toPath(), aside);
                log.log(Level.SEVERE, "Could not read " + file.getName() + ": starting without it. The file is kept as "
                        + aside.getFileName() + "; to use it again, mend it and put it back while the server is stopped", e);
            } catch (IOException move) {
                e.addSuppressed(move);
                throw new IllegalStateException("Cannot protect " + file + ". Refusing to overwrite it.", e);
            }
            return new YamlConfiguration();
        }
    }

    /** Writes beside the file first: a crash halfway leaves the old one whole. */
    static void write(File file, String text) throws IOException {
        Path target = file.toPath();
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path next = target.resolveSibling(file.getName() + ".new");
        Files.writeString(next, text);
        Files.move(next, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
