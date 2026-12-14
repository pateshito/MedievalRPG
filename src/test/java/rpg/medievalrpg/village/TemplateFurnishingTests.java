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
    private TemplateFurnishingTests() {}

    @GameTest(template = "rpg_platform", timeoutTicks = 400)
    public static void serviceBuildingsAreFurnished(GameTestHelper helper) {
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
            template.get().placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), 2);
            int replaced = TemplateFurnishing.replaceMissingBlocks(level, definition.id(), origin::offset);
            var plot = new StarterVillagePlan.Plot(role, origin.getX(), origin.getZ(), definition.width(), definition.depth(),
                    Rotation.NONE, definition);
            var bed = role == StarterVillagePlan.Role.BARRACKS ? null : TemplateFurnishing.workerBed(level, plot,
                    origin.offset(definition.entrance()), origin.offset(definition.assignment()), taken);
            if (bed != null) {
                taken.add(bed);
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
        var manor = VillageTemplate.organic(StarterVillagePlan.Role.HOME, 0);
        check(manor.id().getPath().endsWith("house/big_2"), "new villages should use the manor house");
        var manorOrigin = base.above(roles.size() * 22);
        level.getStructureManager().get(manor.id()).orElseThrow()
                .placeInWorld(level, manorOrigin, manorOrigin, new StructurePlaceSettings(), level.getRandom(), 2);
        for (var bed : List.of(manor.assignment(), manor.secondBed())) {
            var state = level.getBlockState(manorOrigin.offset(bed));
            check(state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD,
                    "the manor has no bed head at " + bed.toShortString());
        }
        LogUtils.getLogger().info("Furnishing report: {}", report);
        check(withBeds >= 5, "too few workers got a bed: " + report);
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
