package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

record VillageTemplate(ResourceLocation id, int width, int depth, BlockPos entrance, Direction front,
                       BlockPos assignment, BlockPos secondBed, ResourceLocation extraStation) {
    private static final VillageTemplate DOUBLE_DOOR_HOUSE = new VillageTemplate(id("house/med_2"), 13, 12,
            new BlockPos(4, 1, 1), Direction.NORTH, new BlockPos(9, 1, 6), new BlockPos(9, 1, 7), null);
    private static final VillageTemplate COTTAGE = new VillageTemplate(id("house/med_3"), 14, 12,
            new BlockPos(5, 1, 11), Direction.SOUTH, new BlockPos(10, 1, 3), new BlockPos(10, 1, 5), null);
    private static final VillageTemplate TALL_HOUSE = new VillageTemplate(id("house/big_1"), 15, 12,
            new BlockPos(5, 1, 11), Direction.SOUTH, new BlockPos(3, 6, 5), new BlockPos(3, 6, 7), null);

    /** The most furnished CTOV house: two floors, three beds, kitchen and storage. Used by new villages only. */
    private static final VillageTemplate MANOR = new VillageTemplate(id("house/big_2"), 18, 14,
            new BlockPos(6, 1, 13), Direction.SOUTH, new BlockPos(3, 6, 3), new BlockPos(3, 6, 5), null);

    int pathWidth() {
        return this == DOUBLE_DOOR_HOUSE || id.equals(id("jobsite/barracks")) ? 4 : 3;
    }

    /**
     * Templates for new (organic) villages: the plainest house is replaced by the manor. Legacy plans keep
     * {@link #choose} so existing worlds are reconstructed with the same buildings.
     */
    static VillageTemplate organic(StarterVillagePlan.Role role, int variant) {
        return role == StarterVillagePlan.Role.HOME && variant == 0 ? MANOR : choose(role, variant);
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
