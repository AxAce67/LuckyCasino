import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;
import sh.aki.luckycasino.paper.HallPlan;

/** Writes the casino hall's design as JSON for tools/render-hall.py. Run: java -cp paper/build/classes/java/main tools/DumpHall.java out.json */
public class DumpHall {
    public static void main(String[] args) throws Exception {
        HallPlan p = HallPlan.make();
        Map<String, Integer> index = new HashMap<>();
        StringBuilder palette = new StringBuilder(), cells = new StringBuilder();
        for (int y = HallPlan.MIN_Y; y <= HallPlan.MAX_Y; y++) {
            for (int z = HallPlan.MIN_Z; z <= HallPlan.MAX_Z; z++) {
                for (int x = HallPlan.MIN_X; x <= HallPlan.MAX_X; x++) {
                    String b = p.get(x, y, z);
                    if (b == null) b = "keep";
                    Integer k = index.get(b);
                    if (k == null) {
                        k = index.size();
                        index.put(b, k);
                        palette.append(palette.length() == 0 ? "" : ",").append('"').append(b.replace("\"", "\\\"")).append('"');
                    }
                    cells.append(cells.length() == 0 ? "" : ",").append(k);
                }
            }
        }
        StringBuilder spots = new StringBuilder();
        for (HallPlan.Spot s : p.spots) {
            spots.append(spots.length() == 0 ? "" : ",").append(String.format("[\"%s\",%d,%d,%d,%d]", s.game(), s.x(), s.z(), s.dx(), s.dz()));
        }
        try (PrintWriter out = new PrintWriter(args[0])) {
            out.printf("{\"min\":[%d,%d,%d],\"max\":[%d,%d,%d],\"palette\":[%s],\"cells\":[%s],\"spots\":[%s]}%n",
                    HallPlan.MIN_X, HallPlan.MIN_Y, HallPlan.MIN_Z, HallPlan.MAX_X, HallPlan.MAX_Y, HallPlan.MAX_Z, palette, cells, spots);
        }
    }
}
