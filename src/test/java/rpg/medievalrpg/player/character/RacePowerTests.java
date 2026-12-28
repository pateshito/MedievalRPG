package rpg.medievalrpg.player.character;

import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.special.Minion;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.stronghold.Strongholds;

import java.util.List;
import java.util.UUID;

/** What each race does with its key. Each test has a batch of its own: some of the powers reach far. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class RacePowerTests {
    private static final String PLATFORM = "rpg_platform";

    private RacePowerTests() {}

    @GameTest(template = PLATFORM, batch = "power_all")
    public static void everyRaceHasAPower(GameTestHelper helper) {
        for (var race : CharacterCatalog.loadBuiltIn().races().keySet()) {
            check(race.equals(Breed.RACE) == (RacePower.of(race) == null), race + " has no power");
        }
        var player = join(helper, "elf", 4, 4);
        check(!BreedPowers.use(player), "arrows for nobody");
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 4)), MobSpawnType.COMMAND);
        look(player, villager);
        for (var race : List.of("elf", "giant", "gnome", "undead")) {
            become(player, race);
            check(!BreedPowers.use(player), race + " went for a villager");
        }
        villager.discard();
        // A lord is not to be picked up nor made small.
        var lord = Strongholds.lord(LordKind.WARLORD).create(helper.getLevel());
        lord.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(7, 2, 4.5)));
        lord.setNoAi(true);
        helper.getLevel().addFreshEntity(lord);
        look(player, lord);
        for (var race : List.of("giant", "gnome")) {
            become(player, race);
            check(!BreedPowers.use(player), race + " had its way with a lord");
        }
        lord.discard();
        // Nor is the king, not even in a duel; and he does not lose sight of whom he fights.
        var king = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(7, 2, 4)), MobSpawnType.COMMAND);
        king.setNoAi(true);
        King.mark(king);
        king.setTarget(player);
        look(player, king);
        for (var race : List.of("giant", "gnome")) {
            become(player, race);
            check(!BreedPowers.use(player), race + " had its way with the king");
        }
        check(king.getTarget() == player && BreedPowers.firm(king), "the king forgot the duel");
        king.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "power_rest")
    public static void restIsNotSkipped(GameTestHelper helper) {
        var player = join(helper, "human", 2, 4);
        var husk = husk(helper, 5, 4);
        check(BreedPowers.use(player), "no standard");
        RabbitLeap.onLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
        BreedPowers.onLogin(player);
        check(!BreedPowers.use(player), "leaving and coming back is a rest");
        become(player, "orc");
        check(!BreedPowers.use(player), "another race is a rest");
        BreedPowers.forget(player);
        look(player, husk);
        check(BreedPowers.use(player), "it rests for ever");
        // A step down does not use up what is meant for the great fall.
        RacePowers.soften(player, 100);
        float health = player.getHealth();
        player.causeFallDamage(1, 1, player.damageSources().fall());
        check(!player.causeFallDamage(30, 1, player.damageSources().fall()) && player.getHealth() == health, "a step used it up");
        helper.runAfterDelay(RacePowers.BANNER_LASTS / 4, () -> {
            // The standard and the axe go with whoever put them there.
            TestPlayers.leave(player);
            husk.discard();
            helper.runAfterDelay(3, () -> {
                check(props(helper) == 0, "what they made stays");
                helper.succeed();
            });
        });
    }

    @GameTest(template = PLATFORM, batch = "power_two_giants", timeoutTicks = 200)
    public static void oneGiantAtATime(GameTestHelper helper) {
        var player = join(helper, "giant", 1, 4);
        var other = join(helper, "giant", 7, 4);
        var husk = husk(helper, 4, 4);
        // As low as a giant is high.
        int roof = (int) Math.ceil(player.getBbHeight());
        for (int x = 0; x < 9; x++) for (int z = 2; z < 7; z++) helper.setBlock(x, 2 + roof, z, Blocks.STONE);
        look(player, husk);
        look(other, husk);
        check(BreedPowers.use(player) && !BreedPowers.use(other), "two have it");
        for (int tick = 2; tick < 20; tick += 3) helper.runAfterDelay(tick, () -> check(helper.getLevel().noCollision(husk), "it is in the roof"));
        helper.runAfterDelay(20, () -> {
            check(husk.distanceTo(player) < 4, "it is not held");
            check(BreedPowers.use(player), "it cannot be thrown");
        });
        // It leaves the hand the moment after.
        helper.runAfterDelay(23, () -> {
            look(other, husk);
            check(BreedPowers.use(other), "nobody may have it again");
            end(helper, player, other, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_two_gnomes", timeoutTicks = 500)
    public static void theLastRayCounts(GameTestHelper helper) {
        var player = join(helper, "gnome", 1, 4);
        var other = join(helper, "gnome", 1, 6);
        var husk = husk(helper, 6, 4);
        double high = husk.getBbHeight();
        look(player, husk);
        check(BreedPowers.use(player), "no ray");
        helper.runAfterDelay(100, () -> {
            look(other, husk);
            check(BreedPowers.use(other), "no second ray");
        });
        helper.runAfterDelay(RacePowers.SMALL_LASTS + 10, () -> check(husk.getBbHeight() < high * 0.4, "the first ray ended the second"));
        helper.runAfterDelay(RacePowers.SMALL_LASTS + 110, () -> {
            check(Math.abs(husk.getBbHeight() - high) < 0.01, "small for ever");
            end(helper, player, other, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_human", timeoutTicks = 400)
    public static void humansRallyRoundTheirStandard(GameTestHelper helper) {
        var player = join(helper, "human", 2, 4);
        var husk = husk(helper, 5, 4);
        check(BreedPowers.use(player) && !BreedPowers.use(player), "no standard, or no rest");
        check(hurt(husk) && props(helper) == 1, "nothing was planted");
        helper.runAfterDelay(25, () -> {
            check(player.hasEffect(MobEffects.DAMAGE_BOOST) && player.hasEffect(MobEffects.DAMAGE_RESISTANCE), "the standard gives nothing");
            check(husk.hasEffect(MobEffects.WEAKNESS), "the enemy is not weaker");
        });
        helper.runAfterDelay(RacePowers.BANNER_LASTS + 5, () -> {
            check(props(helper) == 0, "the standard stays");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_elf", timeoutTicks = 200)
    public static void arrowsOfLightFindEverybody(GameTestHelper helper) {
        var player = join(helper, "elf", 1, 4);
        // One is behind the elf.
        var one = husk(helper, 7, 2);
        var other = husk(helper, 1, 7);
        player.setYRot(-90);
        check(BreedPowers.use(player), "no arrows");
        helper.runAfterDelay(60, () -> {
            check(hurt(one) && hurt(other), "the arrows missed: " + one.getHealth() + " " + other.getHealth());
            end(helper, player, one, other);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_dark_elf", timeoutTicks = 300)
    public static void darkElvesGoAndComeBack(GameTestHelper helper) {
        var player = join(helper, "dark_elf", 1, 4);
        var from = player.position();
        var husk = husk(helper, 7, 5);
        husk.setTarget(player);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 4.5)));
        check(BreedPowers.use(player), "no leap");
        check(player.position().distanceTo(from) > 3, "still there: " + player.position().subtract(from));
        check(hurt(husk) && husk.hasEffect(MobEffects.BLINDNESS), "whoever was there noticed nothing");
        helper.runAfterDelay(10, () -> {
            check(BreedPowers.use(player), "no way back");
            check(player.position().distanceTo(from) < 0.1, "not back");
            check(!BreedPowers.use(player), "there and back for ever");
            // Over the edge there is nothing to stand on.
            player.setYRot(90);
            player.setXRot(-20);
            BreedPowers.forget(player);
            check(!BreedPowers.use(player) && player.position().distanceTo(from) < 0.1, "into the void");
            // Looking at somebody, to their back.
            look(player, husk);
            check(BreedPowers.use(player) && player.distanceTo(husk) < 3, "not beside the enemy: " + player.distanceTo(husk));
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_dwarf", timeoutTicks = 100)
    public static void dwarvesOpenTheMountain(GameTestHelper helper) {
        var player = join(helper, "dwarf", 1, 4);
        for (int x = 3; x < 7; x++) for (int y = 2; y < 5; y++) for (int z = 3; z < 6; z++) helper.setBlock(x, y, z, Blocks.STONE);
        helper.setBlock(4, 3, 4, Blocks.IRON_ORE);
        helper.setBlock(5, 3, 4, Blocks.OAK_PLANKS);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(new net.minecraft.world.phys.Vec3(3, 3.2, 4.5)));
        check(BreedPowers.use(player), "the rock holds");
        int left = 0;
        for (int x = 3; x < 7; x++) for (int y = 2; y < 5; y++) for (int z = 3; z < 6; z++) if (!helper.getBlockState(new BlockPos(x, y, z)).isAir()) left++;
        check(left == 1 && helper.getBlockState(new BlockPos(5, 3, 4)).is(Blocks.OAK_PLANKS), left + " blocks left");
        var found = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper));
        check(found.stream().anyMatch(item -> item.getItem().is(Items.RAW_IRON)), "the ore was lost");
        found.forEach(Entity::discard);
        // Their own pickaxe wears out as if they had mined with it.
        var pick = new ItemStack(Items.IRON_PICKAXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        helper.setBlock(3, 3, 4, Blocks.STONE);
        helper.setBlock(4, 3, 4, Blocks.STONE);
        BreedPowers.forget(player);
        check(BreedPowers.use(player) && pick.getDamageValue() == 2, "the pickaxe wore " + pick.getDamageValue());
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper)).forEach(Entity::discard);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        // Nothing to break and somebody to hit.
        BreedPowers.forget(player);
        var husk = husk(helper, 3, 4);
        look(player, husk);
        check(BreedPowers.use(player) && hurt(husk) && husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the enemy stands it");
        end(helper, player, husk);
    }

    @GameTest(template = PLATFORM, batch = "power_orc", timeoutTicks = 200)
    public static void theAxeComesBack(GameTestHelper helper) {
        var player = join(helper, "orc", 1, 4);
        var husk = husk(helper, 5, 4);
        look(player, husk);
        double far = husk.distanceTo(player);
        check(BreedPowers.use(player) && props(helper) == 1, "no axe");
        float[] once = {0};
        helper.runAfterDelay(4, () -> once[0] = husk.getHealth());
        helper.runAfterDelay(60, () -> {
            check(once[0] < husk.getMaxHealth() && husk.getHealth() < once[0], "it hit once: " + once[0] + " " + husk.getHealth());
            check(husk.distanceTo(player) < far - 1, "it dragged nobody: " + husk.distanceTo(player) + " of " + far);
            check(props(helper) == 0, "the axe stays in the air");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_goblin", timeoutTicks = 200)
    public static void kegsBurstWhenTold(GameTestHelper helper) {
        var player = join(helper, "goblin", 2, 4);
        var husk = husk(helper, 6, 4);
        look(player, husk);
        float health = player.getHealth();
        check(BreedPowers.use(player) && props(helper) == 1, "no keg");
        helper.runAfterDelay(2, () -> check(BreedPowers.use(player), "it cannot be told to burst"));
        helper.runAfterDelay(4, () -> {
            check(hurt(husk) && props(helper) == 0, "it did not burst");
            check(player.getHealth() == health && player.getDeltaMovement().y > 0.5, "the goblin did not fly: " + player.getDeltaMovement());
            check(!player.causeFallDamage(30, 1, player.damageSources().fall()) && player.getHealth() == health, "it fell badly");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_giant", timeoutTicks = 200)
    public static void giantsThrowTheirEnemies(GameTestHelper helper) {
        var player = join(helper, "giant", 1, 4);
        var husk = husk(helper, 4, 4);
        var other = husk(helper, 7, 4);
        look(player, husk);
        // Somebody of theirs is in the way, and that does not matter.
        var friend = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 4)), MobSpawnType.COMMAND);
        check(BreedPowers.use(player), "it cannot be picked up");
        check(friend.getHealth() == friend.getMaxHealth(), "a friend was hurt");
        friend.discard();
        helper.runAfterDelay(6, () -> {
            check(husk.getY() > player.getY() + 0.8, "it is on the ground");
            look(player, other);
            check(BreedPowers.use(player), "it cannot be thrown");
        });
        helper.runAfterDelay(50, () -> {
            check(hurt(husk) && hurt(other), "nobody was hurt: " + husk.getHealth() + " " + other.getHealth());
            check(husk.distanceTo(player) > 4, "it was only dropped: " + husk.distanceTo(player));
            end(helper, player, husk, other);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_gnome", timeoutTicks = 400)
    public static void gnomesMakeThemSmall(GameTestHelper helper) {
        var player = join(helper, "gnome", 1, 4);
        var husk = husk(helper, 6, 4);
        look(player, husk);
        double hit = husk.getAttributeValue(Attributes.ATTACK_DAMAGE), high = husk.getBbHeight();
        check(BreedPowers.use(player), "the ray does not work");
        check(husk.getBbHeight() < high * 0.4 && husk.getAttributeValue(Attributes.ATTACK_DAMAGE) < hit * 0.4, "as large as ever");
        helper.runAfterDelay(RacePowers.SMALL_LASTS + 5, () -> {
            check(Math.abs(husk.getBbHeight() - high) < 0.01 && husk.getAttributeValue(Attributes.ATTACK_DAMAGE) == hit, "small for ever");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_undead", timeoutTicks = 200)
    public static void theGraveHoldsThem(GameTestHelper helper) {
        var player = join(helper, "undead", 2, 4);
        var husk = husk(helper, 6, 4);
        husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.3);
        husk.setTarget(player);
        player.setHealth(5);
        var from = husk.position();
        check(BreedPowers.use(player) && props(helper) == 4, "no hands");
        helper.runAfterDelay(70, () -> {
            check(hurt(husk) && husk.position().distanceTo(from) < 0.5, "it is not held: " + husk.position().distanceTo(from));
            check(player.getHealth() > 7, "its life goes nowhere: " + player.getHealth());
            // Away from the hands it is free.
            husk.setPos(husk.position().add(0, 6, 0));
        });
        helper.runAfterDelay(73, () -> {
            check(props(helper) == 0, "the bones stay");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_ratman", timeoutTicks = 400)
    public static void ratsBiteAndGo(GameTestHelper helper) {
        // In the middle: off the platform the ground may not be alive, and a rat that is put there never goes.
        var player = join(helper, "ratman", 4, 4);
        var husk = husk(helper, 6, 4);
        check(BreedPowers.use(player), "no rats");
        check(helper.getLevel().getEntitiesOfClass(Minion.class, area(helper), rat -> rat.kind() == Minion.Kind.RAT).size() == 8, "not all the rats came");
        helper.runAfterDelay(80, () -> check(hurt(husk), "they do not bite"));
        helper.runAfterDelay(240, () -> {
            // One the husk killed takes a second to fall.
            check(helper.getLevel().getEntitiesOfClass(Minion.class, area(helper), Minion::isAlive).isEmpty(), "the rats stay");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_lizardman", timeoutTicks = 200)
    public static void theWaveSweepsThemAway(GameTestHelper helper) {
        var player = join(helper, "lizardman", 1, 4);
        var husk = husk(helper, 4, 4);
        helper.setBlock(3, 2, 5, Blocks.FIRE);
        double far = husk.distanceTo(player);
        player.setYRot(-90);
        check(BreedPowers.use(player), "no wave");
        helper.runAfterDelay(25, () -> {
            check(hurt(husk) && husk.distanceTo(player) > far + 3, "it stood: " + husk.distanceTo(player) + " from " + far);
            check(!helper.getBlockState(new BlockPos(3, 2, 5)).is(Blocks.FIRE), "the fire burns on");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_demon", timeoutTicks = 200)
    public static void demonsFallLikeFire(GameTestHelper helper) {
        var player = join(helper, "demon", 2, 4);
        var husk = husk(helper, 5, 4);
        player.setOnGround(true);
        check(BreedPowers.use(player) && player.getDeltaMovement().y > 1, "it did not rise");
        // There is nobody to move this player: it is put in the air and on the ground.
        player.setOnGround(false);
        player.setPos(player.position().add(0, 4, 0));
        helper.runAfterDelay(8, () -> check(BreedPowers.use(player), "it cannot fall sooner"));
        helper.runAfterDelay(10, () -> {
            check(player.getDeltaMovement().y < -1, "it does not fall: " + player.getDeltaMovement());
            player.setPos(player.position().add(0, -4, 0));
            player.setOnGround(true);
        });
        helper.runAfterDelay(13, () -> {
            check(hurt(husk) && husk.isOnFire(), "nothing burnt");
            end(helper, player, husk);
        });
    }

    @GameTest(template = PLATFORM, batch = "power_troll", timeoutTicks = 200)
    public static void trollsTurnToStone(GameTestHelper helper) {
        var player = join(helper, "troll", 4, 4);
        var husk = husk(helper, 6, 4);
        // Who has just joined cannot be hurt for three seconds.
        helper.runAfterDelay(70, () -> {
            check(BreedPowers.use(player) && props(helper) == 2, "no stone");
            player.setHealth(10);
            player.invulnerableTime = 0;
            check(!player.hurt(player.damageSources().mobAttack(husk), 5) && player.getHealth() == 10, "stone bleeds");
        });
        helper.runAfterDelay(80, () -> {
            check(husk.getTarget() == player && !hurt(husk), "nobody minds a rock");
            check(BreedPowers.use(player), "it cannot break out");
        });
        helper.runAfterDelay(82, () -> {
            check(hurt(husk) && player.getHealth() > 10 && props(helper) == 0, "nothing came of it");
            player.invulnerableTime = 0;
            check(player.hurt(player.damageSources().mobAttack(husk), 1), "nothing hurts it any more");
            end(helper, player, husk);
        });
    }

    // ---- what they need

    private static ServerPlayer join(GameTestHelper helper, String race, int x, int z) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-power-" + race.substring(0, 3)));
        become(player, race);
        TestPlayers.moveTo(helper, player, x, 2, z);
        player.setYRot(-90);
        player.setOnGround(true);
        return player;
    }

    private static void become(ServerPlayer player, String race) {
        var identity = new CharacterIdentity("Reynard", id(race), id("warrior"), CharacterAppearance.DEFAULT, Side.GOOD);
        player.setData(ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(1).createCharacter(identity).orElseThrow());
        Medievalrpg.progression().restore(player);
        player.setHealth(player.getMaxHealth());
    }

    /** One that does not walk, burn nor die. It is not spawned, as some then hold a sword, ride a chicken or are small. */
    private static Husk husk(GameTestHelper helper, int x, int z) {
        var husk = EntityType.HUSK.create(helper.getLevel());
        husk.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(x + 0.5, 2, z + 0.5)));
        helper.getLevel().addFreshEntity(husk);
        husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        husk.setHealth(200);
        return husk;
    }

    private static boolean hurt(Husk husk) {
        return husk.getHealth() < husk.getMaxHealth();
    }

    private static AABB area(GameTestHelper helper) {
        return new AABB(helper.absolutePos(new BlockPos(4, 2, 4))).inflate(24);
    }

    private static int props(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(Display.class, area(helper)).size();
    }

    private static void end(GameTestHelper helper, ServerPlayer player, Entity... others) {
        for (var other : others) other.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static void look(ServerPlayer player, Entity at) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, at.getBoundingBox().getCenter());
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
