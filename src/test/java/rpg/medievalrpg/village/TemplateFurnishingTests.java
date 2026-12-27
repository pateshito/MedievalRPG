package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.util.HashSet;
import java.util.List;

/** CTOV templates as the village places them: vanilla stand-ins for absent mods and a bed for each worker. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class TemplateFurnishingTests {
    /** Without its entities, as the game places a template: an item frame may have nothing to hang on here. */
    private static final StructurePlaceSettings SETTINGS = new StructurePlaceSettings().setIgnoreEntities(true);

    private static final boolean CTOV = net.neoforged.fml.ModList.get().isLoaded("ctov");

    private TemplateFurnishingTests() {}

    @GameTest(template = "rpg_platform", timeoutTicks = 400)
    public static void serviceBuildingsAreFurnished(GameTestHelper helper) {
        // These are the buildings of the villages of old worlds, which only CTOV, an optional mod, brings.
        if (!CTOV) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var base = helper.absolutePos(BlockPos.ZERO).above(60);
        var roles = List.of(StarterVillagePlan.Role.SMITHY, StarterVillagePlan.Role.FARM, StarterVillagePlan.Role.MARKET,
                StarterVillagePlan.Role.INN, StarterVillagePlan.Role.GUILD, StarterVillagePlan.Role.TOWN_HALL,
                StarterVillagePlan.Role.STOREHOUSE, StarterVillagePlan.Role.BARRACKS);
        var report = new StringBuilder();
        int withBeds = 0;
        var taken = new HashSet<BlockPos>();
        for (int index = 0; index < roles.size(); index++) {
            var role = roles.get(index);
            var definition = VillageTemplate.choose(role, 0);
            var origin = base.above(index * 22);
            var template = level.getStructureManager().get(definition.id());
            check(template.isPresent(), "missing template " + definition.id());
            template.get().placeInWorld(level, origin, origin, SETTINGS, level.getRandom(), 2);
            int replaced = TemplateFurnishing.replaceMissingBlocks(level, definition.id(), origin::offset);
            var plot = new StarterVillagePlan.Plot(role, origin.getX(), origin.getZ(), definition.width(), definition.depth(),
                    Rotation.NONE, definition);
            var station = origin.offset(definition.assignment());
            var inside = TemplateFurnishing.interior(level, plot, station);
            var templateBeds = new HashSet<BlockPos>();
            for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
                for (int z = plot.north(); z < plot.north() + plot.depth(); z++) {
                    for (int y = origin.getY(); y < origin.getY() + 20; y++) {
                        var pos = new BlockPos(x, y, z);
                        if (level.getBlockState(pos).getBlock() instanceof BedBlock) templateBeds.add(pos);
                    }
                }
            }
            var bed = role == StarterVillagePlan.Role.BARRACKS ? null : TemplateFurnishing.workerBed(level, plot,
                    origin.offset(definition.entrance()), station, taken);
            if (bed != null) {
                taken.add(bed);
                check(templateBeds.contains(bed) || inside.contains(bed),
                        role + ": the added bed is not inside the building, at " + bed.subtract(origin).toShortString());
                check(level.getBlockState(bed).getBlock() instanceof BedBlock, role + ": the bed is not a bed");
                check(plot.contains(bed.getX(), bed.getZ()), role + ": the bed is outside the plot");
                withBeds++;
            }
            report.append(role).append(": replaced ").append(replaced).append(", bed ")
                    .append(bed == null ? "none" : bed.subtract(origin).toShortString()).append("; ");
            switch (role) {
                case STOREHOUSE -> check(replaced == 8, "the storehouse boxes and table were not replaced: " + replaced);
                case INN, BARRACKS -> check(replaced == 1, role + " missing block not replaced: " + replaced);
                default -> check(replaced == 0, role + " replaced blocks that exist: " + replaced);
            }
        }
        LogUtils.getLogger().info("Furnishing report: {}", report);
        check(withBeds >= 4, "too few workers got a bed: " + report);
        helper.succeed();
    }

    /** Each building is raised so the layer holding its street jigsaw sits at walking height, as CTOV intends. */
    @GameTest(template = "rpg_platform")
    public static void buildingsSitAtTheirStreetJigsaw(GameTestHelper helper) throws java.io.IOException {
        var manager = helper.getLevel().getServer().getResourceManager();
        var report = new StringBuilder();
        for (var role : StarterVillagePlan.Role.values()) {
            if (role == StarterVillagePlan.Role.PLAZA) continue;
            for (int variant = 0; variant < 3; variant++) {
                for (var definition : List.of(VillageTemplate.choose(role, variant), VillageTemplate.organic(role, variant))) {
                    if (!CTOV && definition.id().getNamespace().equals("ctov")) continue;
                    var file = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(definition.id().getNamespace(),
                            "structure/" + definition.id().getPath() + ".nbt");
                    net.minecraft.nbt.CompoundTag root;
                    try (var input = manager.getResource(file).orElseThrow().open()) {
                        root = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                    }
                    var palette = root.getList("palette", 10);
                    int jigsawY = -1;
                    for (var tag : root.getList("blocks", 10)) {
                        var block = (net.minecraft.nbt.CompoundTag) tag;
                        var state = palette.getCompound(block.getInt("state"));
                        var orientation = state.getCompound("Properties").getString("orientation");
                        if (state.getString("Name").equals("minecraft:jigsaw") && orientation.endsWith("_up")
                                && !orientation.startsWith("up") && block.getCompound("nbt").getString("pool").equals("minecraft:empty")) {
                            jigsawY = block.getList("pos", 3).getInt(1);
                        }
                    }
                    check(jigsawY >= 0, definition.id() + " has no street jigsaw");
                    int expected = 1 - jigsawY;
                    int actual = StarterSettlement.entranceRise(definition, role);
                    if (actual != expected) report.append(role).append(' ').append(definition.id()).append(" rise ")
                            .append(actual).append(" expected ").append(expected).append("; ");
                }
            }
        }
        check(report.isEmpty(), "buildings at the wrong height: " + report);
        helper.succeed();
    }

    /**
     * The Towns and Towers buildings of new villages: each template exists with the size recorded, its street jigsaw is
     * where the entrance is, the beds of homes are bed heads and each trade's station is the block its work needs.
     */
    @GameTest(template = "rpg_platform", timeoutTicks = 200)
    public static void townsAndTowersTemplatesMatch(GameTestHelper helper) {
        var level = helper.getLevel();
        var base = helper.absolutePos(BlockPos.ZERO).above(80);
        var report = new StringBuilder();
        int index = 0;
        for (var role : StarterVillagePlan.Role.values()) {
            for (var definition : VillageTemplate.organicOptions(role)) {
                var template = level.getStructureManager().get(definition.id());
                if (template.isEmpty()) {
                    report.append("missing ").append(definition.id()).append("; ");
                    continue;
                }
                var size = template.get().getSize();
                if (size.getX() != definition.width() || size.getZ() != definition.depth()) {
                    report.append(definition.id()).append(" size ").append(size.toShortString()).append("; ");
                    continue;
                }
                var origin = base.offset((index % 6) * 24, 0, (index / 6) * 24);
                index++;
                if (definition.processors() != null && level.registryAccess().registryOrThrow(
                        net.minecraft.core.registries.Registries.PROCESSOR_LIST).getOptional(definition.processors()).isEmpty()) {
                    report.append("missing processors ").append(definition.processors()).append("; ");
                }
                template.get().placeInWorld(level, origin, origin, SETTINGS, level.getRandom(), 2);
                var entrance = level.getBlockState(origin.offset(definition.entrance()));
                if (!entrance.is(net.minecraft.world.level.block.Blocks.JIGSAW)
                        || entrance.getValue(net.minecraft.world.level.block.JigsawBlock.ORIENTATION).front() != definition.front()) {
                    report.append(definition.id()).append(" entrance is ").append(entrance).append("; ");
                }
                var station = level.getBlockState(origin.offset(definition.assignment()));
                var expected = switch (role) {
                    case HOME -> net.minecraft.world.level.block.Blocks.RED_BED;
                    case FARM -> net.minecraft.world.level.block.Blocks.COMPOSTER;
                    case SMITHY -> net.minecraft.world.level.block.Blocks.SMITHING_TABLE;
                    case GUILD -> net.minecraft.world.level.block.Blocks.LECTERN;
                    case TOWN_HALL -> net.minecraft.world.level.block.Blocks.BREWING_STAND;
                    case MARKET -> net.minecraft.world.level.block.Blocks.CHEST;
                    case INN -> net.minecraft.world.level.block.Blocks.BARREL;
                    case BARRACKS -> net.minecraft.world.level.block.Blocks.BLAST_FURNACE;
                    case STOREHOUSE -> net.minecraft.world.level.block.Blocks.STONECUTTER;
                    case PLAZA -> net.minecraft.world.level.block.Blocks.BELL;
                };
                for (var bed : role == StarterVillagePlan.Role.HOME ? java.util.Arrays.asList(definition.assignment(), definition.secondBed())
                        : List.<BlockPos>of()) {
                    if (bed == null) continue;
                    var state = level.getBlockState(origin.offset(bed));
                    if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != net.minecraft.world.level.block.state.properties.BedPart.HEAD) {
                        report.append(definition.id()).append(" no bed head at ").append(bed.toShortString()).append("; ");
                    }
                }
                if (role != StarterVillagePlan.Role.HOME && !station.is(expected)) {
                    report.append(definition.id()).append(" station is ").append(station.getBlock()).append("; ");
                }
            }
        }
        check(report.isEmpty(), "Towns and Towers templates: " + report);
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
