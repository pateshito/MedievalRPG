package rpg.medievalrpg.player.character;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.UUID;

/** What each species of the beastfolk is better at. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class BreedTests {
    private static final String PLATFORM = "rpg_platform";

    private BreedTests() {}

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void everySpeciesHasItsGift(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-breed"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        become(player, "human", Breed.CAT);
        double fall = player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE), push = player.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
        double jump = player.getAttributeValue(Attributes.JUMP_STRENGTH), swim = player.getAttributeValue(NeoForgeMod.SWIM_SPEED);
        check(BreedGifts.of(player) == null, "a human got the species of the beastfolk");
        for (var breed : Breed.values()) {
            become(player, "beastfolk", breed);
            check(BreedGifts.of(player) == breed, "the character is not a " + breed);
            // The race changes the fall and the push too, so the fox is the measure.
            if (breed == Breed.FOX) {
                fall = player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
                push = player.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
            }
            same(player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) - fall, breed == Breed.CAT ? 4 : 0, breed + " falls");
            same(player.getAttributeValue(Attributes.ATTACK_KNOCKBACK) - push, breed == Breed.BEAR ? 0.5 : 0, breed + " pushes");
            same(player.getAttributeValue(Attributes.JUMP_STRENGTH) - jump, breed == Breed.RABBIT ? 0.06 : 0, breed + " jumps");
            same(player.getAttributeValue(Attributes.OXYGEN_BONUS), breed == Breed.FROG ? 1 : 0, breed + " breathes");
            same(player.getAttributeValue(NeoForgeMod.SWIM_SPEED) / swim, breed == Breed.FROG ? 1.2 : 1, breed + " swims");
            same(CommonHooks.getEntityVisibilityMultiplier(player, null, 1), breed == Breed.FOX ? BreedGifts.FOX_SEEN : 1, breed + " is seen");
        }
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void huntersHitHarderInTheirOwnWay(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-hunter-breed"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var target = EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 5)), MobSpawnType.COMMAND);
        target.setNoAi(true);
        for (var breed : Breed.values()) {
            become(player, "beastfolk", breed);
            player.setHealth(player.getMaxHealth());
            player.setSprinting(false);
            target.setHealth(target.getMaxHealth());
            same(BreedGifts.times(player, target, true), breed == Breed.TIGER ? BreedGifts.TIGER_FIRST : 1, breed + " first blow");
            target.setHealth(5);
            same(BreedGifts.times(player, target, true), 1, breed + " second blow");
            player.setSprinting(true);
            same(BreedGifts.times(player, target, true), breed == Breed.BOAR ? BreedGifts.BOAR_CHARGE : 1, breed + " charge");
            same(BreedGifts.times(player, target, false), 1, breed + " running shot");
            player.setSprinting(false);
            player.setHealth(player.getMaxHealth() * 0.3F);
            same(BreedGifts.times(player, target, true), breed == Breed.LION ? BreedGifts.LION_WOUNDED : 1, breed + " wounded");
            player.setHealth(player.getMaxHealth());
            var dog = EntityType.WOLF.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 3)), MobSpawnType.COMMAND);
            same(BreedGifts.times(player, target, true), 1, breed + " beside a wild wolf");
            dog.tame(player);
            same(BreedGifts.times(player, target, true), breed == Breed.WOLF ? BreedGifts.WOLF_PACK : 1, breed + " in pack");
            dog.discard();
        }
        // The blow itself, not only the sum: with a full health of a thousand it is still unhurt.
        become(player, "beastfolk", Breed.TIGER);
        check(blow(helper, player, 1) > blow(helper, player, 0.5F) * 1.1F, "the first blow of the tiger is like the rest");
        target.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    /** The least of several equal blows, not to count critical ones, on somebody with that share of its health. */
    private static float blow(GameTestHelper helper, ServerPlayer player, float health) {
        float least = Float.MAX_VALUE;
        for (int i = 0; i < 6; i++) {
            var victim = EntityType.IRON_GOLEM.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 6)), MobSpawnType.COMMAND);
            victim.setHealth(victim.getMaxHealth() * health);
            float before = victim.getHealth();
            victim.hurt(player.damageSources().playerAttack(player), 10);
            least = Math.min(least, before - victim.getHealth());
            victim.discard();
        }
        return least;
    }

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void panthersProwlInTheDark(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-panther"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        become(player, "beastfolk", Breed.FOX);
        double usual = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        become(player, "beastfolk", Breed.PANTHER);
        tick(player);
        boolean dark = player.level().getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition())) <= 7;
        same(player.getAttributeValue(Attributes.MOVEMENT_SPEED) / usual, dark ? 1.1 : 1, "speed in the open");
        // A box without light around the head.
        var eyes = BlockPos.containing(player.getEyePosition());
        for (var pos : BlockPos.betweenClosed(eyes.offset(-2, -2, -2), eyes.offset(2, 2, 2))) {
            if (pos.getX() == eyes.getX() && pos.getZ() == eyes.getZ() && Math.abs(pos.getY() - eyes.getY()) <= 1) continue;
            helper.getLevel().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        }
        helper.succeedWhen(() -> {
            tick(player);
            same(player.getAttributeValue(Attributes.MOVEMENT_SPEED) / usual, 1.1, "speed in the dark");
            become(player, "beastfolk", Breed.FOX);
            same(player.getAttributeValue(Attributes.MOVEMENT_SPEED), usual, "speed of the fox");
            TestPlayers.leave(player);
        });
    }

    private static void tick(ServerPlayer player) {
        player.tickCount = 10;
        BreedGifts.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
    }

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void raccoonsSaveSomeLockpicks(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-raccoon"));
        become(player, "beastfolk", Breed.RACCOON);
        int saved = 0;
        for (int i = 0; i < 3000; i++) if (BreedGifts.savesLockpick(player)) saved++;
        check(saved > 850 && saved < 1150, "it saved " + saved + " of 3000");
        become(player, "beastfolk", Breed.FOX);
        for (int i = 0; i < 100; i++) check(!BreedGifts.savesLockpick(player), "the fox saved a lockpick");
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static void become(ServerPlayer player, String race, Breed breed) {
        var identity = new CharacterIdentity("Reynard", id(race), id("warrior"), CharacterAppearance.DEFAULT.withBreed(breed), Side.GOOD);
        player.setData(ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(1).createCharacter(identity).orElseThrow());
        Medievalrpg.progression().restore(player);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void same(double found, double wanted, String what) {
        check(Math.abs(found - wanted) < 1e-4, what + ": " + found + ", not " + wanted);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
