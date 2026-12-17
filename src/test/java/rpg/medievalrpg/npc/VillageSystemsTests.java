package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.registry.ModItems;

import java.util.Optional;
import java.util.UUID;

/** Guards, crimes and village life added without new art. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class VillageSystemsTests {
    static final String PLATFORM = "rpg_platform";

    private VillageSystemsTests() {}

    // Hurting a resident twice makes the player wanted: the guards target the player, residents shelter at home, no
    // shop trades, and surrendering to a guard with enough money clears it. Village blocks are protected; the
    // player's own are not.
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void crimesAlertGuardsAndFinesClearThem(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 1, 4));
        var guard = resident(helper, new BlockPos(1, 2, 1), "barracks", village);
        var guardResident = NpcPopulation.get(level).residents.get(guard.getUUID());
        guardResident.work = guard.blockPosition();
        var neighbour = resident(helper, new BlockPos(7, 2, 7), "home", village);
        var neighbourResident = NpcPopulation.get(level).residents.get(neighbour.getUUID());
        neighbourResident.home = helper.absolutePos(new BlockPos(1, 2, 7));
        var player = player(helper, "rpg-outlaw");

        neighbour.hurt(player.damageSources().playerAttack(player), 1);
        check(NpcLaw.notoriety(level, village, player.getUUID()) == NpcLaw.ASSAULT, "one hit did not count as assault");
        check(!NpcLaw.wanted(level, village, player), "one hit made the player wanted");
        neighbour.invulnerableTime = 0;
        neighbour.hurt(player.damageSources().playerAttack(player), 1);
        check(NpcLaw.wanted(level, village, player), "two hits did not make the player wanted");
        check(NpcGuards.alertTarget(level, village) == player, "the crime did not alert the guards");
        check(NpcGuards.threat(level, guard, guardResident) == player, "the guard does not go for the wanted player");
        check(NpcLife.takeShelter(level, neighbourResident, neighbour), "the neighbour does not shelter during the alert");
        check(neighbour.getBrain().getMemory(MemoryModuleType.WALK_TARGET)
                .filter(target -> target.getTarget().currentBlockPosition().equals(neighbourResident.home)).isPresent(),
                "the neighbour does not run home");
        check(!NpcLife.takeShelter(level, guardResident, guard), "the guard sheltered instead of fighting");

        check(NpcLaw.surrender(level, player, village) && NpcLaw.wanted(level, village, player),
                "surrendering without money cleared the record");
        long fine = NpcLaw.fine(NpcLaw.notoriety(level, village, player.getUUID()));
        player.getInventory().add(new ItemStack(ModItems.coin(Currency.SILVER), (int) (fine / 100 + 1)));
        check(NpcLaw.surrender(level, player, village), "the player could not surrender");
        check(NpcLaw.notoriety(level, village, player.getUUID()) == 0 && !NpcLaw.wanted(level, village, player),
                "paying the fine did not clear the record");
        check(!NpcGuards.alerted(level, village), "the alert outlived the fine");

        // Breaking a chest the village placed is vandalism; one the player placed is not.
        var chest = new BlockPos(5, 2, 1);
        helper.setBlock(chest, Blocks.CHEST);
        player.gameMode.destroyBlock(helper.absolutePos(chest));
        check(NpcLaw.notoriety(level, village, player.getUUID()) == NpcLaw.VANDALISM, "breaking a village chest was no crime");
        var own = helper.absolutePos(new BlockPos(5, 2, 3));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHEST));
        var hit = new BlockHitResult(Vec3.atCenterOf(own.below()), Direction.UP, own.below(), false);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        check(level.getBlockState(own).is(Blocks.CHEST), "the player's chest was not placed");
        player.gameMode.destroyBlock(own);
        check(NpcLaw.notoriety(level, village, player.getUUID()) == NpcLaw.VANDALISM, "breaking the player's own chest was a crime");

        TestPlayers.leave(player);
        helper.succeed();
    }

    static Villager resident(GameTestHelper helper, BlockPos pos, String role, BlockPos village) {
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(pos), MobSpawnType.COMMAND);
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Odo", ResourceLocation.parse("medievalrpg:human"), "cheerful", false, 40,
                Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Hill", true, Long.MAX_VALUE);
        resident.role = role;
        resident.village = village;
        NpcPopulation.get(helper.getLevel()).add(resident);
        villager.getPersistentData().putString(NpcLife.ROLE, role);
        return villager;
    }

    static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 3);
        return player;
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
