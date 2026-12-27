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

    // An unload whose chunk was asked for again must not queue itself for ever: closing the world would never end.
    @GameTest(template = PLATFORM)
    public static void staleUnloadsAreDropped(GameTestHelper helper) throws ReflectiveOperationException {
        var map = helper.getLevel().getChunkSource().chunkMap;
        long pos = new net.minecraft.world.level.ChunkPos(helper.absolutePos(BlockPos.ZERO)).toLong();
        var holder = (net.minecraft.server.level.ChunkHolder) ((Map<?, ?>) field(map, "updatingChunkMap")).get(pos);
        var queue = (java.util.Queue<?>) field(map, "unloadQueue");
        var schedule = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("scheduleUnload", long.class, net.minecraft.server.level.ChunkHolder.class);
        schedule.setAccessible(true);
        check(holder.getSaveSyncFuture().isDone(), "The chunk of the test is still loading");
        int before = queue.size();
        schedule.invoke(map, pos, holder);
        check(queue.size() == before, "The unload of a chunk in use was queued");
        helper.succeed();
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        var field = net.minecraft.server.level.ChunkMap.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    // Every item of the mod is in its own creative tab, and none in the vanilla ones.
    @GameTest(template = PLATFORM)
    public static void creativeTabHasEverything(GameTestHelper helper) {
        var level = helper.getLevel();
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        var tab = rpg.medievalrpg.registry.ModCreativeTab.TAB.get();
        var hidden = java.util.Set.of("example_block", "example_item", "errand_parcel", "lost_keepsake", "plague_flask", "building_plan",
                "royal_crown", "royal_cuirass", "royal_leggings", "royal_boots", "backpack", "leg_pockets");
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(Medievalrpg.MODID)) continue;
            check(tab.contains(new ItemStack(item)) != hidden.contains(id.getPath()), id + " is wrongly in or out of the creative tab");
            for (var other : net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB) {
                if (other == tab || other.getType() != net.minecraft.world.item.CreativeModeTab.Type.CATEGORY) continue;
                check(!other.contains(new ItemStack(item)), id + " is also in the tab " + other.getDisplayName().getString());
            }
        }
        for (var weapon : rpg.medievalrpg.stronghold.BossWeapon.values()) {
            check(tab.contains(weapon.stack(level.registryAccess())), weapon + " is not in the creative tab");
        }
        helper.succeed();
    }

    // The named weapons of the creative tab are the ones the captains and the warlord drop.
    @GameTest(template = PLATFORM)
    public static void bossWeaponsMatchTheirLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "rpg-boss-weapons");
        for (var weapon : rpg.medievalrpg.stronghold.BossWeapon.values()) {
            var expected = weapon.stack(level.registryAccess());
            var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.LOOT_TABLE,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, weapon.lootTable())));
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, player)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, player.position())
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ATTACKING_ENTITY, player)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.LAST_DAMAGE_PLAYER, player)
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
            boolean dropped = false;
            // A captain drops it half of the time.
            for (long seed = 0; seed < 200 && !dropped; seed++) {
                dropped = table.getRandomItems(params, seed).stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, expected));
            }
            check(dropped, weapon + " differs from what " + weapon.lootTable() + " drops");
        }
        helper.succeed();
    }

    // Profession perks grow with rank, need the profession learned, and learned activities give double general XP.
    /** A mastery needs no master: it makes the blows of its weapon stronger, and only of its weapon. */
    private static void weaponMasteries(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player) {
        player.setData(ModAttachments.TRAINING_XP, Map.of(TrainingTrack.SWORDS, 2_000, TrainingTrack.BOWS, 1_000));
        check(ProfessionPerks.strength(player, TrainingTrack.SWORDS) == 1 && ProfessionPerks.strength(player, TrainingTrack.AXES) == 0,
                "a weapon mastery has no strength of its own");
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        check(Math.abs(struck(zombie, player.damageSources().playerAttack(player)) - 11.5) < 1e-3, "a master of the sword should deal 15 % more");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        check(struck(zombie, player.damageSources().playerAttack(player)) == 10, "the mastery of the sword worked with an axe");
        var arrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
        check(Math.abs(struck(zombie, player.damageSources().arrow(arrow, player)) - 10.75) < 1e-3, "half a mastery of the bow should deal 7.5 % more");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static float struck(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource source) {
        var event = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(victim,
                new net.neoforged.neoforge.common.damagesource.DamageContainer(source, 10));
        ProfessionPerks.onIncomingDamage(event);
        return event.getAmount();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void professionPerksScaleWithRank(GameTestHelper helper) {
        var player = player(helper, "rpg-perks");
        player.setData(ModAttachments.LEARNED_PROFESSIONS, List.of(TrainingTrack.MINING, TrainingTrack.TRADING));
        player.setData(ModAttachments.TRAINING_XP, Map.of(TrainingTrack.MINING, 2_000, TrainingTrack.TRADING, 1_000,
                TrainingTrack.SMITHING, 2_000));
        check(ProfessionPerks.strength(player, TrainingTrack.MINING) == 1, "rank 20 mining should be full strength");
        check(ProfessionPerks.strength(player, TrainingTrack.TRADING) == 0.5, "rank 10 trading should be half strength");
        check(ProfessionPerks.strength(player, TrainingTrack.SMITHING) == 0, "an unlearned profession gave perks");
        weaponMasteries(helper, player);
        player.setData(ModAttachments.TRAINING_XP, Map.of(TrainingTrack.MINING, 2_000, TrainingTrack.TRADING, 1_000,
                TrainingTrack.SMITHING, 2_000));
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
