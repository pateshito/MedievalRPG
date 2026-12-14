package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Map;

/** Development aid: renders generated village layouts as top-down PNG maps in build/village-preview. */
public final class VillagePreview {
    private static final int SCALE = 3;
    private static final Map<StarterVillagePlan.Role, Color> COLORS = Map.of(
            StarterVillagePlan.Role.PLAZA, new Color(0xD8C08A), StarterVillagePlan.Role.HOME, new Color(0xA0522D),
            StarterVillagePlan.Role.FARM, new Color(0xE3C34A), StarterVillagePlan.Role.SMITHY, new Color(0x555555),
            StarterVillagePlan.Role.MARKET, new Color(0x8E44AD), StarterVillagePlan.Role.INN, new Color(0xC0392B),
            StarterVillagePlan.Role.GUILD, new Color(0x2E64C8), StarterVillagePlan.Role.TOWN_HALL, new Color(0xF0F0F0),
            StarterVillagePlan.Role.BARRACKS, new Color(0x111111), StarterVillagePlan.Role.STOREHOUSE, new Color(0x6E4B2A));

    private VillagePreview() {}

    public static void main(String[] args) throws IOException {
        var out = new File(args.length > 0 ? args[0] : "build/village-preview");
        out.mkdirs();
        int size = OrganicVillagePlan.RADIUS * 2 + 2;
        for (long seed : new long[]{7, 42, 1234}) {
            render(flat(size), seed, new File(out, "flat-" + seed + ".png"));
            render(hills(size, seed), seed, new File(out, "hills-" + seed + ".png"));
            render(mountains(size, seed), seed, new File(out, "mountains-" + seed + ".png"));
        }
    }

    static OrganicVillagePlan.Terrain flat(int size) {
        int[][] ground = new int[size][size];
        for (int[] row : ground) java.util.Arrays.fill(row, 64);
        return new OrganicVillagePlan.Terrain(ground, ground, new boolean[size][size]);
    }

    static OrganicVillagePlan.Terrain hills(int size, long seed) {
        int[][] ground = new int[size][size];
        boolean[][] wet = new boolean[size][size];
        double a = (seed % 7) * 0.4, b = (seed % 5) * 0.7;
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                double h = 4 * Math.sin(x / 23.0 + a) + 3 * Math.cos(z / 17.0 + b) + 2 * Math.sin((x + z) / 31.0);
                ground[x][z] = 64 + (int) Math.round(h);
                double river = Math.abs(z - size * 0.75 - 10 * Math.sin(x / 19.0 + a));
                wet[x][z] = river < 4;
            }
        }
        return new OrganicVillagePlan.Terrain(ground, ground, wet);
    }

    /** Steeper rolling hills: half again the relief of {@link #hills}, without the river. */
    static OrganicVillagePlan.Terrain mountains(int size, long seed) {
        int[][] ground = new int[size][size];
        double a = (seed % 7) * 0.4, b = (seed % 5) * 0.7;
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                double h = 6 * Math.sin(x / 23.0 + a) + 4.5 * Math.cos(z / 17.0 + b) + 3 * Math.sin((x + z) / 31.0);
                ground[x][z] = 64 + (int) Math.round(h);
            }
        }
        return new OrganicVillagePlan.Terrain(ground, ground, new boolean[size][size]);
    }

    /** Cut and fill along the roads: how far the road surface is from the natural ground. */
    static String roadReport(OrganicVillagePlan.Terrain terrain, OrganicVillagePlan.Layout layout) {
        int offset = OrganicVillagePlan.RADIUS + 1;
        int deep = 0, cells = 0, worst = 0, steps = 0;
        long total = 0;
        for (var entry : layout.roads().entrySet()) {
            var pos = entry.getKey();
            int diff = Math.abs(entry.getValue() - terrain.surface()[pos.getX() + offset][pos.getZ() + offset]);
            total += diff;
            worst = Math.max(worst, diff);
            if (diff > 3) deep++;
            cells++;
            var east = layout.roads().get(pos.east());
            if (east != null && !east.equals(entry.getValue())) steps++;
        }
        return String.format("road cells=%d meanCutFill=%.2f worst=%d deep(>3)=%d steps=%d", cells, (double) total / cells, worst, deep, steps);
    }

    static void render(OrganicVillagePlan.Terrain terrain, long seed, File file) throws IOException {
        int size = terrain.ground().length;
        int offset = OrganicVillagePlan.RADIUS + 1;
        var layout = new OrganicVillagePlan(0, 0, terrain, seed, 0, 0).place();
        var image = new BufferedImage(size * SCALE, size * SCALE, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                int shade = Math.clamp(110 + (terrain.ground()[x][z] - 64) * 9, 40, 220);
                g.setColor(terrain.wet()[x][z] ? new Color(0x3A6EA5) : new Color(shade / 3, shade, shade / 3));
                g.fillRect(x * SCALE, z * SCALE, SCALE, SCALE);
            }
        }
        if (layout != null) {
            g.setColor(new Color(0x9A9A9A));
            for (BlockPos road : layout.roads().keySet()) {
                g.fillRect((road.getX() + offset) * SCALE, (road.getZ() + offset) * SCALE, SCALE, SCALE);
            }
            for (var plot : layout.plan().plots()) {
                g.setColor(COLORS.getOrDefault(plot.role(), Color.MAGENTA));
                g.fillRect((plot.west() + offset + 1) * SCALE, (plot.north() + offset + 1) * SCALE,
                        (plot.width() - 2) * SCALE, (plot.depth() - 2) * SCALE);
                g.setColor(Color.BLACK);
                g.drawRect((plot.west() + offset + 1) * SCALE, (plot.north() + offset + 1) * SCALE,
                        (plot.width() - 2) * SCALE, (plot.depth() - 2) * SCALE);
            }
            for (var deco : layout.decorations()) {
                g.setColor(deco.template().getPath().contains("lamp") ? new Color(0xFFD700)
                        : deco.template().getPath().contains("well") || deco.template().getPath().contains("fountain")
                        ? new Color(0x66CCFF) : new Color(0xFF66CC));
                g.fillRect((deco.pos().getX() + offset) * SCALE, (deco.pos().getZ() + offset) * SCALE,
                        deco.footprintX() * SCALE, deco.footprintZ() * SCALE);
            }
        } else {
            g.setColor(Color.RED);
            g.drawString("NO LAYOUT", 20, 20);
        }
        g.dispose();
        ImageIO.write(image, "png", file);
        System.out.println(file + (layout == null ? " (no layout)" : " plots=" + layout.plan().plots().size()
                + " " + roadReport(terrain, layout)));
    }
}
