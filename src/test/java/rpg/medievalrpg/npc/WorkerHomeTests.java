package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.village.ShopSigns;
import rpg.medievalrpg.village.StarterVillagePlan;

import java.util.Optional;

/** Workers stay inside their building's plot, and each shop is marked by a sign and a banner. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class WorkerHomeTests {
    private static final String PLATFORM = "rpg_platform";

    private WorkerHomeTests() {}

    @GameTest(template = PLATFORM)
    public static void workersStayInsideTheirPlot(GameTestHelper helper) {
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)), MobSpawnType.COMMAND);
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Hugo", ResourceLocation.parse("medievalrpg:human"), "curious", false, 40, Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Smith", true, Long.MAX_VALUE);
        resident.role = "smithy";
        resident.work = helper.absolutePos(new BlockPos(4, 2, 4));
        var corner = helper.absolutePos(new BlockPos(2, 2, 2));
        resident.workArea = new int[]{corner.getX(), corner.getZ(), corner.getX() + 4, corner.getZ() + 4};
        var brain = villager.getBrain();

        var outside = helper.absolutePos(new BlockPos(8, 2, 8));
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(outside, 0.5F, 1));
        check(NpcWork.confine(resident, villager), "a walk out of the plot was not cancelled");
        check(brain.getMemory(MemoryModuleType.WALK_TARGET).isEmpty(), "the worker still walks out of its plot");

        var inside = helper.absolutePos(new BlockPos(5, 2, 5));
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(inside, 0.5F, 1));
        check(!NpcWork.confine(resident, villager), "a walk inside the plot was cancelled");

        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.teleportTo(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5);
        NpcWork.confine(resident, villager);
        check(brain.getMemory(MemoryModuleType.WALK_TARGET)
                        .filter(walk -> walk.getTarget().currentBlockPosition().equals(resident.work)).isPresent(),
                "a worker outside its plot was not sent back to its station");

        var guard = new NpcPopulation.Resident(villager.getUUID(), identity, "Guard", true, Long.MAX_VALUE);
        guard.role = "barracks";
        guard.work = resident.work;
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(outside, 0.5F, 1));
        check(!NpcWork.confine(guard, villager), "a patrolling guard was confined");

        var saved = new NpcPopulation();
        saved.add(resident);
        var tag = saved.save(new CompoundTag(), helper.getLevel().registryAccess());
        var row = tag.getList("residents", 10).getCompound(0);
        check(row.getIntArray("work_area").length == 4, "the work area was not saved");
        villager.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void shopsHaveSignAndBanner(GameTestHelper helper) {
        var entrance = helper.absolutePos(new BlockPos(4, 2, 2));
        int ground = entrance.getY();
        check(ShopSigns.place(helper.getLevel(), StarterVillagePlan.Role.INN, entrance, Direction.SOUTH, 3, ground),
                "nothing was placed");
        var side = Direction.SOUTH.getClockWise();
        var step = entrance.relative(Direction.SOUTH);
        var sign = helper.getLevel().getBlockEntity(step.relative(side, -2));
        check(sign instanceof SignBlockEntity, "the sign is missing");
        var text = ((SignBlockEntity) sign).getFrontText();
        check(text.getMessage(1, false).getString().equals("sign.medievalrpg.inn")
                        || text.getMessage(1, false).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents,
                "the sign does not name the tavern");
        check(text.hasGlowingText() && ((SignBlockEntity) sign).isWaxed(), "the sign should glow and be waxed");
        var banner = helper.getLevel().getBlockEntity(step.relative(side, 2));
        check(banner instanceof BannerBlockEntity, "the banner is missing");
        check(((BannerBlockEntity) banner).getPatterns().layers().size() == 2, "the banner has no emblem");
        check(!ShopSigns.place(helper.getLevel(), StarterVillagePlan.Role.HOME, entrance.east(), Direction.SOUTH, 3, ground),
                "a home was marked as a shop");
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
