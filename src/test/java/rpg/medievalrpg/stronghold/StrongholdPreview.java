package rpg.medievalrpg.stronghold;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.material.MapColor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Development aid: ./gradlew strongholdPreview draws the strongholds in build/stronghold-preview without opening the game,
 * from the south-east and cut in half. The first argument is the folder; the others, the plans to draw.
 */
public final class StrongholdPreview {
    private StrongholdPreview() {}

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        // The game starts without its mod loader here.
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        Bootstrap.bootStrap();
        var out = new File(args.length > 0 ? args[0] : "build/stronghold-preview");
        out.mkdirs();
        String[] plans = args.length > 1 ? java.util.Arrays.copyOfRange(args, 1, args.length) : new String[] {"orc", "goblin", "dark_elf", "troll", "fortress"};
        if (plans[0].startsWith("check")) {
            // "check300" looks for faults in the fortresses of so many seeds, without drawing them.
            var faults = java.util.stream.LongStream.range(0, Long.parseLong(plans[0].substring(5))).parallel().boxed().flatMap(seed -> {
                try {
                    var b = StrongholdPlans.draw(new StrongholdPlans.Key(StrongholdPlans.FORTRESS, seed));
                    var found = new java.util.ArrayList<>(StrongholdChecks.problems(b));
                    if (b.posts.size() < 120 || b.posts.size() > 200 || b.chests.size() < 40) found.add(b.posts.size() + " posts and " + b.chests.size() + " chests");
                    return found.stream().map(problem -> seed + ": " + problem);
                } catch (RuntimeException problem) {
                    return java.util.stream.Stream.of(seed + ": " + problem);
                }
            }).toList();
            System.out.println(faults.size() + " faults");
            faults.stream().limit(40).forEach(System.out::println);
            return;
        }
        java.util.Arrays.stream(plans).parallel().forEach(name -> {
            // "fortress:133" draws the one of that seed.
            String plan = name.split(":")[0];
            long seed = name.contains(":") ? Long.parseLong(name.split(":")[1]) : 5;
            // This seed leaves the gate to the south.
            long start = System.nanoTime();
            var b = StrongholdPlans.draw(new StrongholdPlans.Key(plan, seed));
            var report = new StringBuilder(String.format("%s: %d ms, height %d..%d, %d posts, %d chests%n", name, (System.nanoTime() - start) / 1_000_000,
                    b.bottom, b.top, b.posts.size(), b.chests.size()));
            for (var problem : StrongholdChecks.problems(b)) report.append("  ").append(problem).append('\n');
            System.out.print(report);
            int scale = plan.equals("fortress") ? 5 : plan.endsWith("_bastion") ? 8 : 12;
            write(view(b, scale, false), new File(out, name.replace(':', '-') + ".png"));
            write(view(b, scale, true), new File(out, name.replace(':', '-') + "-cut.png"));
            write(top(b, plan.equals("fortress") ? 5 : plan.endsWith("_bastion") ? 9 : 14), new File(out, name.replace(':', '-') + "-top.png"));
        });
    }

    private static void write(BufferedImage image, File file) {
        try {
            ImageIO.write(image, "png", file);
        } catch (IOException problem) {
            throw new java.io.UncheckedIOException(problem);
        }
    }

    private static int colour(Blueprint b, int x, int y, int z) {
        var state = b.turned(x, y, z);
        if (state == null || state.isAir()) return y == 0 && state == null && b.land == null && Blueprint.octagon(x, z) <= b.pad ? 0x808080 : 0;
        var map = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return map == MapColor.NONE ? state.getLightEmission() > 0 ? 0xFFC040 : 0xA0B0C0 : map.col;
    }

    /** A view from above and the south, turned a little: each block is a square with a lit top and a dark front. */
    private static BufferedImage view(Blueprint b, int scale, boolean cut) {
        int r = b.reach(), half = scale / 2;
        int width = r * 4 * half + 40, height = r * 2 * half + (b.top - b.bottom) * scale + 80;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) image.setRGB(x, y, 0xB8C8D8);
        var g = image.createGraphics();
        int cx = width / 2, base = height - r * half - 40 + b.bottom * scale / 2;
        for (int depth = -2 * r; depth <= 2 * r; depth++) for (int x = -r; x <= r; x++) {
            int z = depth - x;
            if (z < -r || z > r || cut && z > 0 && x < z * 9) continue;
            for (int y = cut ? b.bottom : b.land != null ? -1 : 0; y <= b.top; y++) {
                int colour = colour(b, x, y, z);
                if (colour == 0) continue;
                if (colour(b, x + 1, y, z) != 0 && colour(b, x, y, z + 1) != 0 && colour(b, x, y + 1, z) != 0 && !(cut && (z == 0 || x == z * 9))) continue;
                int px = cx + (x - z) * half, py = base + (x + z) * half / 2 - y * half;
                g.setColor(shade(colour, 1.05));
                g.fillPolygon(new int[] {px, px + half, px, px - half}, new int[] {py - half / 2 - half, py - half, py - half + half / 2, py - half}, 4);
                g.setColor(shade(colour, 0.8));
                g.fillPolygon(new int[] {px - half, px, px, px - half}, new int[] {py - half, py - half + half / 2, py + half / 2, py}, 4);
                g.setColor(shade(colour, 0.6));
                g.fillPolygon(new int[] {px + half, px, px, px + half}, new int[] {py - half, py - half + half / 2, py + half / 2, py}, 4);
            }
        }
        int first = 0;
        while (first < height - 1 && java.util.stream.IntStream.range(0, width).allMatch(new Row(image, first)::plain)) first++;
        return image.getSubimage(0, Math.max(0, first - 10), width, height - Math.max(0, first - 10));
    }

    private record Row(BufferedImage image, int y) {
        boolean plain(int x) {
            return (image.getRGB(x, y) & 0xFFFFFF) == 0xB8C8D8;
        }
    }

    private static BufferedImage top(Blueprint b, int scale) {
        int r = b.pad;
        var image = new BufferedImage((2 * r + 1) * scale, (2 * r + 1) * scale, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = b.top; y >= -5; y--) {
            int colour = colour(b, x, y, z);
            if (colour == 0) continue;
            g.setColor(shade(colour, 0.55 + 0.55 * Math.min(1, Math.max(0, y) / 40.0)));
            g.fillRect((x + r) * scale, (z + r) * scale, scale, scale);
            break;
        }
        g.setColor(java.awt.Color.CYAN);
        for (var post : b.posts) g.fillOval((post.at().getX() + r) * scale, (post.at().getZ() + r) * scale, Math.max(4, scale / 2), Math.max(4, scale / 2));
        return image;
    }

    private static java.awt.Color shade(int rgb, double by) {
        return new java.awt.Color(Math.min(255, (int) ((rgb >> 16 & 255) * by)), Math.min(255, (int) ((rgb >> 8 & 255) * by)), Math.min(255, (int) ((rgb & 255) * by)));
    }
}
