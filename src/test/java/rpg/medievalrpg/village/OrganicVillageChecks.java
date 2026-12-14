package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayDeque;
import java.util.HashSet;

public final class OrganicVillageChecks {
    private OrganicVillageChecks() {}

    public static void check() {
        int radius = OrganicVillagePlan.RADIUS;
        int size = radius * 2 + 2;
        int[][] ground = new int[size][size];
        int[][] surface = new int[size][size];
        boolean[][] wet = new boolean[size][size];
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                ground[x][z] = 62 + x / 48 + z / 57;
                surface[x][z] = ground[x][z] + (z > 135 ? 1 : 0);
                // An inlet and a separate pond. The former square layout would grade both areas.
                wet[x][z] = x < 37 + z / 5 || x > 148 && z > 101 && z < 125;
            }
        }
        var terrain = new OrganicVillagePlan.Terrain(ground, surface, wet);
        var layout = new OrganicVillagePlan(0, 0, terrain, 42, 0, 0).place();
        require(layout != null, "No layout on a coastal hillside");
        require(layout.equals(new OrganicVillagePlan(0, 0, terrain, 42, 0, 0).place()), "Village differs on repeat generation");
        require(layout.plan().plots().size() == 49, "Settlement lost buildings");
        require(layout.plan().plots().stream().allMatch(plot -> plot.template().fromTownsAndTowers()),
                "New villages should be built from Towns and Towers templates");
        int[][] flat = new int[size][size];
        for (int[] row : flat) java.util.Arrays.fill(row, 64);
        var open = new OrganicVillagePlan(0, 0, new OrganicVillagePlan.Terrain(flat, flat, new boolean[size][size]), 7, 0, 0).place();
        require(open != null, "No layout on flat ground");
        long homeStyles = open.plan().plots().stream().filter(plot -> plot.role() == StarterVillagePlan.Role.HOME)
                .map(plot -> plot.template().id()).distinct().count();
        require(homeStyles >= 8, "Homes repeat too much: only " + homeStyles + " designs");
        require(open.plan().plots().stream().anyMatch(plot -> plot.template().id().getPath().contains("tudor"))
                && open.plan().plots().stream().anyMatch(plot -> plot.template().id().getPath().contains("meadow")),
                "Both Tudor and Swiss buildings should appear");
        require(layout.plan().plots().stream().map(StarterVillagePlan.Plot::rotation).distinct().count() == 4,
                "Houses should face all four directions on this fixture");

        // On steep rolling hills nearly every plot and road blends into the slope: few steps of two blocks are left.
        var steep = VillagePreview.mountains(size, 42);
        var mountain = new OrganicVillagePlan(0, 0, steep, 42, 0, 0).place();
        require(mountain != null && mountain.plan().plots().size() == 49, "No full village on steep hills");
        int walls = VillagePreview.walls(steep, mountain);
        require(walls <= 150, "Too many earth walls on steep hills: " + walls);

        for (var candidate : java.util.List.of(layout, open)) {
            var taken = new HashSet<BlockPos>();
            for (var plot : candidate.plan().plots()) {
                for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
                    for (int z = plot.north(); z < plot.north() + plot.depth(); z++) taken.add(new BlockPos(x, 0, z));
                }
            }
            int lamps = 0, squares = 0;
            for (var decoration : candidate.decorations()) {
                var path = decoration.template().getPath();
                if (path.contains("lamp")) lamps++;
                if (path.contains("well") || path.contains("fountain")) squares++;
                for (int dx = 0; dx < decoration.footprintX(); dx++) {
                    for (int dz = 0; dz < decoration.footprintZ(); dz++) {
                        var column = new BlockPos(decoration.pos().getX() + dx, 0, decoration.pos().getZ() + dz);
                        require(taken.add(column), "A decoration overlaps a building or another decoration at " + column);
                        require(!candidate.roads().containsKey(column), "A decoration blocks a road at " + column);
                    }
                }
            }
            require(lamps >= 6, "Too few street lamps: " + lamps);
            require(squares == 1, "Expected one well or fountain by the plaza, found " + squares);
        }

        var visited = new HashSet<BlockPos>();
        var allRoads = new HashSet<>(layout.roads().keySet());
        var plaza = layout.plan().plots().getFirst();
        var footprint = new HashSet<BlockPos>();
        for (var plot : layout.plan().plots()) {
            for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
                for (int z = plot.north(); z < plot.north() + plot.depth(); z++) {
                    var column = new BlockPos(x, 0, z);
                    require(footprint.add(column), "Building footprints overlap");
                    require(!allRoads.contains(column), "Road overlaps a building");
                    require(!wet[x + radius + 1][z + radius + 1], "Building on wet ground");
                    // Plots sit on the mean height of their ground, cut into the higher part: at most the relief allowed.
                    require(layout.floors().get(plot) >= surface[x + radius + 1][z + radius + 1] - 6, "Building cut too deep");
                    if (plot == plaza) allRoads.add(column);
                }
            }
        }
        var pending = new ArrayDeque<BlockPos>();
        pending.add(BlockPos.ZERO);
        while (!pending.isEmpty()) {
            var current = pending.remove();
            if (!visited.add(current)) continue;
            for (var direction : Direction.Plane.HORIZONTAL) {
                var neighbor = current.relative(direction);
                if (allRoads.contains(neighbor) && !visited.contains(neighbor)) pending.add(neighbor);
            }
        }
        require(visited.containsAll(allRoads), "Roads do not all link to the plaza");
        layout.roads().forEach((column, y) -> {
            int x = column.getX() + radius + 1, z = column.getZ() + radius + 1;
            require(!wet[x][z], "Road crosses water");
            // Roads sit on the mean height of their neighbourhood and may cut shallowly into a slope; the build slopes the sides.
            require(y >= surface[x][z] - 2, "Road cut more than two blocks below ground at " + column + ": " + y + " < " + surface[x][z]);
            for (var direction : Direction.Plane.HORIZONTAL) {
                var neighbor = layout.roads().get(column.relative(direction));
                require(neighbor == null || Math.abs(neighbor - y) <= 1, "Broken road gradient");
            }
        });
        require(layout.roads().size() + footprint.size() < size * size / 2, "Excessive ground coverage");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
