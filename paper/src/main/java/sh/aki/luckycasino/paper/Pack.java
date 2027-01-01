package sh.aki.luckycasino.paper;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * The resource pack: pictures from plugins/LuckyCasino/pack/, plus item definitions written from the
 * settings so each plain item shows its picture when it carries the symbol's custom_model_data.
 */
final class Pack implements Listener {
    static final UUID ID = UUID.nameUUIDFromBytes("luckycasino:pack".getBytes(StandardCharsets.UTF_8));
    static final String PATH = "/luckycasino.zip";

    private final LuckyCasinoPlugin plugin;
    private final File jar;
    private volatile Archive archive;
    private HttpServer server;

    Pack(LuckyCasinoPlugin plugin, File jar) {
        this.plugin = plugin;
        this.jar = jar;
    }

    Path folder() {
        return plugin.getDataFolder().toPath().resolve("pack");
    }

    /**
     * Copies the bundled pictures and models out, so server owners can change them. A file already there is
     * replaced by a newer bundled one only if it is still the one we put there: files the owner changed stay.
     */
    void unpackDefaults() throws IOException {
        Path record = plugin.getDataFolder().toPath().resolve("pack-defaults.properties");
        java.util.Properties shipped = new java.util.Properties();
        if (Files.exists(record)) {
            try (InputStream in = Files.newInputStream(record)) {
                shipped.load(in);
            }
        }
        boolean changed = false;
        try (JarFile j = new JarFile(jar)) {
            Enumeration<JarEntry> entries = j.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                if (e.isDirectory() || !e.getName().startsWith("pack/")) continue;
                Path out = plugin.getDataFolder().toPath().resolve(e.getName()).normalize();
                if (!out.startsWith(folder())) continue;
                byte[] bundled;
                try (InputStream in = j.getInputStream(e)) {
                    bundled = in.readAllBytes();
                }
                String now = hash(bundled);
                if (Files.exists(out)) {
                    String was = shipped.getProperty(e.getName());
                    String there = hash(Files.readAllBytes(out));
                    if (there.equals(now)) {
                        if (!now.equals(was)) {
                            shipped.setProperty(e.getName(), now);
                            changed = true;
                        }
                        continue;
                    }
                    // Changed by the owner (or from before this was recorded): leave it.
                    if (was == null || !was.equals(there)) continue;
                }
                Files.createDirectories(out.getParent());
                Files.write(out, bundled);
                shipped.setProperty(e.getName(), now);
                changed = true;
            }
        }
        if (changed) {
            try (var w = Files.newBufferedWriter(record)) {
                shipped.store(w, "What Lucky Casino last put in pack/: files still matching are updated with the plugin");
            }
        }
    }

    private static String hash(byte[] data) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Builds the zip. Returns true when it changed. */
    boolean build(Settings settings) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        Path root = folder();
        if (Files.isDirectory(root)) {
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                    String name = root.relativize(p).toString().replace(File.separatorChar, '/');
                    if (name.startsWith(".") || name.contains("/.")) continue;
                    files.put(name, Files.readAllBytes(p));
                }
            }
        }
        files.putAll(itemDefinitions(settings, files));

        Archive previous = archive;
        Archive next = prepare(files, previous);
        Path output = plugin.getDataFolder().toPath().resolve("luckycasino.zip");
        // Restore the zip if an administrator deleted or replaced it between reloads.
        if (next != previous || !Files.isRegularFile(output) || Files.size(output) != next.zip.length
                || !java.util.Arrays.equals(Files.readAllBytes(output), next.zip)) {
            Files.write(output, next.zip);
        }
        archive = next;
        return previous == null || !previous.sha1.equals(next.sha1);
    }

    record Archive(Map<String, String> sources, byte[] zip, String sha1) {}

    static Archive prepare(Map<String, byte[]> files, Archive previous) throws IOException {
        // Include the generated item definitions. A settings change can alter them without touching pack/.
        Map<String, String> sources = new TreeMap<>();
        files.forEach((name, data) -> sources.put(name, hash(data)));
        if (previous != null && previous.sources.equals(sources)) return previous;

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                ZipEntry e = new ZipEntry(f.getKey());
                e.setTime(0); // same input, same zip, same hash: players keep their cached copy
                out.putNextEntry(e);
                out.write(f.getValue());
                out.closeEntry();
            }
        }
        byte[] next = bytes.toByteArray();
        String hash;
        try {
            hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(next));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        return new Archive(Map.copyOf(sources), next, hash);
    }

    /**
     * assets/minecraft/items/&lt;item&gt;.json for each plain item used by a symbol: pick the picture by the
     * custom_model_data string, or fall back to the normal look (before 1.21.4: assets/minecraft/models/item/, see
     * {@link Pictures}). Also a model for any picture that has a texture but no model of its own.
     */
    private static Map<String, byte[]> itemDefinitions(Settings settings, Map<String, byte[]> files) {
        Map<Material, List<String>> byItem = settings.models();
        Map<String, byte[]> out = new TreeMap<>();
        for (Map.Entry<Material, List<String>> e : byItem.entrySet()) {
            String item = e.getKey().getKey().getKey();
            StringBuilder cases = new StringBuilder();
            for (String model : e.getValue()) {
                if (!cases.isEmpty()) cases.append(',');
                cases.append("{\"when\":\"").append(model).append("\",\"model\":{\"type\":\"minecraft:model\",\"model\":\"")
                        .append(modelPath(model)).append("\"}}");
                String ns = namespace(model), name = name(model);
                String modelFile = "assets/" + ns + "/models/item/" + name + ".json";
                if (!files.containsKey(modelFile) && files.containsKey("assets/" + ns + "/textures/item/" + name + ".png")) {
                    out.put(modelFile, ("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"" + modelPath(model) + "\"}}")
                            .getBytes(StandardCharsets.UTF_8));
                }
            }
            if (!Pictures.BY_NAME) {
                out.put("assets/minecraft/models/item/" + item + ".json", Pictures.itemModel(e.getKey(), e.getValue()).getBytes(StandardCharsets.UTF_8));
                continue;
            }
            String json = "{\"model\":{\"type\":\"minecraft:select\",\"property\":\"minecraft:custom_model_data\",\"index\":0,"
                    + "\"cases\":[" + cases + "],"
                    + "\"fallback\":{\"type\":\"minecraft:model\",\"model\":\"minecraft:item/" + item + "\"}}}";
            out.put("assets/minecraft/items/" + item + ".json", json.getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static String namespace(String model) {
        int i = model.indexOf(':');
        return i < 0 ? "minecraft" : model.substring(0, i);
    }

    private static String name(String model) {
        int i = model.indexOf(':');
        return i < 0 ? model : model.substring(i + 1);
    }

    static String modelPath(String model) {
        return namespace(model) + ":item/" + name(model);
    }

    void startServer(Settings.PackSettings s) throws IOException {
        stopServer();
        if (!s.enabled() || !s.url().isEmpty()) return;
        server = HttpServer.create(new InetSocketAddress(s.bind(), s.port()), 16);
        server.createContext("/", ex -> {
            try (ex) {
                Archive current = archive;
                byte[] body = current == null ? null : current.zip;
                if (!ex.getRequestURI().getPath().equals(PATH) || body == null) {
                    ex.sendResponseHeaders(404, -1);
                    return;
                }
                ex.getResponseHeaders().set("Content-Type", "application/zip");
                boolean head = ex.getRequestMethod().equalsIgnoreCase("HEAD");
                ex.sendResponseHeaders(200, head ? -1 : body.length);
                if (!head) {
                    try (OutputStream out = ex.getResponseBody()) {
                        out.write(body);
                    }
                }
            }
        });
        server.start();
        plugin.getLogger().info("Handing out the resource pack on port " + s.port());
    }

    void stopServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    private String url(Player p, Settings.PackSettings s) {
        if (!s.url().isEmpty()) return s.url();
        String host = null;
        InetSocketAddress virtual = p.getVirtualHost();
        if (virtual != null) host = virtual.getHostString();
        if (host == null || host.isBlank()) host = Bukkit.getIp();
        if (host == null || host.isBlank()) host = "localhost";
        // Forge-style markers after a NUL, and the trailing dot of a fully qualified name.
        int nul = host.indexOf('\0');
        if (nul >= 0) host = host.substring(0, nul);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]";
        return "http://" + host + ":" + s.port() + PATH;
    }

    void send(Player p) {
        Settings.PackSettings s = plugin.settings().pack();
        Archive current = archive;
        if (!s.enabled() || current == null) return;
        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(ID, URI.create(url(p, s)), current.sha1);
            p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .replace(false)
                    .required(s.required())
                    .prompt(plugin.lang().get(p, "pack.prompt")));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "Bad resource pack address for " + p.getName(), e);
        }
    }

    void sendAll() {
        for (Player p : Bukkit.getOnlinePlayers()) send(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        send(e.getPlayer());
    }
}
