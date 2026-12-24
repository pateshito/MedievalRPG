package rpg.medievalrpg.player.character;

import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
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
        double jump = player.getAttributeValue(Attributes.JUMP_STRENGTH);
        double sneak = 0, firm = 0;
        check(BreedGifts.of(player) == null, "a human got the species of the beastfolk");
        for (var breed : Breed.values()) {
            become(player, "beastfolk", breed);
            check(BreedGifts.of(player) == breed, "the character is not a " + breed);
            // The race changes the fall and the push too, so the fox is the measure.
            if (breed == Breed.FOX) {
                fall = player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
                push = player.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
                sneak = player.getAttributeValue(Attributes.SNEAKING_SPEED) - 0.3;
                firm = player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            }
            same(player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) - fall, breed == Breed.CAT ? 8 : breed == Breed.RABBIT ? 3 : 0, breed + " falls");
            same(player.getAttributeValue(Attributes.ATTACK_KNOCKBACK) - push, breed == Breed.BEAR ? 1 : 0, breed + " pushes");
            same(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) - firm, breed == Breed.BEAR ? 0.5 : 0, breed + " stands");
            same(player.getAttributeValue(Attributes.SNEAKING_SPEED) - sneak, breed == Breed.FOX ? 0.3 : 0, breed + " sneaks");
            same(player.getAttributeValue(Attributes.JUMP_STRENGTH) - jump, breed == Breed.RABBIT ? 0.15 : 0, breed + " jumps");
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
        same(player.getAttributeValue(Attributes.MOVEMENT_SPEED) / usual, dark ? 1.2 : 1, "speed in the open");
        // A box without light around the head.
        var eyes = BlockPos.containing(player.getEyePosition());
        for (var pos : BlockPos.betweenClosed(eyes.offset(-2, -2, -2), eyes.offset(2, 2, 2))) {
            if (pos.getX() == eyes.getX() && pos.getZ() == eyes.getZ() && Math.abs(pos.getY() - eyes.getY()) <= 1) continue;
            helper.getLevel().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        }
        helper.succeedWhen(() -> {
            tick(player);
            same(player.getAttributeValue(Attributes.MOVEMENT_SPEED) / usual, 1.2, "speed in the dark");
            check(player.hasEffect(MobEffects.NIGHT_VISION), "the panther does not see in the dark");
            become(player, "beastfolk", Breed.FOX);
            same(player.getAttributeValue(Attributes.MOVEMENT_SPEED), usual, "speed of the fox");
            check(!player.hasEffect(MobEffects.NIGHT_VISION), "the fox sees in the dark");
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
        check(saved > 1350 && saved < 1650, "it saved " + saved + " of 3000");
        become(player, "beastfolk", Breed.FOX);
        for (int i = 0; i < 100; i++) check(!BreedGifts.savesLockpick(player), "the fox saved a lockpick");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void blowsLeaveTheirMark(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-marks"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        for (var breed : Breed.values()) {
            become(player, "beastfolk", breed);
            var golem = EntityType.IRON_GOLEM.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 6)), MobSpawnType.COMMAND);
            golem.setNoAi(true);
            golem.hurt(player.damageSources().playerAttack(player), 4);
            check(golem.hasEffect(MobEffects.GLOWING) == (breed == Breed.WOLF), breed + " and the scent of the wolf");
            check(golem.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) == (breed == Breed.BEAR), breed + " and the paw of the bear");
            golem.discard();
        }
        become(player, "beastfolk", Breed.LION);
        var zombie = zombie(helper, 6, 4);
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().genericKill(), 1);
        check(player.getHealth() < player.getMaxHealth(), "nothing hurt the lion");
        check(!zombie.hasEffect(MobEffects.WEAKNESS), "the lion roared unhurt");
        player.setHealth(player.getMaxHealth() * 0.4F);
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().genericKill(), 1);
        check(zombie.hasEffect(MobEffects.WEAKNESS) && zombie.getDeltaMovement().x > 0.1, "the lion did not roar: " + zombie.getDeltaMovement());
        zombie.removeAllEffects();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().genericKill(), 1);
        check(!zombie.hasEffect(MobEffects.WEAKNESS), "the lion roared twice in a row");
        zombie.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void creepersLeaveCatsAlone(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-cat"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var creeper = EntityType.CREEPER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 4)), MobSpawnType.COMMAND);
        become(player, "beastfolk", Breed.FOX);
        creeper.setTarget(player);
        check(creeper.getTarget() == player, "creepers leave foxes alone");
        creeper.setTarget(null);
        become(player, "beastfolk", Breed.CAT);
        creeper.setTarget(player);
        check(creeper.getTarget() == null, "a creeper went for a cat");
        double before = creeper.distanceTo(player);
        helper.succeedWhen(() -> {
            check(creeper.distanceTo(player) > before + 1, "the creeper does not run: " + creeper.distanceTo(player));
            creeper.discard();
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM, batch = "breeds")
    public static void raccoonsFindMore(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-finder"));
        var zombie = zombie(helper, 6, 4);
        zombie.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
        check(found(player, zombie, Breed.FOX, Items.BONE) == 0, "the fox found something");
        int more = found(player, zombie, Breed.RACCOON, Items.BONE);
        check(more > 230 && more < 370, "the raccoon found " + more + " of 900");
        check(found(player, zombie, Breed.RACCOON, Items.DIAMOND) == 0, "it doubled what the zombie held");
        check(found(player, zombie, Breed.RACCOON, Items.IRON_SWORD) == 0, "it doubled a sword");
        zombie.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    /** How many of 900 deaths that left {@code item} left one more. */
    private static int found(ServerPlayer player, LivingEntity victim, Breed breed, Item item) {
        become(player, "beastfolk", breed);
        int more = 0;
        for (int i = 0; i < 900; i++) {
            var drops = new ArrayList<ItemEntity>();
            drops.add(new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(), new ItemStack(item)));
            BreedGifts.onDrops(new LivingDropsEvent(victim, player.damageSources().playerAttack(player), drops, true));
            more += drops.size() - 1;
        }
        return more;
    }

    @GameTest(template = PLATFORM, batch = "breeds", timeoutTicks = 200)
    public static void frogsCatchWithTheirTongue(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-frog"));
        TestPlayers.moveTo(helper, player, 1, 2, 4);
        var zombie = zombie(helper, 7, 4);
        zombie.setNoAi(false);
        zombie.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        look(player, zombie);
        become(player, "beastfolk", Breed.FOX);
        check(FrogTongue.use(player) == null, "a fox has a tongue");
        become(player, "beastfolk", Breed.FROG);
        float health = zombie.getHealth();
        double before = zombie.distanceTo(player);
        check(FrogTongue.use(player) == zombie && zombie.getHealth() < health, "the tongue missed");
        check(FrogTongue.use(player) == null, "the tongue does not rest");
        helper.runAfterDelay(25, () -> check(zombie.distanceTo(player) < before - 2, "it did not come: " + before + " to " + zombie.distanceTo(player)));
        var item = new ItemEntity[1];
        helper.runAfterDelay(60, () -> {
            zombie.discard();
            var at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 4.5));
            item[0] = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, new ItemStack(Items.EMERALD), 0, 0, 0);
            helper.getLevel().addFreshEntity(item[0]);
            look(player, item[0]);
            check(FrogTongue.use(player) == item[0], "it did not catch the emerald");
        });
        helper.runAfterDelay(90, () -> check(item[0].isRemoved() || item[0].distanceTo(player) < 3, "the emerald did not come: " + item[0].distanceTo(player)));
        helper.runAfterDelay(120, () -> {
            item[0].discard();
            // Too heavy to be brought, and calm people are left alone.
            var ravager = EntityType.RAVAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(7, 2, 4)), MobSpawnType.COMMAND);
            ravager.setNoAi(true);
            player.setDeltaMovement(0, 0, 0);
            look(player, ravager);
            check(FrogTongue.use(player) == ravager && player.getDeltaMovement().x > 0.2, "the ravager did not pull: " + player.getDeltaMovement());
            ravager.discard();
        });
        helper.runAfterDelay(175, () -> {
            var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(7, 2, 4)), MobSpawnType.COMMAND);
            villager.setNoAi(true);
            look(player, villager);
            check(FrogTongue.use(player) == null && villager.getHealth() == villager.getMaxHealth(), "the tongue hurt a villager");
            villager.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = "breeds", timeoutTicks = 200)
    public static void rabbitsLeapAndKick(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-rabbit"));
        TestPlayers.moveTo(helper, player, 2, 2, 4);
        player.setYRot(-90);
        player.setOnGround(true);
        become(player, "beastfolk", Breed.FOX);
        check(!RabbitLeap.use(player), "a fox leapt");
        become(player, "beastfolk", Breed.RABBIT);
        player.setOnGround(false);
        check(!RabbitLeap.use(player), "it leapt from the air");
        player.setOnGround(true);
        check(RabbitLeap.use(player) && player.getDeltaMovement().x > 0.9 && player.getDeltaMovement().y > 0.5, "no leap: " + player.getDeltaMovement());
        check(!RabbitLeap.use(player), "the leap does not rest");
        player.setOnGround(false);
        var far = zombie(helper, 6, 4);
        leaping(player);
        check(far.getHealth() == far.getMaxHealth(), "it kicked from afar");
        var near = zombie(helper, 3, 4);
        leaping(player);
        check(near.getHealth() < near.getMaxHealth() && near.getDeltaMovement().x > 0.2, "no kick: " + near.getDeltaMovement());
        check(player.getDeltaMovement().x < 0 && player.getDeltaMovement().y > 0.5, "no bounce: " + player.getDeltaMovement());
        float left = near.getHealth();
        leaping(player);
        check(near.getHealth() == left, "it kicked twice in a leap");
        helper.runAfterDelay(RabbitLeap.COOLDOWN + 1, () -> {
            player.setOnGround(true);
            check(RabbitLeap.use(player), "it does not leap again");
            near.discard();
            far.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = "breeds", timeoutTicks = 200)
    public static void everySpeciesUsesItsKey(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-key"));
        TestPlayers.moveTo(helper, player, 2, 2, 4);
        player.setYRot(-90);
        player.setXRot(0);
        become(player, "human", Breed.WOLF);
        check(!BreedPowers.use(player), "a human howled");
        for (var breed : Breed.values()) {
            if (breed == Breed.FROG || breed == Breed.RABBIT) continue;
            become(player, "beastfolk", breed);
            TestPlayers.moveTo(helper, player, 2, 2, 4);
            player.setYRot(-90);
            player.removeAllEffects();
            BreedPowers.forget(player);
            player.setOnGround(true);
            var zombie = zombie(helper, breed == Breed.TIGER ? 6 : 4, 4);
            zombie.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_SHOVEL));
            zombie.setTarget(player);
            look(player, zombie);
            check(BreedPowers.use(player), breed + " does nothing with its key");
            check(!BreedPowers.use(player), breed + " does not rest");
            boolean hurt = switch (breed) {
                case FOX -> player.hasEffect(MobEffects.INVISIBILITY) && zombie.getTarget() == null;
                case WOLF -> player.hasEffect(MobEffects.DAMAGE_BOOST) && player.hasEffect(MobEffects.MOVEMENT_SPEED);
                case CAT -> player.hasEffect(MobEffects.REGENERATION);
                case LION -> zombie.hasEffect(MobEffects.WEAKNESS);
                case PANTHER -> zombie.getHealth() < zombie.getMaxHealth() && player.getX() > helper.absoluteVec(new net.minecraft.world.phys.Vec3(4, 2, 4)).x;
                case BEAR -> zombie.getHealth() < zombie.getMaxHealth() && zombie.getDeltaMovement().y > 0.3;
                case RACCOON -> zombie.getMainHandItem().isEmpty() && player.getInventory().countItem(Items.GOLDEN_SHOVEL) == 1;
                case TIGER, BOAR -> {
                    check(player.getDeltaMovement().x > 0.5, breed + " did not move: " + player.getDeltaMovement());
                    // As if it had arrived.
                    zombie.moveTo(player.getX() + 0.8, player.getY(), player.getZ());
                    player.setOnGround(false);
                    BreedPowers.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
                    yield zombie.getHealth() < zombie.getMaxHealth();
                }
                default -> true;
            };
            check(hurt, breed + " used its key for nothing");
            zombie.discard();
        }
        // Calm people are nobody to steal from or to leap at.
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)), MobSpawnType.COMMAND);
        TestPlayers.moveTo(helper, player, 2, 2, 4);
        look(player, villager);
        for (var breed : new Breed[]{Breed.TIGER, Breed.RACCOON}) {
            become(player, "beastfolk", breed);
            BreedPowers.forget(player);
            check(!BreedPowers.use(player), breed + " went for a villager");
        }
        villager.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static void leaping(ServerPlayer player) {
        RabbitLeap.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
    }

    private static void look(ServerPlayer player, Entity at) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, at.getBoundingBox().getCenter());
    }

    private static Zombie zombie(GameTestHelper helper, int x, int z) {
        var zombie = EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), MobSpawnType.COMMAND);
        zombie.setNoAi(true);
        zombie.setBaby(false);
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        return zombie;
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
