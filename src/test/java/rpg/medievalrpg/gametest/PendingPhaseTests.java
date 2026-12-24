package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.accessory.Accessories;
import rpg.medievalrpg.item.CoinPouchItem;
import rpg.medievalrpg.networking.PouchPackets;
import rpg.medievalrpg.networking.RebirthPackets;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.RacialScale;
import rpg.medievalrpg.player.progression.ProgressionState;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.training.TrainingTrack;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModComponents;

import java.util.Map;
import java.util.UUID;

/**
 * In-world checks for the phase 3–6 items that were still waiting for verification in PROGRESS.md.
 * Players join through the real {@code PlayerList} so login, save, reconnect and respawn follow Minecraft's paths.
 */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class PendingPhaseTests {
    private static ServerPlayer join(GameTestHelper helper, GameProfile profile) {
        return TestPlayers.join(helper, profile);
    }

    private static void leave(ServerPlayer player) {
        TestPlayers.leave(player);
    }

    private static void moveTo(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
        TestPlayers.moveTo(helper, player, x, y, z);
    }

    private static final String PLATFORM = "rpg_platform";

    private PendingPhaseTests() {}

    // Phase 3: racial scale after creation, reconnect and respawn: the shortest and the tallest dwarf, who need two blocks
    // of headroom, and a goblin, who stands upright in a 1 × 1 tunnel.
    @GameTest(template = PLATFORM)
    public static void racialScaleSurvivesReconnectAndRespawn(GameTestHelper helper) {
        // The template floor is at relative Y 1. 1 × 1 tunnel along Z with a ceiling one block above the floor.
        for (int z = 2; z <= 6; z++) {
            helper.setBlock(new BlockPos(3, 2, z), Blocks.STONE);
            helper.setBlock(new BlockPos(5, 2, z), Blocks.STONE);
            helper.setBlock(new BlockPos(4, 3, z), Blocks.STONE);
        }
        sized(helper, "dwarf", 0, 1.2 / 1.8, false);
        sized(helper, "dwarf", 4, 1.5 / 1.8, false);
        sized(helper, "goblin", 4, 0.54, true);
        helper.succeed();
    }

    private static void sized(GameTestHelper helper, String race, int height, double scale, boolean tunnel) {
        var server = helper.getLevel().getServer();
        var level = helper.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "rpg-" + race + height);
        var player = join(helper, profile);
        moveTo(helper, player, 7, 2, 4);
        become(player, race, height);
        Medievalrpg.progression().restore(player);
        Medievalrpg.progression().applyCharacterAttributes(player);
        checkScale(player, scale, "of a " + race + " after creation");

        moveTo(helper, player, 4, 2, 4);
        check(level.noCollision(player, player.getBoundingBox()) == tunnel, "wrong fit of a " + race + " in a 1 × 1 tunnel");
        var human = EntityDimensions.scalable(0.6F, 1.8F).makeBoundingBox(player.position());
        check(!level.noCollision(player, human), "a vanilla-sized human should not fit in the tunnel");
        moveTo(helper, player, 7, 2, 4);

        leave(player);
        var reconnected = join(helper, profile);
        check(reconnected.getData(ModAttachments.PLAYER_PROFILE).character().isPresent(), "the character was lost on reconnect");
        checkScale(reconnected, scale, "after reconnecting");
        var respawned = server.getPlayerList().respawn(reconnected, false, Entity.RemovalReason.KILLED);
        checkScale(respawned, scale, "after respawning");
        leave(respawned);
    }

    // Dwarf villagers measure from 1.2 to 1.5 blocks, not all the same, also those saved when they were under a block tall.
    @GameTest(template = PLATFORM)
    public static void dwarfVillagersAreBetweenTheirHeights(GameTestHelper helper) {
        var level = helper.getLevel();
        var heights = new java.util.TreeSet<Integer>();
        for (int i = 0; i < 40; i++) {
            var dwarf = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
            dwarf.setUUID(new UUID(0x5EED, i)); // Their looks come from it: always the same forty.
            dwarf.setData(ModAttachments.NPC_IDENTITY, java.util.Optional.of(new rpg.medievalrpg.npc.NpcIdentity("Test",
                    ResourceLocation.parse("medievalrpg:dwarf"), "reserved", i % 2 == 0, 40, java.util.Optional.empty())));
            var scale = dwarf.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
            scale.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                    ResourceLocation.parse("medievalrpg:npc_racial_scale"), -0.5,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            dwarf.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4))));
            level.addFreshEntity(dwarf);
            double tall = dwarf.getBbHeight();
            check(tall > 1.199 && tall < 1.501, "a dwarf villager is " + tall + " blocks tall");
            heights.add((int) Math.round(tall * 1000));
            dwarf.discard();
        }
        check(heights.size() == 5, "dwarf villagers only have the heights " + heights);
        helper.succeed();
    }

    // A giant whose spawn has a low ceiling over the whole search box finds room on the open surface nearby.
    @GameTest(template = PLATFORM)
    public static void giantFindsRoomBesideLowCeiling(GameTestHelper helper) {
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-giant"));
        // Two blocks of headroom over the whole platform; iron bars on top so nobody can stand on the roof either.
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 5, z), Blocks.IRON_BARS);
            }
        }
        moveTo(helper, player, 4, 2, 4);
        check(RacialScale.applyAtSpawn(player, 1.6), "the giant found no room near a low ceiling");
        checkScale(player, 1.6, "beside the low ceiling");
        var roof = helper.absolutePos(BlockPos.ZERO);
        check(player.getBlockX() < roof.getX() || player.getBlockX() > roof.getX() + 8
                || player.getBlockZ() < roof.getZ() || player.getBlockZ() > roof.getZ() + 8
                // A tall building of a neighbouring test may reach over the platform; its top is open ground as well.
                || player.getBlockY() > roof.getY() + 6, "the giant stayed under the roof, " + player.position().subtract(roof.getCenter()) + " from its corner");
        leave(player);
        helper.succeed();
    }

    // Phase 4: cancel keeps everything, a stale or swapped offer is rejected, confirmation consumes exactly one scroll.
    @GameTest(template = PLATFORM)
    public static void rebirthScrollCancelSwapAndSingleUse(GameTestHelper helper) {
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-rebirth"));
        moveTo(helper, player, 4, 2, 4);
        var progression = Medievalrpg.progression();
        check(progression.awardXp(player, 100), "XP was not awarded");
        var before = state(player);
        check(before.availablePoints() >= 3, "not enough points to invest: " + before.availablePoints());
        progression.assign(player, before.revision(), Map.of(RpgAttribute.VITALITY, 3));
        var invested = state(player);
        check(invested.pointsIn(RpgAttribute.VITALITY) == 3, "the investment was not applied");

        var scrollItem = item("medievalrpg:scroll_of_rebirth");
        var scroll = new ItemStack(scrollItem, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, scroll);

        scroll.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        var cancelled = offerToken(RebirthPackets.class, player);
        check(cancelled != null, "using the scroll did not open an offer");
        RebirthPackets.decide(player, new RebirthPackets.Decision(cancelled, false), progression);
        check(scroll.getCount() == 2 && state(player).pointsIn(RpgAttribute.VITALITY) == 3, "cancel changed the scroll or the points");
        RebirthPackets.decide(player, new RebirthPackets.Decision(cancelled, true), progression);
        check(scroll.getCount() == 2 && state(player).pointsIn(RpgAttribute.VITALITY) == 3, "a cancelled offer was accepted later");

        scroll.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        var swappedToken = offerToken(RebirthPackets.class, player);
        var other = new ItemStack(scrollItem, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, other);
        RebirthPackets.decide(player, new RebirthPackets.Decision(swappedToken, true), progression);
        check(other.getCount() == 2 && scroll.getCount() == 2, "a scroll was consumed after swapping the held item");
        check(state(player).pointsIn(RpgAttribute.VITALITY) == 3, "points were refunded after swapping the held item");

        player.setItemInHand(InteractionHand.MAIN_HAND, scroll);
        scroll.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        var confirmed = offerToken(RebirthPackets.class, player);
        RebirthPackets.decide(player, new RebirthPackets.Decision(confirmed, true), progression);
        var refunded = state(player);
        check(scroll.getCount() == 1, "confirmation should consume exactly one scroll, left " + scroll.getCount());
        check(refunded.invested().isEmpty() && refunded.availablePoints() == refunded.earnedPoints(), "points were not refunded");
        check(refunded.level() == invested.level() && refunded.xp() == invested.xp(), "level or XP changed on rebirth");

        RebirthPackets.decide(player, new RebirthPackets.Decision(confirmed, true), progression);
        check(scroll.getCount() == 1, "a repeated confirmation consumed another scroll");
        scroll.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        check(offerToken(RebirthPackets.class, player) == null, "an offer opened with nothing invested");
        leave(player);
        helper.succeed();
    }

    // Phase 5: deposit, withdrawal, the Curios belt slot, moving pouches out of the old slot and persistence.
    @GameTest(template = PLATFORM)
    public static void coinPouchFlowsAndPersistence(GameTestHelper helper) {
        var profile = new GameProfile(UUID.randomUUID(), "rpg-pouch");
        var player = join(helper, profile);
        moveTo(helper, player, 4, 2, 4);
        var menu = player.inventoryMenu;

        var pouchItem = item("medievalrpg:coin_pouch");
        var silver = item("medievalrpg:silver_coin");
        var gold = item("medievalrpg:gold_coin");
        var copper = item("medievalrpg:copper_coin");
        player.getInventory().setItem(9, new ItemStack(pouchItem));

        menu.setCarried(new ItemStack(silver, 30));
        menu.clicked(9, 1, ClickType.PICKUP, player);
        check(balance(player.getInventory().getItem(9)) == 3_000 && menu.getCarried().isEmpty(), "silver deposit failed");
        menu.setCarried(new ItemStack(gold, 2));
        menu.clicked(9, 1, ClickType.PICKUP, player);
        check(balance(player.getInventory().getItem(9)) == 23_000, "gold deposit failed");
        menu.clicked(9, 1, ClickType.PICKUP, player);
        check(menu.getCarried().is(gold) && menu.getCarried().getCount() == 2, "right-click withdrawal did not return the gold");
        check(balance(player.getInventory().getItem(9)) == 3_000, "right-click withdrawal did not debit the pouch");
        menu.clicked(9, 1, ClickType.PICKUP, player);
        check(balance(player.getInventory().getItem(9)) == 23_000 && menu.getCarried().isEmpty(), "re-deposit failed");

        check(Accessories.equip(player, Accessories.BELT, player.getInventory().removeItemNoUpdate(9)),
                "the player has no Curios belt slot");
        check(balance(Accessories.pouch(player)) == 23_000, "the worn pouch lost its balance");

        PouchPackets.open(player);
        PouchPackets.withdraw(player, new PouchPackets.Withdraw(offerToken(PouchPackets.class, player), "silver", 5));
        check(player.getInventory().countItem(silver) == 5, "withdrawing 5 silver gave " + player.getInventory().countItem(silver));
        check(balance(Accessories.pouch(player)) == 22_500, "the withdrawal debited the wrong amount");

        PouchPackets.open(player);
        PouchPackets.withdraw(player, new PouchPackets.Withdraw(offerToken(PouchPackets.class, player), "gold", 64));
        check(player.getInventory().countItem(gold) == 0, "an unaffordable withdrawal gave coins");
        check(balance(Accessories.pouch(player)) == 22_500, "an unaffordable withdrawal changed the balance");

        var inventory = player.getInventory();
        for (int index = 0; index < inventory.items.size(); index++) {
            inventory.setItem(index, new ItemStack(Items.STONE, 64));
        }
        PouchPackets.open(player);
        PouchPackets.withdraw(player, new PouchPackets.Withdraw(offerToken(PouchPackets.class, player), "copper", 1));
        check(inventory.countItem(copper) == 0, "a withdrawal into a full inventory gave coins");
        check(balance(Accessories.pouch(player)) == 22_500, "a failed withdrawal changed the balance");
        inventory.clearContent();

        leave(player);
        var reconnected = join(helper, profile);
        var restored = Accessories.pouch(reconnected);
        check(restored.getItem() instanceof CoinPouchItem && balance(restored) == 22_500, "the worn pouch was not saved");

        // A pouch and a cloak left in the slots of older versions move to Curios; a second pouch goes to the inventory.
        reconnected.setData(ModAttachments.LEGACY_POUCH, pouch(99));
        reconnected.setData(ModAttachments.LEGACY_BACK, new ItemStack(item("medievalrpg:travelers_cloak")));
        Accessories.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(reconnected));
        check(!reconnected.hasData(ModAttachments.LEGACY_POUCH) && !reconnected.hasData(ModAttachments.LEGACY_BACK),
                "the old slots were not emptied");
        check(balance(Accessories.pouch(reconnected)) == 22_500, "migration replaced the worn pouch");
        int spare = slotOf(reconnected, pouchItem);
        check(spare >= 0 && balance(reconnected.getInventory().getItem(spare)) == 99, "the old pouch was not returned");
        check(Accessories.wearing(reconnected, item("medievalrpg:travelers_cloak")), "the old cloak was not moved to the back slot");
        leave(reconnected);
        helper.succeed();
    }

    // Phase 5: death drops one pouch with its balance, or keeps it with keepInventory.
    @GameTest(template = PLATFORM)
    public static void coinPouchOnDeath(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var rule = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean original = rule.get();
        try {
            rule.set(false, server);
            var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-death"));
            moveTo(helper, player, 4, 2, 4);
            check(Accessories.equip(player, Accessories.BELT, pouch(12_345)), "no belt slot");
            player.die(player.damageSources().generic());
            var drops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8),
                    entity -> entity.getItem().getItem() instanceof CoinPouchItem);
            check(drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "expected one dropped pouch, found " + drops.size());
            check(balance(drops.get(0).getItem()) == 12_345, "the dropped pouch lost its balance");
            drops.forEach(Entity::discard);
            var respawned = server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
            check(Accessories.pouch(respawned).isEmpty(), "the pouch was both dropped and kept");

            rule.set(true, server);
            check(Accessories.equip(respawned, Accessories.BELT, pouch(777)), "no belt slot after respawn");
            respawned.die(respawned.damageSources().generic());
            var kept = level.getEntitiesOfClass(ItemEntity.class, respawned.getBoundingBox().inflate(8),
                    entity -> entity.getItem().getItem() instanceof CoinPouchItem);
            check(kept.isEmpty(), "keepInventory still dropped the pouch");
            var again = server.getPlayerList().respawn(respawned, false, Entity.RemovalReason.KILLED);
            check(balance(Accessories.pouch(again)) == 777, "keepInventory lost the worn pouch");
            leave(again);
        } finally {
            rule.set(original, server);
        }
        helper.succeed();
    }

    // Phase 6: real harvesting and kills award training XP, placed blocks do not, and XP persists.
    @GameTest(template = PLATFORM)
    public static void trainingFromActionsPersists(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var profile = new GameProfile(UUID.randomUUID(), "rpg-training");
        var player = join(helper, profile);
        moveTo(helper, player, 4, 2, 4);
        become(player, "dwarf", 2);
        // Professions give XP only once learned (design block 4); weapon masteries need nothing.
        player.setData(ModAttachments.LEARNED_PROFESSIONS, java.util.List.of(TrainingTrack.MINING, TrainingTrack.WOODCUTTING));

        helper.setBlock(new BlockPos(2, 2, 2), Blocks.IRON_ORE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 2)));
        check(training(player, TrainingTrack.MINING) == 15, "dwarf mining XP should be 15, was " + training(player, TrainingTrack.MINING));

        var floor = helper.absolutePos(new BlockPos(6, 1, 6));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG));
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        helper.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(6, 2, 6));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        player.gameMode.destroyBlock(floor.above());
        check(training(player, TrainingTrack.WOODCUTTING) == 0, "a player-placed log awarded woodcutting XP");

        helper.setBlock(new BlockPos(2, 2, 6), Blocks.OAK_LOG);
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 6)));
        check(training(player, TrainingTrack.WOODCUTTING) == 14, "dwarf woodcutting XP should be 14, was " + training(player, TrainingTrack.WOODCUTTING));

        var zombie = EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 6)), MobSpawnType.NATURAL);
        check(zombie != null, "the test zombie did not spawn");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        // Same damage source as a melee hit; a freshly joined player has an empty attack-strength bar.
        zombie.hurt(player.damageSources().playerAttack(player), 1_000);
        check(!zombie.isAlive(), "the zombie survived the attack");
        check(training(player, TrainingTrack.SWORDS) == 10, "sword mastery XP should be 10, was " + training(player, TrainingTrack.SWORDS));

        leave(player);
        var reconnected = join(helper, profile);
        check(training(reconnected, TrainingTrack.MINING) == 15 && training(reconnected, TrainingTrack.WOODCUTTING) == 14
                && training(reconnected, TrainingTrack.SWORDS) == 10, "training XP was not saved");
        var respawned = server.getPlayerList().respawn(reconnected, false, Entity.RemovalReason.KILLED);
        check(training(respawned, TrainingTrack.MINING) == 15 && training(respawned, TrainingTrack.SWORDS) == 10,
                "training XP was lost on respawn");
        leave(respawned);
        helper.succeed();
    }

    // Design block 2: general XP from ores by rarity, mature crops, monsters by health (melee and arrows) and trades.
    @GameTest(template = PLATFORM)
    public static void generalXpFromActivities(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-general-xp"));
        moveTo(helper, player, 4, 2, 4);
        check(state(player).xp() == 0, "a new player already had XP");

        helper.setBlock(new BlockPos(2, 2, 2), Blocks.DIAMOND_ORE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 2)));
        check(state(player).xp() == 15, "diamond ore should give 15 XP, total was " + state(player).xp());

        var floor = helper.absolutePos(new BlockPos(6, 1, 6));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_ORE));
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        helper.assertBlockPresent(Blocks.DIAMOND_ORE, new BlockPos(6, 2, 6));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.gameMode.destroyBlock(floor.above());
        check(state(player).xp() == 15, "a player-placed ore gave XP");

        helper.setBlock(new BlockPos(2, 2, 4), Blocks.IRON_ORE);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 4)));
        check(state(player).xp() == 15, "an ore broken without the right tool gave XP");

        helper.setBlock(new BlockPos(1, 1, 1), Blocks.FARMLAND);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 3));
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(1, 2, 1)));
        check(state(player).xp() == 15, "young wheat gave XP");
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7));
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(1, 2, 1)));
        check(state(player).xp() == 16, "mature wheat should give 1 XP, total was " + state(player).xp());

        var zombie = EntityType.ZOMBIE.spawn(level, helper.absolutePos(new BlockPos(4, 2, 6)), MobSpawnType.NATURAL);
        check(zombie != null, "the test zombie did not spawn");
        zombie.hurt(player.damageSources().playerAttack(player), 1_000);
        check(!zombie.isAlive() && state(player).xp() == 26, "a zombie (20 health) should give 10 XP, total was " + state(player).xp());

        var skeleton = EntityType.SKELETON.spawn(level, helper.absolutePos(new BlockPos(5, 2, 6)), MobSpawnType.NATURAL);
        check(skeleton != null, "the test skeleton did not spawn");
        var arrow = new net.minecraft.world.entity.projectile.Arrow(level, player, new ItemStack(Items.ARROW), null);
        skeleton.hurt(player.damageSources().arrow(arrow, player), 1_000);
        check(!skeleton.isAlive() && state(player).xp() == 36, "an arrow kill should give 10 XP, total was " + state(player).xp());

        var caged = EntityType.ZOMBIE.spawn(level, helper.absolutePos(new BlockPos(3, 2, 6)), MobSpawnType.SPAWNER);
        check(caged != null, "the spawner zombie did not spawn");
        caged.hurt(player.damageSources().playerAttack(player), 1_000);
        check(!caged.isAlive() && state(player).xp() == 36, "a spawner monster gave XP");

        for (int trade = 0; trade < 25; trade++) {
            Medievalrpg.xpRewards().onTrade(player);
        }
        check(state(player).xp() == 56, "trades should give 1 XP each up to 20 a day, total was " + state(player).xp());
        leave(player);
        helper.succeed();
    }

    // Design block 4: professions are learned from a master with an offering, at most two, and forgetting keeps the XP.
    @GameTest(template = PLATFORM)
    public static void professionsLearnedFromMasters(GameTestHelper helper) {
        var training = Medievalrpg.training();
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-professions"));
        moveTo(helper, player, 4, 2, 4);

        helper.setBlock(new BlockPos(2, 2, 2), Blocks.COAL_ORE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 2)));
        check(training(player, TrainingTrack.MINING) == 0, "mining XP without knowing the profession");

        check(training.learn(player, "smithy", TrainingTrack.MINING).equals("missing_items"), "learned without the offering");
        check(training.learn(player, "farm", TrainingTrack.MINING).equals("not_taught"), "the farmer taught mining");
        player.getInventory().add(new ItemStack(Items.COAL, 20));
        check(training.learn(player, "smithy", TrainingTrack.MINING).equals("learned"), "mining was not learned");
        check(player.getInventory().countItem(Items.COAL) == 4, "the offering did not take exactly 16 coal");
        check(training.learn(player, "smithy", TrainingTrack.MINING).equals("already_known"), "mining was learned twice");

        helper.setBlock(new BlockPos(2, 2, 2), Blocks.COAL_ORE);
        player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 2)));
        check(training(player, TrainingTrack.MINING) == 10, "mining XP after learning should be 10");

        player.getInventory().add(new ItemStack(Items.WHEAT, 16));
        check(training.learn(player, "farm", TrainingTrack.FARMING).equals("learned"), "farming was not learned");
        player.getInventory().add(new ItemStack(Items.LEATHER, 8));
        check(training.learn(player, "barracks", TrainingTrack.HUNTING).equals("no_slot"), "a third profession was learned");
        check(player.getInventory().countItem(Items.LEATHER) == 8, "a refused lesson took the offering");

        check(training.forget(player, TrainingTrack.MINING), "mining could not be forgotten");
        check(training(player, TrainingTrack.MINING) == 10, "forgetting lost the XP");
        check(training.learn(player, "barracks", TrainingTrack.HUNTING).equals("learned"), "hunting was not learned after leaving mining");

        var cow = EntityType.COW.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 6)), MobSpawnType.NATURAL);
        check(cow != null, "the test cow did not spawn");
        cow.hurt(player.damageSources().playerAttack(player), 1_000);
        check(training(player, TrainingTrack.HUNTING) == 5, "hunting a wild cow should give 5 XP");
        var bred = EntityType.COW.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 6)), MobSpawnType.BREEDING);
        check(bred != null, "the bred cow did not spawn");
        bred.hurt(player.damageSources().playerAttack(player), 1_000);
        check(training(player, TrainingTrack.HUNTING) == 5, "a bred animal gave hunting XP");

        leave(player);
        helper.succeed();
    }

    // Design block 5: mana and stamina start full, only spending lowers them, they persist on reconnect and refill on death.
    @GameTest(template = PLATFORM)
    public static void vitalsSpendPersistAndRefill(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var vitals = Medievalrpg.vitals();
        var profile = new GameProfile(UUID.randomUUID(), "rpg-vitals");
        var player = join(helper, profile);
        moveTo(helper, player, 4, 2, 4);
        var full = vitals.current(player);
        check(full.mana() == 20 && full.stamina() == 20, "a new player should start with 20 mana and 20 stamina, had " + full);

        check(vitals.spend(player, rpg.medievalrpg.player.progression.Vitals.Resource.MANA, 15), "could not spend 15 mana");
        check(!vitals.spend(player, rpg.medievalrpg.player.progression.Vitals.Resource.MANA, 10), "spent more mana than available");
        check(!vitals.spend(player, rpg.medievalrpg.player.progression.Vitals.Resource.STAMINA, -5), "a negative cost was accepted");
        check(vitals.current(player).mana() == 5 && vitals.current(player).stamina() == 20, "wrong values after spending");

        leave(player);
        var reconnected = join(helper, profile);
        check(vitals.current(reconnected).mana() == 5, "mana was not saved on reconnect");
        var respawned = server.getPlayerList().respawn(reconnected, false, Entity.RemovalReason.KILLED);
        check(vitals.current(respawned).mana() == 20, "a respawned player did not start with full mana");
        leave(respawned);
        helper.succeed();
    }

    private static void become(ServerPlayer player, String race, int height) {
        var identity = new CharacterIdentity("Thorin", ResourceLocation.parse("medievalrpg:" + race),
                ResourceLocation.parse("medievalrpg:warrior"),
                rpg.medievalrpg.player.character.CharacterAppearance.DEFAULT.withHeight(height));
        var updated = player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity);
        check(updated.isPresent(), "the character could not be created");
        player.setData(ModAttachments.PLAYER_PROFILE, updated.orElseThrow());
    }

    private static void checkScale(ServerPlayer player, double expected, String when) {
        check(Math.abs(player.getScale() - expected) < 1.0E-3, "scale " + when + " was " + player.getScale());
        check(Math.abs(player.getBbHeight() - 1.8 * expected) < 1.0E-3, "hitbox height " + when + " was " + player.getBbHeight());
    }

    private static ProgressionState state(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).progression().orElseThrow();
    }

    private static int training(ServerPlayer player, TrainingTrack track) {
        return player.getData(ModAttachments.TRAINING_XP).getOrDefault(track, 0);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static ItemStack pouch(long balance) {
        var stack = new ItemStack(item("medievalrpg:coin_pouch"));
        stack.set(ModComponents.POUCH_BALANCE, balance);
        return stack;
    }

    private static long balance(ItemStack pouch) {
        return pouch.getOrDefault(ModComponents.POUCH_BALANCE, 0L);
    }

    private static int slotOf(ServerPlayer player, Item item) {
        var inventory = player.getInventory();
        for (int index = 0; index < inventory.items.size(); index++) {
            if (inventory.getItem(index).is(item)) {
                return index;
            }
        }
        return -1;
    }

    private static UUID offerToken(Class<?> owner, ServerPlayer player) {
        try {
            var field = owner.getDeclaredField("OFFERS");
            field.setAccessible(true);
            var offer = ((Map<?, ?>) field.get(null)).get(player);
            if (offer == null) {
                return null;
            }
            var accessor = offer.getClass().getDeclaredMethod("token");
            accessor.setAccessible(true);
            return (UUID) accessor.invoke(offer);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
