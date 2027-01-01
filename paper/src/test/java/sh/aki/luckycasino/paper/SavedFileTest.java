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

    @Test
    void interruptedRebateStaysPendingAcrossRestart(@TempDir Path dir) {
        var id = java.util.UUID.randomUUID();
        var f = dir.resolve("stats.yml").toFile();
        var s = new Stats(f, Logger.getAnonymousLogger());
        String week = "2026-W53";
        assertEquals(Rebate.Result.DECLINED, Rebate.pay(s, id, week, 90, () -> Rebate.Result.DECLINED));
        assertThrows(IllegalStateException.class, () -> Rebate.pay(s, id, week, 90, () -> {
            throw new IllegalStateException("lost reply");
        }));
        var restart = new Stats(f, Logger.getAnonymousLogger());
        assertEquals(90, restart.playerValue(id, "vip-pending." + week, 0));
        assertEquals(Rebate.Result.PENDING, Rebate.pay(restart, id, week, 90, () -> fail("replayed")));
        assertEquals(Rebate.Result.SUCCESS, Rebate.pay(restart, id, "2027-W01", 50, () -> Rebate.Result.SUCCESS));
        assertEquals(Rebate.Result.ALREADY, Rebate.pay(new Stats(f, Logger.getAnonymousLogger()), id,
                "2027-W01", 50, () -> fail("replayed")));
    }
}
