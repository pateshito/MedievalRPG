package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntBinaryOperator;

public record StarterVillagePlan(BlockPos center, List<Plot> plots) {
    public static final int GRID = 7;
    public static final int PARCEL = 24;
    public static final int ROAD_WIDTH = 4;
    public static final int FOOTPRINT = GRID * PARCEL;
    private static final Map<Cell, Role> CIVIC_PLOTS = loadCivicPlots();

    private static Map<Cell, Role> loadCivicPlots() {
        var stream = StarterVillagePlan.class.getResourceAsStream("/data/medievalrpg/village/starter_plan.json");
        if (stream == null) {
            throw new IllegalStateException("Missing starter village blueprint");
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var result = new HashMap<Cell, Role>();
            var values = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : values.entrySet()) {
                if (!entry.getKey().matches("[0-6],[0-6]")) {
                    throw new IllegalStateException("Invalid starter village parcel: " + entry.getKey());
                }
                var pos = new Cell(entry.getKey().charAt(0) - '0', entry.getKey().charAt(2) - '0');
                result.put(pos, Role.valueOf(entry.getValue().getAsString().toUpperCase(Locale.ROOT)));
            }
            if (result.get(new Cell(GRID / 2, GRID / 2)) != Role.PLAZA
                    || result.values().stream().filter(role -> role == Role.PLAZA).count() != 1) {
                throw new IllegalStateException("The starter blueprint must have exactly one central plaza");
            }
            for (var role : Role.values()) {
                if (role != Role.HOME && !result.containsValue(role)) {
                    throw new IllegalStateException("Missing required starter village site: " + role);
                }
            }
            if (result.size() > 12) {
                throw new IllegalStateException("The starter blueprint must reserve at least 37 homes");
            }
            return Map.copyOf(result);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read starter village blueprint", ex);
        }
    }

    public StarterVillagePlan {
        plots = List.copyOf(plots);
    }

    public static StarterVillagePlan at(BlockPos center) {
        return at(center, 0);
    }

    public static StarterVillagePlan at(BlockPos center, long seed) {
        int west = center.getX() - FOOTPRINT / 2;
        int north = center.getZ() - FOOTPRINT / 2;
        int usable = PARCEL - ROAD_WIDTH;
        var plots = new ArrayList<Plot>(GRID * GRID);
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                int x = west + col * PARCEL + ROAD_WIDTH / 2;
                int z = north + row * PARCEL + ROAD_WIDTH / 2;
                Role role = CIVIC_PLOTS.getOrDefault(new Cell(col, row), Role.HOME);
                var random = RandomSource.create(seed ^ Mth.getSeed(x, 0, z));
                var rotation = Rotation.values()[random.nextInt(4)];
                var template = VillageTemplate.choose(role, random.nextInt(3));
                var farCorner = new BlockPos(template.width() - 1, 0, template.depth() - 1).rotate(rotation);
                int width = Math.abs(farCorner.getX()) + 3;
                int depth = Math.abs(farCorner.getZ()) + 3;
                if (role == Role.PLAZA) {
                    x = center.getX() - width / 2;
                    z = center.getZ() - depth / 2;
                } else {
                    int westMargin = col == 0 ? 1 : 0;
                    int eastMargin = col == GRID - 1 ? 1 : 0;
                    x += westMargin + random.nextInt(usable - westMargin - eastMargin - width + 1);
                    int northMargin = row == 0 ? 1 : 0;
                    int southMargin = row == GRID - 1 ? 1 : 0;
                    z += northMargin + random.nextInt(usable - northMargin - southMargin - depth + 1);
                }
                plots.add(new Plot(role, x, z, width, depth, rotation, template));
            }
        }
        return new StarterVillagePlan(center, plots);
    }

    static List<Role> outlyingRoles() {
        var roles = new ArrayList<Role>();
        CIVIC_PLOTS.entrySet().stream()
                .sorted(java.util.Comparator.comparingInt((Map.Entry<Cell, Role> entry) -> entry.getKey().row())
                        .thenComparingInt(entry -> entry.getKey().col()))
                .map(Map.Entry::getValue)
                .filter(role -> role != Role.PLAZA)
                .forEach(roles::add);
        while (roles.size() < GRID * GRID - 1) roles.add(Role.HOME);
        return roles;
    }

    public StarterVillagePlan atHeight(int y) {
        return new StarterVillagePlan(center.atY(y), plots);
    }

    boolean isPlotGround(int x, int z) {
        int dx = x - center.getX() + FOOTPRINT / 2;
        int dz = z - center.getZ() + FOOTPRINT / 2;
        var plot = plots.get(dz / PARCEL * GRID + dx / PARCEL);
        return plot.contains(x, z);
    }

    public boolean fits(IntBinaryOperator surface) {
        int west = center.getX() - FOOTPRINT / 2;
        int north = center.getZ() - FOOTPRINT / 2;
        int lowest = center.getY();
        int highest = center.getY();
        for (int x = west; x < west + FOOTPRINT; x++) {
            for (int z = north; z < north + FOOTPRINT; z++) {
                int y = surface.applyAsInt(x, z);
                if (y == StarterSiteSurvey.INVALID_COLUMN) {
                    return false;
                }
                lowest = Math.min(lowest, y);
                highest = Math.max(highest, y);
                if (highest - lowest > 6) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean roadAt(int x, int z) {
        int dx = x - (center.getX() - FOOTPRINT / 2);
        int dz = z - (center.getZ() - FOOTPRINT / 2);
        if (dx < 0 || dz < 0 || dx >= FOOTPRINT || dz >= FOOTPRINT) {
            return false;
        }
        return roadOffset(dx) || roadOffset(dz);
    }

    boolean pavedAt(int x, int z) {
        int dx = x - center.getX() + FOOTPRINT / 2;
        int dz = z - center.getZ() + FOOTPRINT / 2;
        return dx >= 0 && dz >= 0 && dx < FOOTPRINT && dz < FOOTPRINT
                && (pavedOffset(dx) || pavedOffset(dz));
    }

    private static boolean pavedOffset(int offset) {
        return offset < 3 || offset >= FOOTPRINT - 3
                || Math.floorMod(offset + 1, PARCEL) < 3;
    }

    private static boolean roadOffset(int offset) {
        int within = offset % PARCEL;
        return within < ROAD_WIDTH / 2 || within >= PARCEL - ROAD_WIDTH / 2;
    }

    private record Cell(int col, int row) {}

    public enum Role {
        PLAZA, TOWN_HALL, MARKET, SMITHY, INN, BARRACKS, FARM, GUILD, STOREHOUSE, HOME
    }

    public record Plot(Role role, int west, int north, int width, int depth, Rotation rotation, VillageTemplate template) {
        boolean contains(int x, int z) {
            return x >= west && x < west + width && z >= north && z < north + depth;
        }
    }
}
