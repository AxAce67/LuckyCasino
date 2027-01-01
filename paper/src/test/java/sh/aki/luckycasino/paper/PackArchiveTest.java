package sh.aki.luckycasino.paper;

import java.io.IOException;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PackArchiveTest {
    @Test
    void reuseRequiresTheSameNamesAndContentsIncludingGeneratedModels() throws IOException {
        var files = new TreeMap<String, byte[]>();
        files.put("picture.png", new byte[]{1, 2});
        var first = Pack.prepare(files, null);
        files.put("picture.png", new byte[]{1, 2});
        assertSame(first, Pack.prepare(files, first));
        files.get("picture.png")[1] = 3;
        var edited = Pack.prepare(files, first);
        assertNotEquals(first.sha1(), edited.sha1());
        files.put("items/model.json", new byte[]{4});
        var added = Pack.prepare(files, edited);
        assertNotEquals(edited.sha1(), added.sha1());
        files.remove("items/model.json");
        assertArrayEquals(edited.zip(), Pack.prepare(files, added).zip());
        files.put("renamed.png", files.remove("picture.png"));
        assertNotEquals(edited.sha1(), Pack.prepare(files, edited).sha1());
    }
}
