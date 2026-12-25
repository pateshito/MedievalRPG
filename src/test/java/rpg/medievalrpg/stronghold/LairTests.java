package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.DragonKind;

import java.util.ArrayDeque;
import java.util.HashSet;

/** The lairs of the dragons, as they are drawn. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class LairTests {
    private LairTests() {}

    /** Whatever the seed, there is one dragon with room to fly, a hoard that can be opened, and a way in on foot. */
    @GameTest(template = "rpg_platform")
    public static void everyLairIsWhole(GameTestHelper helper) {
        for (var kind : DragonKind.values()) for (long seed = 0; seed < 24; seed++) {
            String name = LairPlans.PREFIX + kind.getSerializedName() + ":" + seed;
            var b = StrongholdPlans.draw(new StrongholdPlans.Key(LairPlans.PREFIX + kind.getSerializedName(), seed));
            check(b.nests.size() == 1 && b.nests.getFirst().kind() == kind, name + " has " + b.nests.size() + " nests");
            for (int x = -6; x <= 6; x++) for (int z = -10; z <= 5; z++) for (int y = 1; y < 40; y++) check(b.open(x, y, z), name + " is closed over the nest at " + x + " " + y + " " + z + ": " + b.get(x, y, z));
            for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15; z++) if (Math.hypot(x, z) <= 15) for (int y = 16; y < 40; y++) check(b.open(x, y, z), name + " has no room to fly");
            check(b.chests.size() == 4, name + " has " + b.chests.size() + " chests");
            for (var chest : b.chests) {
                var at = chest.at();
                check(b.turned(at.getX(), at.getY(), at.getZ()).is(Blocks.CHEST), name + " has a chest covered");
                var over = b.turned(at.getX(), at.getY() + 1, at.getZ());
                check(over == null || over.isAir(), name + " has a chest that does not open");
            }
            var seen = new HashSet<BlockPos>();
            var next = new ArrayDeque<BlockPos>();
            next.add(new BlockPos(0, 1, LairPlans.PAD));
            check(b.open(0, 1, LairPlans.PAD), name + " has its way in shut");
            while (!next.isEmpty()) {
                var pos = next.poll();
                if (!seen.add(pos)) continue;
                for (var way : Direction.Plane.HORIZONTAL) for (int up = 1; up >= -2; up--) {
                    var to = pos.relative(way).above(up);
                    if (Math.max(Math.abs(to.getX()), Math.abs(to.getZ())) > LairPlans.PAD || to.getY() < 1 || !b.open(to.getX(), to.getY(), to.getZ()) || !b.open(to.getX(), to.getY() + 1, to.getZ())) continue;
                    var under = b.get(to.getX(), to.getY() - 1, to.getZ());
                    if (under == null || under.isAir() || under.is(Blocks.LAVA)) continue;
                    next.add(to);
                    break;
                }
            }
            check(seen.contains(new BlockPos(0, 1, -4)), name + " cannot be walked into");
            int gold = 0;
            for (int x = -LairPlans.PAD; x <= LairPlans.PAD; x++) for (int z = -LairPlans.PAD; z <= LairPlans.PAD; z++) for (int y = 0; y < 12; y++) {
                var state = b.get(x, y, z);
                if (state != null && (state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.RAW_GOLD_BLOCK))) gold++;
            }
            check(gold >= 12 && gold <= 70, name + " has " + gold + " blocks of gold");
        }
        var registries = helper.getLevel().registryAccess();
        var sets = registries.registryOrThrow(Registries.STRUCTURE_SET);
        StructureSet lairs = sets.get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "lairs"));
        check(lairs != null && lairs.structures().size() == 4, "the lairs are not in the world");
        for (var one : lairs.structures()) check(one.structure().value().biomes().size() > 0, one + " has nowhere to stand");
        for (var kind : DragonKind.values()) for (var path : new String[]{"chests/stronghold/lair/hoard", "chests/stronghold/lair/hoard_" + kind.getSerializedName(), "entities/wild_" + kind.id(), "entities/" + kind.id(), "blocks/" + kind.id() + "_egg", "gifts/dragon", "siege/dragon"}) {
            var table = helper.getLevel().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path)));
            check(table != LootTable.EMPTY, "there is no " + path);
        }
        helper.succeed();
    }

    /** Nothing this mod adds makes the game warn that a world is experimental. */
    @GameTest(template = "rpg_platform")
    public static void noWorldIsExperimental(GameTestHelper helper) {
        var stirred = helper.getLevel().registryAccess().registries().filter(entry -> entry.value().registryLifecycle() != com.mojang.serialization.Lifecycle.stable()).map(entry -> entry.key().location().toString()).toList();
        check(stirred.isEmpty(), "these make a world experimental: " + stirred);
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
