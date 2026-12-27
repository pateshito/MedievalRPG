package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.util.Map;

/** The lamps, wells and gardens of the human villages, with the mod that brings them and without it. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class VillageDecorTests {
    /** Width and depth, as {@link OrganicVillagePlan} reserves them. */
    private static final Map<String, int[]> PIECES = Map.of("lamp_1", new int[]{1, 2}, "lamp_2", new int[]{2, 2}, "lamp_3", new int[]{2, 2},
            "lamp_4", new int[]{3, 2}, "lamp_5", new int[]{3, 3}, "well", new int[]{4, 4}, "fountain", new int[]{5, 5},
            "bench", new int[]{4, 2}, "flowerbed", new int[]{4, 5}, "campfire_2", new int[]{4, 3});

    private VillageDecorTests() {}

    /** Every piece can be built by the mod alone, stays in the room kept for it however it is turned, and nearly all give light. */
    @GameTest(template = "rpg_platform")
    public static void ownPiecesFitWhereTheyGo(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = helper.absolutePos(new BlockPos(7, 5, 7));
        PIECES.forEach((name, size) -> {
            for (var rotation : Rotation.values()) {
                for (var at : BlockPos.betweenClosed(middle.offset(-6, -3, -6), middle.offset(6, 5, 6))) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
                check(VillageDecor.place(level, name, middle, rotation, 2), "it does not know how to build " + name);
                var far = new BlockPos(size[0] - 1, 0, size[1] - 1).rotate(rotation);
                int blocks = 0, lights = 0;
                for (var at : BlockPos.betweenClosed(middle.offset(-6, -3, -6), middle.offset(6, 5, 6))) {
                    var state = level.getBlockState(at);
                    if (state.isAir()) continue;
                    int x = at.getX() - middle.getX(), z = at.getZ() - middle.getZ();
                    check(x >= Math.min(0, far.getX()) && x <= Math.max(0, far.getX()) && z >= Math.min(0, far.getZ()) && z <= Math.max(0, far.getZ()), name + " sticks out turned " + rotation);
                    blocks++;
                    if (state.getLightEmission(level, at) > 10) lights++;
                }
                check(blocks >= 3 && lights > 0, name + " is dark or empty: " + blocks + " " + lights);
            }
        });
        check(!VillageDecor.place(level, "nothing", middle, Rotation.NONE, 2), "it builds what does not exist");
        for (var at : BlockPos.betweenClosed(middle.offset(-6, -3, -6), middle.offset(6, 5, 6))) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        helper.succeed();
    }

    /** When CTOV is installed its pieces have the size they are expected to have, so they are the ones used. */
    @GameTest(template = "rpg_platform")
    public static void piecesOfTheOtherModAreUsedWhenThere(GameTestHelper helper) {
        boolean installed = ModList.get().isLoaded("ctov");
        PIECES.forEach((name, size) -> {
            var template = helper.getLevel().getStructureManager().get(ResourceLocation.fromNamespaceAndPath("ctov", "village/taiga/deco/" + name));
            check(template.isPresent() == installed, name + " is there without its mod, or missing with it");
            template.ifPresent(piece -> check(piece.getSize().getX() == size[0] && piece.getSize().getZ() == size[1], name + " has another size: " + piece.getSize()));
        });
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
