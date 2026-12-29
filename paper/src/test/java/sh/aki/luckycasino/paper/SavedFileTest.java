package sh.aki.luckycasino.paper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SavedFileTest {
    @Test
    void unreadableOriginalCannotBeReplacedWhenBackupFails(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("tables.yml");
        Path backup = dir.resolve("tables.yml.broken");
        Files.writeString(backup, "prior");
        Files.writeString(file, "broken: [");
        assertThrows(IllegalStateException.class, () -> SavedFile.read(file.toFile(), Logger.getAnonymousLogger(), backup));
        assertEquals("prior", Files.readString(backup));
        assertEquals("broken: [", Files.readString(file));
    }
}
