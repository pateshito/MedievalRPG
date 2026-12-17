package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.training.ProfessionPerks;
import rpg.medievalrpg.player.training.TrainingTrack;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Systems added without new art: profession perks, new errands, guards, village life, caravans and themed guilds. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ContentTests {
    static final String PLATFORM = "rpg_platform";

    private ContentTests() {}

    static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        return player;
    }

    // Profession perks grow with rank, need the profession learned, and learned activities give double general XP.
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void professionPerksScaleWithRank(GameTestHelper helper) {
        var player = player(helper, "rpg-perks");
        player.setData(ModAttachments.LEARNED_PROFESSIONS, List.of(TrainingTrack.MINING, TrainingTrack.TRADING));
        player.setData(ModAttachments.TRAINING_XP, Map.of(TrainingTrack.MINING, 2_000, TrainingTrack.TRADING, 1_000,
                TrainingTrack.SMITHING, 2_000));
        check(ProfessionPerks.strength(player, TrainingTrack.MINING) == 1, "rank 20 mining should be full strength");
        check(ProfessionPerks.strength(player, TrainingTrack.TRADING) == 0.5, "rank 10 trading should be half strength");
        check(ProfessionPerks.strength(player, TrainingTrack.SMITHING) == 0, "an unlearned profession gave perks");
        check(Math.abs(ProfessionPerks.tradeBonus(player) - 0.05) < 1e-9, "trading bonus should be 5 %");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        ProfessionPerks.refreshSpeed(player);
        check(Math.abs(player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) - 1.4) < 1e-6,
                "a full-rank miner should break 40 % faster with a pickaxe");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
        ProfessionPerks.refreshSpeed(player);
        check(player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) == 1, "the mining speed stayed without a pickaxe");

        var xp = Medievalrpg.xpRewards();
        check(xp.professional(player, TrainingTrack.MINING, 3) == 6, "ores of a learned profession should give double XP");
        check(xp.professional(player, TrainingTrack.FARMING, 3) == 3, "an unlearned profession doubled XP");

        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        ProfessionPerks.improveCraftResult(player, pickaxe);
        check(pickaxe.getMaxDamage() == 250, "an unlearned smith got durability");
        player.setData(ModAttachments.LEARNED_PROFESSIONS, List.of(TrainingTrack.SMITHING, TrainingTrack.FARMING));
        ProfessionPerks.improveCraftResult(player, pickaxe);
        ProfessionPerks.improveCraftResult(player, pickaxe);
        check(pickaxe.getMaxDamage() == 325, "a full-rank smith should craft with 30 % more durability, got "
                + pickaxe.getMaxDamage());
        // The same through a real crafting table: the result slot already shows the extra durability.
        var menu = new net.minecraft.world.inventory.CraftingMenu(1, player.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(new BlockPos(1, 2, 1))));
        for (int slot : new int[]{1, 2, 3}) menu.getSlot(slot).set(new ItemStack(Items.IRON_INGOT));
        for (int slot : new int[]{5, 8}) menu.getSlot(slot).set(new ItemStack(Items.STICK));
        var crafted = menu.getSlot(0).getItem();
        check(crafted.is(Items.IRON_PICKAXE) && crafted.getMaxDamage() == 325,
                "the crafting table did not apply the smith's durability: " + crafted + " " + crafted.getMaxDamage());

        // Farming at rank 20: a quarter of the drops of a mature crop come twice. Thirty harvests make no copies
        // only with a vanishing probability.
        player.setData(ModAttachments.TRAINING_XP, Map.of(TrainingTrack.FARMING, 2_000));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var soil = new BlockPos(2, 1, 2);
        var crop = soil.above();
        helper.setBlock(soil, Blocks.FARMLAND);
        for (int i = 0; i < 30; i++) {
            helper.setBlock(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
            player.gameMode.destroyBlock(helper.absolutePos(crop));
        }
        var area = new AABB(helper.absolutePos(crop)).inflate(3);
        int wheat = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
                .filter(item -> item.getItem().is(Items.WHEAT)).mapToInt(item -> item.getItem().getCount()).sum();
        check(wheat > 30, "a full-rank farmer got no extra wheat in 30 harvests (" + wheat + ")");

        TestPlayers.leave(player);
        helper.succeed();
    }
}
