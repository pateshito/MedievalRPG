package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

record VillageTemplate(ResourceLocation id, int width, int depth, BlockPos entrance, Direction front,
                       BlockPos assignment, BlockPos secondBed, ResourceLocation extraStation) {
    private static final VillageTemplate DOUBLE_DOOR_HOUSE = new VillageTemplate(id("house/med_2"), 13, 12,
            new BlockPos(4, 1, 1), Direction.NORTH, new BlockPos(9, 1, 6), new BlockPos(9, 1, 7), null);
    private static final VillageTemplate COTTAGE = new VillageTemplate(id("house/med_3"), 14, 12,
            new BlockPos(5, 1, 11), Direction.SOUTH, new BlockPos(10, 1, 3), new BlockPos(10, 1, 5), null);
    private static final VillageTemplate TALL_HOUSE = new VillageTemplate(id("house/big_1"), 15, 12,
            new BlockPos(5, 1, 11), Direction.SOUTH, new BlockPos(3, 6, 5), new BlockPos(3, 6, 7), null);

    int pathWidth() {
        return this == DOUBLE_DOOR_HOUSE || id.equals(id("jobsite/barracks")) ? 4 : 3;
    }

    /** Homes of new villages: Tudor cottages and Swiss chalets from Towns and Towers, mixed. */
    private static final List<VillageTemplate> HOMES = List.of(
            tudor("tudor_large_house_1", 7, 12, 6, 6, new BlockPos(4, 4, 3), new BlockPos(4, 4, 8)),
            tudor("tudor_small_house_1", 7, 8, 6, 3, new BlockPos(2, 2, 4), null),
            tudor("tudor_small_house_2", 7, 8, 6, 3, new BlockPos(2, 2, 2), null),
            tudor("tudor_small_house_3", 7, 10, 6, 4, new BlockPos(2, 2, 5), null),
            tudor("tudor_small_house_4", 7, 8, 6, 3, new BlockPos(2, 1, 4), null),
            meadow("meadow_small_house_1", 9, 9, 4, new BlockPos(3, 1, 5), new BlockPos(5, 1, 3)),
            meadow("meadow_small_house_2", 9, 9, 4, new BlockPos(5, 1, 3), null),
            meadow("meadow_medium_house_1", 9, 13, 6, new BlockPos(3, 1, 3), new BlockPos(3, 5, 3)),
            meadow("meadow_medium_house_2", 12, 13, 4, new BlockPos(5, 5, 5), new BlockPos(8, 5, 3)),
            meadow("meadow_medium_house_3", 12, 12, 4, new BlockPos(3, 5, 3), null),
            meadow("meadow_medium_house_4", 12, 12, 4, new BlockPos(3, 5, 3), new BlockPos(5, 5, 3)),
            meadow("meadow_medium_house_5", 11, 11, 5, new BlockPos(5, 1, 7), new BlockPos(7, 1, 7)));

    /**
     * Templates for new (organic) villages, from Towns and Towers: a Tudor or a Swiss building for each trade, chosen by
     * {@code variant}. Legacy plans keep {@link #choose} so existing worlds are reconstructed with the same buildings.
     */
    static VillageTemplate organic(StarterVillagePlan.Role role, int variant) {
        var options = organicOptions(role);
        return options.get(Math.floorMod(variant, options.size()));
    }

    /** The smallest organic template of a role, tried where the chosen one does not fit. */
    static VillageTemplate compact(StarterVillagePlan.Role role) {
        return organicOptions(role).stream().min(java.util.Comparator.comparingInt(t -> t.width() * t.depth())).orElseThrow();
    }

    static List<VillageTemplate> organicOptions(StarterVillagePlan.Role role) {
        return switch (role) {
            case HOME -> HOMES;
            case PLAZA -> List.of(new VillageTemplate(tt("exclusives/tudor/town_centers/tudor_meeting_point_1"), 13, 13,
                    new BlockPos(6, 1, 0), Direction.NORTH, new BlockPos(6, 2, 6), null, null));
            case FARM -> List.of(tudorWork("tudor_farmer_1", 7, 11, 6, 5, new BlockPos(4, 2, 6), null));
            case SMITHY -> List.of(tudorWork("tudor_toolsmith_and_weaponsmith_1", 8, 11, 7, 5, new BlockPos(2, 2, 3), null),
                    meadowWork("meadow_toolsmith_and_weaponsmith_1", 11, 13, 3, new BlockPos(7, 2, 8), null));
            case GUILD -> List.of(tudorWork("tudor_library_1", 9, 10, 8, 3, new BlockPos(4, 2, 6), null),
                    meadowWork("meadow_cartographer_and_library_1", 13, 13, 4, new BlockPos(9, 1, 4), null));
            case TOWN_HALL -> List.of(tudorWork("tudor_temple_1", 8, 14, 7, 9, new BlockPos(4, 1, 6), null),
                    meadowWork("meadow_temple_1", 11, 11, 5, new BlockPos(8, 3, 5), null));
            // The market keeper's stock is a barrel: it replaces a chest beside the loom.
            case MARKET -> List.of(tudorWork("tudor_shepherd_1", 6, 10, 5, 4, new BlockPos(3, 2, 2), "barrel"),
                    meadowWork("meadow_shepherd_1", 12, 12, 5, new BlockPos(7, 1, 4), "barrel"));
            case INN -> List.of(meadowWork("meadow_large_house_1", 17, 13, 6, new BlockPos(7, 1, 3), null),
                    tudorWork("tudor_fisher_1", 8, 12, 7, 7, new BlockPos(2, 2, 6), null));
            // The guards' weaponsmith needs a grindstone: it replaces the armourer's blast furnace.
            case BARRACKS -> List.of(tudorWork("tudor_butcher_and_armorer_1", 9, 12, 8, 4, new BlockPos(2, 4, 7), "grindstone"),
                    meadowWork("meadow_armorer_and_leatherworker_1", 11, 10, 5, new BlockPos(5, 2, 8), "grindstone"));
            case STOREHOUSE -> List.of(tudorWork("tudor_mason_1", 8, 10, 7, 5, new BlockPos(2, 2, 5), null),
                    meadowWork("meadow_butcher_and_mason_1", 11, 13, 4, new BlockPos(7, 1, 11), null));
        };
    }

    /**
     * The processor list Towns and Towers applies to this template in its own villages: the Swiss buildings turn their
     * cyan concrete markers into gravel, stone and paths, the Tudor farm varies its crops. Null for none.
     */
    ResourceLocation processors() {
        if (!fromTownsAndTowers()) return null;
        var path = id.getPath();
        if (path.contains("meadow_swiss")) return tt("common_swiss");
        if (path.contains("tudor/town_centers")) return tt("exclusives/street_tudor");
        if (path.endsWith("tudor_farmer_1")) return ResourceLocation.withDefaultNamespace("farm_plains");
        return null;
    }

    /** Towns and Towers templates sit their street jigsaw one layer up, over a sunk foundation. */
    boolean fromTownsAndTowers() {
        return id.getNamespace().equals("kaisyn");
    }

    private static VillageTemplate tudor(String name, int width, int depth, int doorX, int doorZ, BlockPos bed, BlockPos secondBed) {
        return new VillageTemplate(tt("exclusives/tudor/houses/" + name), width, depth, new BlockPos(doorX, 1, doorZ),
                Direction.EAST, bed, secondBed, null);
    }

    private static VillageTemplate meadow(String name, int width, int depth, int doorZ, BlockPos bed, BlockPos secondBed) {
        return new VillageTemplate(tt("meadow_swiss/houses/" + name), width, depth, new BlockPos(0, 1, doorZ),
                Direction.WEST, bed, secondBed, null);
    }

    private static VillageTemplate tudorWork(String name, int width, int depth, int doorX, int doorZ, BlockPos station, String extra) {
        return new VillageTemplate(tt("exclusives/tudor/houses/" + name), width, depth, new BlockPos(doorX, 1, doorZ),
                Direction.EAST, station, null, extra == null ? null : ResourceLocation.withDefaultNamespace(extra));
    }

    private static VillageTemplate meadowWork(String name, int width, int depth, int doorZ, BlockPos station, String extra) {
        return new VillageTemplate(tt("meadow_swiss/houses/" + name), width, depth, new BlockPos(0, 1, doorZ),
                Direction.WEST, station, null, extra == null ? null : ResourceLocation.withDefaultNamespace(extra));
    }

    private static ResourceLocation tt(String path) {
        return ResourceLocation.fromNamespaceAndPath("kaisyn", "village/" + path);
    }

    static VillageTemplate choose(StarterVillagePlan.Role role, int variant) {
        return switch (role) {
            case HOME -> switch (variant) {
                case 0 -> DOUBLE_DOOR_HOUSE;
                case 1 -> COTTAGE;
                default -> TALL_HOUSE;
            };
            case PLAZA -> new VillageTemplate(id("town_center"), 13, 13,
                    new BlockPos(6, 1, 0), Direction.NORTH, BlockPos.ZERO, null, null);
            case FARM -> building("farm", 16, 12, new BlockPos(7, 1, 11), Direction.SOUTH, new BlockPos(13, 2, 4), null);
            case TOWN_HALL -> building("cartography", 11, 11, new BlockPos(5, 1, 10), Direction.SOUTH, new BlockPos(3, 1, 7), null);
            case GUILD -> building("library", 11, 12, new BlockPos(5, 1, 11), Direction.SOUTH, new BlockPos(3, 1, 5), null);
            case SMITHY -> building("smith", 11, 11, new BlockPos(7, 1, 10), Direction.SOUTH, new BlockPos(4, 1, 7), null);
            case MARKET -> building("shepherd", 16, 12, new BlockPos(7, 1, 11), Direction.SOUTH, new BlockPos(5, 1, 4), "barrel");
            case INN -> building("tavern", 13, 13, new BlockPos(7, 1, 0), Direction.NORTH, new BlockPos(10, 2, 4), null);
            case BARRACKS -> building("barracks", 12, 12, new BlockPos(6, 1, 0), Direction.NORTH, new BlockPos(7, 1, 8), "grindstone");
            case STOREHOUSE -> building("warehouse", 11, 11, new BlockPos(5, 1, 10), Direction.SOUTH, new BlockPos(6, 2, 3), null);
        };
    }

    private static VillageTemplate building(String name, int width, int depth, BlockPos entrance, Direction front,
                                            BlockPos assignment, String station) {
        return new VillageTemplate(id("jobsite/" + name), width, depth, entrance, front, assignment, null,
                station == null ? null : ResourceLocation.withDefaultNamespace(station));
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("ctov", "village/taiga/" + name);
    }
}
