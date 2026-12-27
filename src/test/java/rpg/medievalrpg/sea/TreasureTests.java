package rpg.medievalrpg.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.stronghold.StrongholdStructure;

import static rpg.medievalrpg.sea.SeaTests.check;

/** Maps, bottles and those who keep a treasure on land. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class TreasureTests {
    private static final String PLATFORM = "rpg_platform";

    private TreasureTests() {}

    /** A map has its cross and tells where it is, and a bottle always has something in it. */
    @GameTest(template = PLATFORM, batch = "sea_maps")
    public static void mapsAndBottlesLeadSomewhere(GameTestHelper helper) {
        var level = helper.getLevel();
        var map = Isles.draw(level, new StrongholdStructure.Isle("isle_skull", new BlockPos(40_000, 63, 40_000)), BlockPos.ZERO);
        check(map.is(Items.FILLED_MAP) && map.has(DataComponents.MAP_ID) && !map.get(DataComponents.MAP_DECORATIONS).decorations().isEmpty() && map.get(DataComponents.LORE).lines().size() == 2, "the map says nothing: " + map);
        var player = SeaTests.join(helper);
        player.setGameMode(GameType.SURVIVAL);
        for (int k = 0; k < 24; k++) {
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, SeaThings.BOTTLE.toStack());
            player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
            check(player.getInventory().countItem(Items.GLASS_BOTTLE) == 1 && player.getInventory().countItem(SeaThings.BOTTLE.get()) == 0, "the bottle is not opened");
            check(player.getInventory().items.stream().filter(stack -> !stack.isEmpty()).count() == 2, "there is nothing in the bottle");
        }
        rpg.medievalrpg.gametest.TestPlayers.leave(player);
        helper.succeed();
    }

    /** Those who keep a place remember it, and opening the treasure is noticed once. */
    @GameTest(template = PLATFORM, batch = "sea_keepers", timeoutTicks = 260)
    public static void theyKeepTheirPlace(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(3, 2, 3));
        var one = Pirate.settle(level, at, true, true);
        check(one != null && one.captain() && one.dead() && one.isPersistenceRequired() && one.hasRestriction() && one.shouldBeSaved(), "nobody keeps the place");
        var tag = new CompoundTag();
        one.save(tag);
        var again = SeaThings.PIRATE_CAPTAIN.get().create(level);
        again.load(tag);
        check(again.dead() && again.hasRestriction() && again.getRestrictCenter().equals(at), "they forget what they keep");
        check(Isles.rise(level, at, 4, true) == 4, "nobody comes out of the ground");
        // On land they fight like on a deck.
        var player = SeaTests.join(helper);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(at.offset(2, 0, 2)));
        var chest = at.offset(-2, 0, 0);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((RandomizableContainerBlockEntity) level.getBlockEntity(chest)).setLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "chests/stronghold/isle/treasure")));
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), net.minecraft.core.Direction.UP, chest, false));
        check(((RandomizableContainerBlockEntity) level.getBlockEntity(chest)).getLootTable() == null, "the treasure does not open");
        helper.succeedWhen(() -> {
            check(player.getHealth() < player.getMaxHealth(), "nobody defends it");
            for (var pirate : level.getEntitiesOfClass(Pirate.class, new AABB(at).inflate(40))) pirate.discard();
            rpg.medievalrpg.gametest.TestPlayers.leave(player);
        });
    }

    /** The mountain throws stones for a while, and then it is quiet. Under the open sky: the usual ceiling of a test would stop them. */
    @GameTest(template = PLATFORM, batch = "sea_quake", timeoutTicks = 460, skyAccess = true)
    public static void theMountainWakes(GameTestHelper helper) {
        var player = SeaTests.join(helper);
        player.setGameMode(GameType.CREATIVE);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        Isles.wake(player, player.blockPosition(), "isle_fire");
        check(Isles.shaking(player), "it does not wake");
        var fell = new boolean[1];
        helper.onEachTick(() -> fell[0] |= !player.isRemoved() && !helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, player.getBoundingBox().inflate(16)).isEmpty());
        helper.succeedWhen(() -> {
            check(!Isles.shaking(player), "it does not stop");
            check(fell[0], "nothing falls on " + helper.relativePos(player.blockPosition()) + ", alive " + player.isAlive() + ", under " + BlockPos.betweenClosedStream(player.blockPosition().offset(-3, 1, -3), player.blockPosition().offset(3, 6, 3)).filter(at -> !helper.getLevel().isEmptyBlock(at)).map(at -> helper.relativePos(at) + " " + helper.getLevel().getBlockState(at)).limit(8).toList());
            rpg.medievalrpg.gametest.TestPlayers.leave(player);
        });
    }
}
