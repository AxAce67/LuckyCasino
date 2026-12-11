package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;

/**
 * The design of the casino hall: which block goes where, which tables stand where, and the signs. It knows nothing
 * of a world, so it can be drawn and looked at without a server ({@code tools/render-hall.py}).
 *
 * <p>Coordinates are the hall's own: x to the right of the entrance, z into the hall, y up from the floor (the
 * ground is y -1). Block states that point somewhere use {@code {+x} {-x} {+z} {-z}} for a direction and
 * {@code {ax} {az}} for an axis along x or z; the builder turns them to the world.
 *
 * <p>The building: a hall with two table-game pits either side of a vaulted promenade, slot banks, keno and the
 * race book at the back, a glass high-limit room; in front a lobby under a stepped tower, the cashier's cage and a
 * bar; outside a canopy over the red carpet, a plaza with two fountains. Quartz walls with pilasters, tall
 * windows, gold, and lights in the pilasters and the tower fins for the night.
 */
public final class HallPlan {
    public static final int MIN_X = -44, MAX_X = 44, MIN_Z = -17, MAX_Z = 66, MIN_Y = -1, MAX_Y = 40;
    private static final int W = MAX_X - MIN_X + 1, D = MAX_Z - MIN_Z + 1, H = MAX_Y - MIN_Y + 1;

    /** Outer walls, the roof, and the inside. */
    private static final int WALL_X = 40, FRONT_Z = 0, BACK_Z = 63, ROOF = 13, CEIL = 8;
    /** The tower over the entrance. */
    private static final int TOWER_X = 10, TOWER_Z = -3, TOWER_TOP = 27;

    public record Spot(String game, int x, int z, int dx, int dz) {}

    public record Sign(float x, float y, float z, int dx, int dz, float scale, String text, int argb) {}

    private final String[] cells = new String[W * D * H];
    public final List<Spot> spots = new ArrayList<>();
    public final List<Sign> signs = new ArrayList<>();

    public static HallPlan make() {
        HallPlan p = new HallPlan();
        p.draw();
        return p;
    }

    public String get(int x, int y, int z) {
        int i = index(x, y, z);
        return i < 0 ? null : cells[i];
    }

    private static int index(int x, int y, int z) {
        if (x < MIN_X || x > MAX_X || y < MIN_Y || y > MAX_Y || z < MIN_Z || z > MAX_Z) return -1;
        return ((y - MIN_Y) * D + (z - MIN_Z)) * W + (x - MIN_X);
    }

    private void set(int x, int y, int z, String b) {
        int i = index(x, y, z);
        if (i >= 0) cells[i] = b;
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, String b) {
        for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, z, b);
            }
        }
    }

    private boolean air(int x, int y, int z) {
        String b = get(x, y, z);
        return b != null && b.equals("air");
    }

    private void draw() {
        ground();
        walls();
        pavilions();
        clerestory();
        tower();
        floors();
        ceilings();
        columns();
        lobby();
        vip();
        slotBanks();
        raceBook();
        plaza();
        lights();
        tables();
        signs();
    }

    // --- Ground and plaza ---

    private void ground() {
        fill(MIN_X, 0, MIN_Z, MAX_X, MAX_Y, MAX_Z, "air");
        for (int z = MIN_Z; z <= MAX_Z; z++) {
            for (int x = MIN_X; x <= MAX_X; x++) {
                int mx = Math.floorMod(x, 4), mz = Math.floorMod(z, 4);
                set(x, -1, z, mx == 0 && mz == 0 ? "polished_blackstone" : mx == 0 || mz == 0 ? "polished_andesite" : "smooth_stone");
            }
        }
    }

    private void plaza() {
        // The red carpet from the edge of the plaza to the door, edged in gold.
        for (int z = MIN_Z; z <= TOWER_Z - 1; z++) {
            for (int x = -3; x <= 3; x++) set(x, -1, z, Math.abs(x) == 3 ? "gold_block" : "red_wool");
        }
        // The canopy: a flat roof on four columns, its edge lit like a marquee.
        int cz0 = -13, cz1 = TOWER_Z - 1, cx = 9;
        fill(-cx, 6, cz0, cx, 6, cz1, "smooth_quartz_slab[type=top]");
        for (int x = -cx; x <= cx; x++) {
            set(x, 6, cz0, Math.abs(x) >= cx - 1 ? "gold_block" : "black_concrete");
            set(x, 7, cz0, Math.floorMod(x, 2) == 0 ? "ochre_froglight" : "gold_block");
        }
        for (int z = cz0; z <= cz1; z++) {
            for (int s : new int[] {-cx, cx}) {
                set(s, 6, z, "gold_block");
                set(s, 7, z, Math.floorMod(z, 2) == 0 ? "ochre_froglight" : "gold_block");
            }
        }
        for (int s : new int[] {-cx, cx}) {
            for (int z : new int[] {cz0, -8}) {
                set(s, 0, z, "gold_block");
                for (int y = 1; y <= 4; y++) set(s, y, z, "quartz_pillar");
                set(s, 5, z, "chiseled_quartz_block");
            }
        }
        for (int x = -6; x <= 6; x += 4) for (int z = cz0 + 2; z <= cz1; z += 4) set(x, 5, z, "light[level=15]");
        // Fountains either side, lit from below.
        for (int s : new int[] {-1, 1}) fountain(s * 24, -9);
        // Lamp posts along the carpet and the front, hedges.
        for (int x : new int[] {-13, 13, -30, 30}) post(x, -15);
        for (int x : new int[] {-16, 16, -32, 32}) post(x, -3);
        for (int x = 5; x <= 16; x++) {
            for (int s : new int[] {-1, 1}) {
                if (s * x >= -cx - 1 && s * x <= cx + 1) continue;
                set(s * x, 0, -16, "azalea_leaves[persistent=true]");
            }
        }
        for (int x = 10; x <= 18; x++) {
            set(x, 0, -16, "azalea_leaves[persistent=true]");
            set(-x, 0, -16, "azalea_leaves[persistent=true]");
        }
    }

    private void fountain(int cx, int cz) {
        for (int dz = -4; dz <= 4; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                int r = dx * dx + dz * dz;
                if (r > 20) continue;
                if (r > 10) {
                    set(cx + dx, -1, cz + dz, "smooth_quartz");
                    set(cx + dx, 0, cz + dz, "quartz_bricks");
                } else {
                    set(cx + dx, -1, cz + dz, "sea_lantern");
                    set(cx + dx, 0, cz + dz, "water");
                }
            }
        }
        set(cx, 0, cz, "quartz_pillar");
        set(cx, 1, cz, "quartz_pillar");
        set(cx, 2, cz, "chiseled_quartz_block");
        set(cx, 3, cz, "gold_block");
        set(cx, 4, cz, "water");
    }

    private void post(int x, int z) {
        set(x, 0, z, "polished_blackstone_bricks");
        set(x, 1, z, "polished_blackstone_wall");
        set(x, 2, z, "polished_blackstone_wall");
        set(x, 3, z, "lantern");
    }

    // --- Walls ---

    private void walls() {
        // Front wings either side of the tower, the sides, the back.
        face(-WALL_X, FRONT_Z, -TOWER_X - 1, FRONT_Z, 0, -1, ROOF, 2);
        face(TOWER_X + 1, FRONT_Z, WALL_X, FRONT_Z, 0, -1, ROOF, 2);
        face(-WALL_X, FRONT_Z, -WALL_X, BACK_Z, -1, 0, ROOF, 0);
        face(WALL_X, FRONT_Z, WALL_X, BACK_Z, 1, 0, ROOF, 0);
        face(-WALL_X, BACK_Z, WALL_X, BACK_Z, 0, 1, ROOF, 2);
        // The roof.
        fill(-WALL_X, ROOF, FRONT_Z, WALL_X, ROOF, BACK_Z, "smooth_quartz");
    }

    /**
     * A straight outside wall two blocks thick, from (x0, z0) to (x1, z1), its outside towards (ox, oz): a dark
     * plinth, quartz with tall windows between pilasters (lit under their gold capitals), a cornice and parapet;
     * inside, dark wood below a red wall with lit quartz pilasters.
     */
    private void face(int x0, int z0, int x1, int z1, int ox, int oz, int top, int phase) {
        boolean alongX = z0 == z1;
        int from = alongX ? Math.min(x0, x1) : Math.min(z0, z1), to = alongX ? Math.max(x0, x1) : Math.max(z0, z1);
        for (int a = from; a <= to; a++) {
            int x = alongX ? a : x0, z = alongX ? z0 : a;
            int m = Math.floorMod(a - phase, 6);
            boolean pilaster = m == 0, window = m >= 2 && m <= 4;
            boolean end = a == from || a == to;
            for (int y = 0; y <= top; y++) {
                String out;
                if (y <= 1) out = "polished_blackstone_bricks";
                else if (y == top - 1) out = "gold_block";
                else if (y == top) out = "smooth_quartz";
                else if (window && !end && y >= 3 && y <= 9) out = "black_stained_glass";
                else if (window && !end && y == 2) out = "gold_block";
                else if (window && !end && y == 10) out = "chiseled_quartz_block";
                else out = "smooth_quartz";
                set(x, y, z, out);
                String in;
                if (y == 0) in = "stripped_dark_oak_wood";
                else if (y == 1) in = "dark_oak_planks";
                else if (y == 2) in = "chiseled_quartz_block";
                else if (y >= CEIL) in = "dark_oak_planks";
                else if (window && !end && y >= 3 && y <= 7) in = "black_stained_glass";
                else if (pilaster) in = y == 5 ? "ochre_froglight" : "quartz_pillar";
                else in = "red_terracotta";
                set(x - ox, y, z - oz, in);
            }
            // Outside: plinth, pilasters, cornice, parapet.
            int px = x + ox, pz = z + oz;
            set(px, 0, pz, "polished_blackstone_bricks");
            if (pilaster || end) {
                set(px, 1, pz, "polished_blackstone_bricks");
                for (int y = 2; y <= top - 3; y++) set(px, y, pz, "quartz_pillar");
                set(px, top - 2, pz, "ochre_froglight");
                set(px, top - 1, pz, "gold_block");
            } else {
                set(px, 1, pz, "polished_blackstone_brick_slab[type=bottom]");
            }
            set(px, top, pz, "smooth_quartz_stairs[facing=" + dir(-ox, -oz) + ",half=top]");
            set(x, top + 1, z, pilaster || end ? "gold_block" : "quartz_bricks");
            if (pilaster || end) set(x, top + 2, z, "smooth_quartz_slab[type=bottom]");
        }
    }

    /** Projecting corner pavilions, taller, with stepped caps. */
    private void pavilions() {
        for (int sx : new int[] {-1, 1}) {
            for (boolean back : new boolean[] {false, true}) {
                int xo = sx * (WALL_X + 1), xi = sx * (WALL_X - 7);
                int zo = back ? BACK_Z + 1 : FRONT_Z - 1, zi = back ? BACK_Z - 7 : FRONT_Z + 7;
                int top = ROOF + 4;
                int oz = back ? 1 : -1;
                face(Math.min(xo, xi), zo, Math.max(xo, xi), zo, 0, oz, top, Math.floorMod(xo, 6) + 1);
                face(xo, Math.min(zo, zi), xo, Math.max(zo, zi), sx, 0, top, Math.floorMod(zo, 6) + 1);
                // The faces towards the roof, above it.
                for (int y = ROOF + 1; y <= top; y++) {
                    for (int z = Math.min(zo, zi); z <= Math.max(zo, zi); z++) set(xi, y, z, y == top - 1 ? "gold_block" : "smooth_quartz");
                    for (int x = Math.min(xo, xi); x <= Math.max(xo, xi); x++) set(x, y, zi, y == top - 1 ? "gold_block" : "smooth_quartz");
                }
                // Stepped cap with a gold crown and a light.
                int x0 = Math.min(xo, xi), x1 = Math.max(xo, xi), z0 = Math.min(zo, zi), z1 = Math.max(zo, zi);
                fill(x0, top, z0, x1, top, z1, "smooth_quartz");
                int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
                for (int k = 1; k <= 3; k++) {
                    String b = k == 3 ? "gold_block" : "quartz_bricks";
                    fill(cx - 4 + k, top + k, cz - 4 + k, cx + 4 - k, top + k, cz + 4 - k, b);
                }
                set(cx, top + 4, cz, "gold_block");
                set(cx, top + 5, cz, "end_rod[facing=up]");
                for (int[] c : new int[][] {{x0, z0}, {x0, z1}, {x1, z0}, {x1, z1}}) set(c[0], top + 1, c[1], "ochre_froglight");
            }
        }
    }

    /** A raised roof over the middle of the hall: windowed walls, a gold cornice, a glass ridge. */
    private void clerestory() {
        int hx = 13, z0 = 14, z1 = 46, top = ROOF + 6;
        for (int y = ROOF + 1; y <= top; y++) {
            for (int z = z0; z <= z1; z++) {
                for (int s : new int[] {-hx, hx}) set(s, y, z, clerestoryWall(z - z0, y, top));
            }
            for (int x = -hx; x <= hx; x++) {
                set(x, y, z0, clerestoryWall(x + hx, y, top));
                set(x, y, z1, clerestoryWall(x + hx, y, top));
            }
        }
        fill(-hx, top, z0, hx, top, z1, "smooth_quartz");
        for (int k = 1; k <= 4; k++) {
            int ix = hx - 3 * k;
            String b = k == 4 ? "gold_block" : "light_blue_stained_glass";
            fill(-ix, top + k, z0 + k, ix, top + k, z1 - k, b);
        }
        for (int z = z0; z <= z1; z++) {
            for (int s : new int[] {-hx - 1, hx + 1}) set(s, top, z, "smooth_quartz_stairs[facing=" + (s < 0 ? "{+x}" : "{-x}") + ",half=top]");
        }
        for (int x = -hx - 1; x <= hx + 1; x++) {
            set(x, top, z0 - 1, "smooth_quartz_stairs[facing={+z},half=top]");
            set(x, top, z1 + 1, "smooth_quartz_stairs[facing={-z},half=top]");
        }
    }

    private static String clerestoryWall(int a, int y, int top) {
        if (y == top - 1) return "gold_block";
        if (y == top) return "smooth_quartz";
        if (Math.floorMod(a, 4) == 0) return y == top - 2 ? "ochre_froglight" : "quartz_pillar";
        return y >= ROOF + 2 && y <= top - 3 ? "black_stained_glass" : "smooth_quartz";
    }

    private void tower() {
        int tx = TOWER_X, fz = TOWER_Z;
        // Sides below the roof (where the tower stands out from the wings) and all round above it.
        for (int y = 0; y <= TOWER_TOP; y++) {
            for (int s : new int[] {-1, 1}) {
                int zTo = y <= ROOF ? FRONT_Z : 10;
                for (int z = fz; z <= zTo; z++) set(s * tx, y, z, y <= 1 ? "polished_blackstone_bricks" : y == TOWER_TOP - 1 ? "gold_block" : "smooth_quartz");
            }
            if (y > ROOF) for (int x = -tx; x <= tx; x++) set(x, y, 10, y == TOWER_TOP - 1 ? "gold_block" : "smooth_quartz");
        }
        // The front: plinth, the doorway under a lit marquee, a tall amber window with gold mullions, the name.
        for (int x = -tx; x <= tx; x++) {
            for (int y = 0; y <= TOWER_TOP; y++) {
                String b;
                int ax = Math.abs(x);
                if (y <= 1) b = "polished_blackstone_bricks";
                else if (y == TOWER_TOP - 1) b = "gold_block";
                else if (ax <= 5 && y >= 9 && y <= 20) b = (ax % 2 == 0 && ax != 0) || y == 14 ? "gold_block" : "orange_stained_glass";
                else if (ax == 6 && y >= 8 && y <= 21 || ax <= 6 && (y == 8 || y == 21)) b = "chiseled_quartz_block";
                else if (ax <= 6 && (y == 22 || y == 23)) b = "black_concrete";
                else b = "smooth_quartz";
                set(x, y, fz, b);
            }
        }
        fill(-3, 0, fz, 3, 6, fz, "air");
        for (int x = -4; x <= 4; x++) set(x, 7, fz, Math.floorMod(x, 2) == 0 ? "ochre_froglight" : "gold_block");
        for (int y = 0; y <= 7; y++) {
            set(-4, y, fz, "gold_block");
            set(4, y, fz, "gold_block");
        }
        // Art deco fins standing out of the front, lit up their faces.
        for (int x : new int[] {-tx, -8, 8, tx}) {
            for (int y = 0; y <= TOWER_TOP + 2; y++) {
                String b = y <= 1 ? "polished_blackstone_bricks" : y % 3 == 0 && y > 2 ? "ochre_froglight" : "quartz_pillar";
                set(x, y, fz - 1, b);
            }
            set(x, TOWER_TOP + 3, fz - 1, "gold_block");
        }
        // Tiers stepping up to a spire.
        fill(-tx, TOWER_TOP, fz, tx, TOWER_TOP, 10, "smooth_quartz");
        int[][] tiers = {{8, fz + 1, 9, 3}, {6, fz + 3, 7, 3}, {3, fz + 5, 5, 3}};
        int base = TOWER_TOP;
        for (int[] t : tiers) {
            int hx = t[0], z0 = t[1], z1 = t[2], h = t[3];
            for (int y = base + 1; y <= base + h; y++) {
                for (int x = -hx; x <= hx; x++) {
                    for (int z = z0; z <= z1; z++) {
                        boolean edge = Math.abs(x) == hx || z == z0 || z == z1;
                        if (!edge) continue;
                        boolean corner = Math.abs(x) == hx && (z == z0 || z == z1);
                        set(x, y, z, y == base + h ? "gold_block" : corner ? "quartz_pillar" : (x % 2 == 0 && z == z0 ? "ochre_froglight" : "smooth_quartz"));
                    }
                }
            }
            fill(-hx, base + h, z0, hx, base + h, z1, "smooth_quartz");
            for (int x = -hx; x <= hx; x++) set(x, base + h, z0, "gold_block");
            base += h;
        }
        int sz = (fz + 5 + 5) / 2;
        for (int y = base + 1; y <= base + 3; y++) set(0, y, sz, "gold_block");
        set(0, base + 4, sz, "end_rod[facing=up]");
        set(0, base + 5, sz, "lightning_rod");
        // Inside: an atrium up to the tower roof.
        fill(-tx + 1, 0, fz + 1, tx - 1, TOWER_TOP - 3, 9, "air");
        for (int y = CEIL; y <= TOWER_TOP - 2; y++) {
            for (int z = fz + 1; z <= 9; z++) {
                set(-tx + 1, y, z, y % 4 == 0 ? "gold_block" : "quartz_bricks");
                set(tx - 1, y, z, y % 4 == 0 ? "gold_block" : "quartz_bricks");
            }
            for (int x = -tx + 1; x <= tx - 1; x++) set(x, y, 10, y % 4 == 0 ? "gold_block" : "quartz_bricks");
        }
        for (int x = -tx + 1; x <= tx - 1; x++) {
            for (int z = fz + 1; z <= 9; z++) set(x, TOWER_TOP - 2, z, (x % 3 == 0 && z % 3 == 0) ? "sea_lantern" : "smooth_quartz");
        }
        // The inside of the front, around the window.
        for (int x = -tx + 1; x <= tx - 1; x++) {
            for (int y = 0; y <= TOWER_TOP - 3; y++) {
                String outside = get(x, y, fz);
                if (outside != null && (outside.contains("glass") || outside.equals("air"))) continue;
                set(x, y, fz + 1, "air");
            }
        }
        chandelier(0, 3, TOWER_TOP - 3, 13, 3);
        chandelier(0, 3, 13, 11, 2);
    }

    // --- Inside ---

    private static boolean inPit(int x, int z) {
        int ax = Math.abs(x);
        return ax >= 5 && ax <= 33 && (z >= 17 && z <= 20 || z >= 32 && z <= 35);
    }

    private void floors() {
        for (int z = FRONT_Z + 1; z < BACK_Z; z++) {
            for (int x = -WALL_X + 1; x < WALL_X; x++) set(x, -1, z, floorAt(x, z));
        }
        for (int z = TOWER_Z + 1; z <= FRONT_Z; z++) {
            for (int x = -TOWER_X + 1; x < TOWER_X; x++) set(x, -1, z, floorAt(x, z));
        }
    }

    private String floorAt(int x, int z) {
        int ax = Math.abs(x);
        if (z <= 9) {
            // Marble: big tiles with dark joints, gold where they cross.
            int mx = Math.floorMod(x, 4), mz = Math.floorMod(z, 4);
            if (mx == 0 && mz == 0) return "gold_block";
            if (mx == 0 || mz == 0) return "polished_blackstone";
            return "smooth_quartz";
        }
        if (z == 10) return "gold_block";
        if (ax <= 3 && z <= 49) {
            // The promenade: a dark runner between quartz and gold.
            if (ax == 3) return "gold_block";
            if (ax == 2) return "smooth_quartz";
            return ax == 0 && Math.floorMod(z, 6) == 0 ? "gold_block" : "polished_blackstone";
        }
        if (ax <= 8 && z >= 50) {
            return Math.floorMod(x, 4) == 2 && Math.floorMod(z, 4) == 2 ? "yellow_wool" : "black_wool";
        }
        if (inPit(x, z)) return "dark_oak_planks";
        // Casino carpet: small black diamonds round gold, on red.
        int dx = Math.floorMod(x, 6) - 3, dz = Math.floorMod(z, 6) - 3;
        int d = Math.abs(dx) + Math.abs(dz);
        if (d == 0) return "yellow_wool";
        if (d == 2) return "black_wool";
        if (Math.abs(dx) == 3 && Math.abs(dz) == 3) return "orange_wool";
        return "red_wool";
    }

    private void ceilings() {
        for (int z = FRONT_Z + 1; z < BACK_Z; z++) {
            for (int x = -WALL_X + 1; x < WALL_X; x++) {
                if (Math.abs(x) < TOWER_X && z <= 9) continue;
                set(x, CEIL, z, Math.floorMod(x, 5) == 0 && Math.floorMod(z, 5) == 0 ? "sea_lantern" : "dark_oak_planks");
            }
        }
        // Raised trays over the pits: gold rims, quartz, many lights.
        for (int s : new int[] {-1, 1}) tray(s < 0 ? -33 : 5, s < 0 ? -5 : 33, 13, 39, "smooth_quartz");
        tray(-7, 7, 51, 60, "black_concrete");
        // The promenade under a stepped vault with gold ribs.
        for (int z = 10; z <= 49; z++) {
            boolean rib = Math.floorMod(z, 6) == 4;
            for (int x = -3; x <= 3; x++) {
                int ax = Math.abs(x);
                int top = ax == 3 ? CEIL + 1 : ax == 2 ? CEIL + 2 : CEIL + 3;
                for (int y = CEIL; y < top; y++) set(x, y, z, "air");
                set(x, top, z, rib ? "gold_block" : ax <= 1 && Math.floorMod(z, 3) == 1 ? "sea_lantern" : "quartz_bricks");
                if (ax >= 2) set(x + (x > 0 ? 1 : -1), top, z, rib ? "gold_block" : "quartz_bricks");
            }
            if (Math.floorMod(z, 12) == 7) chandelier(0, z, CEIL + 3, CEIL - 1, 1);
        }
    }

    private void tray(int x0, int x1, int z0, int z1, String top) {
        for (int z = z0 - 1; z <= z1 + 1; z++) {
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                boolean rim = x == x0 - 1 || x == x1 + 1 || z == z0 - 1 || z == z1 + 1;
                if (rim) {
                    set(x, CEIL + 1, z, "gold_block");
                    set(x, CEIL + 2, z, "gold_block");
                } else {
                    set(x, CEIL, z, "air");
                    set(x, CEIL + 1, z, "air");
                    boolean lamp = Math.floorMod(x, 4) == 1 && Math.floorMod(z, 4) == 1;
                    set(x, CEIL + 2, z, lamp ? "sea_lantern" : top);
                }
            }
        }
        // Chandeliers over the middle of each pit.
        for (int z : new int[] {18, 33}) {
            if (z < z0 || z > z1) continue;
            for (int x = x0 + 5; x <= x1 - 4; x += 9) chandelier(x, z, CEIL + 2, CEIL - 1, 2);
        }
        if (z0 > 40) chandelier((x0 + x1) / 2, (z0 + z1) / 2, CEIL + 2, CEIL - 1, 2);
    }

    /** A chandelier hanging from {@code from} to a gold hub at {@code hub}: chain arms with lanterns, candles on top. */
    private void chandelier(int x, int z, int from, int hub, int size) {
        for (int y = from - 1; y > hub; y--) set(x, y, z, "chain");
        set(x, hub, z, "gold_block");
        set(x, hub - 1, z, "lantern[hanging=true]");
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            for (int k = 1; k <= size; k++) set(x + d[0] * k, hub, z + d[1] * k, "chain[axis=" + (d[0] != 0 ? "{ax}" : "{az}") + "]");
            int ex = x + d[0] * (size + 1), ez = z + d[1] * (size + 1);
            set(ex, hub, ez, "gold_block");
            set(ex, hub + 1, ez, "end_rod[facing=up]");
            set(ex, hub - 1, ez, "lantern[hanging=true]");
        }
        if (size >= 2) {
            for (int[] d : new int[][] {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
                set(x + d[0] * size, hub - 1, z + d[1] * size, "chain");
                set(x + d[0] * size, hub - 2, z + d[1] * size, "lantern[hanging=true]");
            }
        }
    }

    private void columns() {
        for (int x : new int[] {-5, -4, 4, 5}) {
            for (int z : new int[] {11, 12, 25, 26, 40, 41}) {
                set(x, 0, z, "gold_block");
                for (int y = 1; y < CEIL; y++) set(x, y, z, y == 4 ? "ochre_froglight" : y == CEIL - 1 ? "gold_block" : "quartz_pillar");
            }
        }
    }

    private void lobby() {
        // The cashier's cage on the left: a counter with bars and a lit header.
        for (int x = -38; x <= -25; x++) {
            set(x, 0, 7, "polished_blackstone_bricks");
            set(x, 1, 7, "smooth_quartz_slab[type=bottom]");
            for (int y = 2; y <= 3; y++) set(x, y, 7, Math.floorMod(x, 3) == 0 ? "gold_block" : "iron_bars");
            set(x, 4, 7, "dark_oak_planks");
            set(x, 5, 7, "gold_block");
        }
        for (int z = 2; z <= 7; z++) for (int y = 0; y <= 5; y++) set(-24, y, z, y == 5 ? "gold_block" : "dark_oak_planks");
        for (int x = -37; x <= -26; x += 3) {
            set(x, 0, 3, "dark_oak_stairs[facing={-z}]");
            set(x, 0, 2, "barrel[facing=up]");
        }
        // The bar on the right: a back bar of kegs and lights, a counter, stools.
        for (int x = 25; x <= 38; x++) {
            set(x, 0, 2, "dark_oak_planks");
            set(x, 1, 2, Math.floorMod(x, 3) == 0 ? "sea_lantern" : "barrel[facing={+z}]");
            set(x, 2, 2, "dark_oak_slab[type=bottom]");
            if (x >= 26) {
                set(x, 0, 6, "stripped_dark_oak_wood");
                set(x, 1, 6, "smooth_quartz_slab[type=bottom]");
            }
            if (x >= 27 && Math.floorMod(x, 2) == 1) {
                set(x, 0, 8, "dark_oak_fence");
                set(x, 1, 8, "red_carpet");
            }
        }
        for (int z = 3; z <= 6; z++) {
            set(25, 0, z, "stripped_dark_oak_wood");
            set(25, 1, z, "smooth_quartz_slab[type=bottom]");
        }
        // Plants by the atrium.
        for (int x : new int[] {-8, 8}) {
            for (int z : new int[] {-1, 8}) {
                set(x, 0, z, "moss_block");
                set(x, 1, z, "flowering_azalea");
            }
        }
    }

    private void vip() {
        // Glass and gold round the high-limit room, a wide gate.
        for (int x = -9; x <= 9; x++) {
            for (int y = 0; y < CEIL; y++) {
                String b;
                if (Math.abs(x) <= 2 && y <= 4) b = "air";
                else if (Math.abs(x) == 3 && y <= 5 || y == 5 && Math.abs(x) <= 3) b = "gold_block";
                else if (y >= 6) b = y == 6 ? "gold_block" : "black_concrete";
                else b = Math.floorMod(x, 3) == 0 ? "gold_block" : "glass";
                set(x, y, 49, b);
            }
        }
        for (int z = 50; z < BACK_Z - 1; z++) {
            for (int s : new int[] {-9, 9}) {
                for (int y = 0; y < CEIL; y++) set(s, y, z, y >= 6 ? (y == 6 ? "gold_block" : "black_concrete") : Math.floorMod(z, 3) == 0 ? "gold_block" : "glass");
            }
        }
        // A sofa along the back.
        for (int x = -7; x <= 7; x++) set(x, 0, 61, Math.abs(x) == 7 ? "potted_azalea_bush" : "dark_oak_stairs[facing={+z}]");
    }

    private void slotBanks() {
        // End caps lit like the machines.
        for (int z : new int[] {47, 48, 55, 56}) {
            for (int x : new int[] {-33, -27, -22, -16}) {
                set(x, 0, z, "polished_blackstone_bricks");
                set(x, 1, z, "gold_block");
                set(x, 2, z, "ochre_froglight");
            }
        }
    }

    private void raceBook() {
        // A big board on the back wall.
        for (int x = 11; x <= 37; x++) {
            for (int y = 2; y <= 6; y++) set(x, y, BACK_Z - 2, x == 11 || x == 37 || y == 2 || y == 6 ? "gold_block" : "black_concrete");
        }
    }

    /** Hidden light so the floor is bright under the dark ceiling. */
    private void lights() {
        for (int z = -1; z < BACK_Z - 1; z += 4) {
            for (int x = -WALL_X + 3; x < WALL_X - 1; x += 4) {
                if (air(x, 6, z) && get(x, -1, z) != null) set(x, 6, z, "light[level=15]");
            }
        }
    }

    // --- Tables and signs ---

    private void tables() {
        int[] left = {-31, -25, -19, -13, -7}, right = {7, 13, 19, 25, 31};
        String[] l1 = {"blackjack", "blackjack", "blackjack", "blackjack", "blackjack"};
        String[] l2 = {"blackjack", "holdem", "blackjack", "holdem", "blackjack"};
        String[] r1 = {"blackjack", "blackjack", "holdem", "blackjack", "blackjack"};
        String[] r2 = {"sicbo", "bigsix", "sicbo", "bigsix", "sicbo"};
        for (int i = 0; i < 5; i++) {
            spots.add(new Spot(l1[i], left[i], 15, 0, -1));
            spots.add(new Spot(l2[i], left[i], 22, 0, 1));
            spots.add(new Spot(r1[i], right[i], 15, 0, -1));
            spots.add(new Spot(r2[i], right[i], 22, 0, 1));
        }
        for (int x : new int[] {-29, -20, -11}) spots.add(new Spot("roulette", x, 30, 0, -1));
        for (int x : new int[] {-31, -25, -19, -13}) spots.add(new Spot("baccarat", x, 37, 0, 1));
        spots.add(new Spot("bigsix", -7, 37, 0, 1));
        spots.add(new Spot("craps", 11, 30, 0, -1));
        spots.add(new Spot("craps", 23, 30, 0, -1));
        spots.add(new Spot("roulette", 32, 30, 0, -1));
        spots.add(new Spot("roulette", 9, 37, 0, 1));
        spots.add(new Spot("baccarat", 16, 37, 0, 1));
        spots.add(new Spot("baccarat", 22, 37, 0, 1));
        spots.add(new Spot("roulette", 29, 37, 0, 1));
        // High limit.
        spots.add(new Spot("blackjack", -5, 55, 0, -1));
        spots.add(new Spot("roulette", 0, 55, 0, -1));
        spots.add(new Spot("baccarat", 5, 55, 0, -1));
        // Slot banks: back to back, five a side.
        for (int[] bank : new int[][] {{47, 48}, {55, 56}}) {
            for (int x0 : new int[] {-32, -21}) {
                for (int x = x0; x < x0 + 5; x++) {
                    spots.add(new Spot("slot", x, bank[0], 0, -1));
                    spots.add(new Spot("slot", x, bank[1], 0, 1));
                }
            }
        }
        // Keno and the race book.
        spots.add(new Spot("keno", 13, 46, 0, -1));
        spots.add(new Spot("keno", 21, 46, 0, -1));
        spots.add(new Spot("keno", 13, 55, 0, -1));
        for (int x : new int[] {29, 35}) spots.add(new Spot("race", x, 46, 0, -1));
        for (int x : new int[] {21, 29, 35}) spots.add(new Spot("race", x, 55, 0, -1));
        // The leaderboards in the lobby.
        spots.add(new Spot("top", -16, 6, 0, -1));
        spots.add(new Spot("top", 16, 6, 0, -1));
    }

    private void signs() {
        signs.add(new Sign(0, 22.35f, TOWER_Z - 0.56f, 0, -1, 4.2f, "<gold><b>LUCKY CASINO", 0));
        signs.add(new Sign(0, 6.08f, -13.56f, 0, -1, 1.7f, "<gold><b>LUCKY CASINO", 0));
        signs.add(new Sign(0, 6.6f, 10.2f, 0, -1, 1.2f, "<gold><b>TABLE GAMES", 0xB0000000));
        signs.add(new Sign(-24, 5.2f, 44.6f, 0, -1, 2.2f, "<light_purple><b>SLOTS", 0xB0000000));
        signs.add(new Sign(24, 3.5f, BACK_Z - 2.45f, 0, -1, 2.4f, "<green><b>RACE BOOK  ·  KENO", 0));
        signs.add(new Sign(0, 6.08f, 48.44f, 0, -1, 1.5f, "<gold><b>HIGH LIMIT", 0));
        signs.add(new Sign(-31, 4.05f, 7.55f, 0, 1, 1.4f, "<yellow><b>CASHIER", 0));
        signs.add(new Sign(31, 3.3f, 2.55f, 0, 1, 1.4f, "<aqua><b>BAR", 0));
    }

    /** A block-state direction for a direction in the hall. */
    private static String dir(int dx, int dz) {
        if (dx > 0) return "{+x}";
        if (dx < 0) return "{-x}";
        return dz > 0 ? "{+z}" : "{-z}";
    }
}
