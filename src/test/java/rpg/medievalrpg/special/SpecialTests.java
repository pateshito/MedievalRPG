package rpg.medievalrpg.special;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.Vitals;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Optional;
import java.util.UUID;

/** What only the special classes can do. Those whose creatures or totems look for monsters by themselves have their own batch, not to go for those of the others. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class SpecialTests {
    private static final String PLATFORM = "rpg_platform";

    private SpecialTests() {}

    /** Gives {@code player} what {@code skill} needs to do something to {@code target}: a corpse, a risen, a rune... For the tests of all skills. */
    public static void ready(GameTestHelper helper, ServerPlayer player, ResourceLocation skill, LivingEntity target) {
        var effect = SkillService.catalog().skill(skill).orElseThrow().effect();
        switch (effect.type()) {
            case "raise", "minion_burst" -> corpse(helper, player, effect.type().equals("minion_burst"));
            case "minion_buff", "minion_heal", "minion_strike" -> {
                if (Specials.is(player, Specials.NECROMANCER)) corpse(helper, player, true);
                else check(Beasts.call(player), "the beast did not come");
            }
            case "trigger" -> {
                switch (effect.kind().orElseThrow()) {
                    case "plague" -> Plague.infect(player, target, 5);
                    case "rune" -> Fixture.set(player, FixtureKind.RUNE_FIRE, effect("fire_rune"), 1, player.position());
                    default -> Fixture.set(player, FixtureKind.TOTEM_HEAL, effect("healing_totem"), 1, player.position());
                }
            }
            default -> {}
        }
    }

    private static void corpse(GameTestHelper helper, ServerPlayer player, boolean raised) {
        var zombie = zombie(helper, 2, 6);
        Graves.bury(player, zombie);
        zombie.discard();
        if (raised) check(Graves.raise(player, effect("raise_dead"), 2), "nobody was raised");
    }

    @GameTest(template = PLATFORM, batch = "special_necromancer", timeoutTicks = 240)
    public static void necromancersRaiseTheFallen(GameTestHelper helper) {
        var player = join(helper, "undead", "necromancer", "raise_dead", "corpse_burst");
        check(!use(player, "raise_dead"), "somebody was raised where nobody had fallen");
        var husk = EntityType.HUSK.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 5)), MobSpawnType.COMMAND);
        husk.hurt(player.damageSources().playerAttack(player), 1000);
        check(Graves.fallen(player) == 1, "the fallen was not remembered");
        check(use(player, "raise_dead"), "the fallen did not rise");
        var risen = Graves.risen(player);
        check(risen.size() == 1 && risen.getFirst().form().getString("id").equals("minecraft:husk") && risen.getFirst().getMaxHealth() > 10, "it did not rise as what it was: " + risen);
        check(!risen.getFirst().hurt(player.damageSources().playerAttack(player), 5), "its master hurt it");
        // No more than two at once: the oldest goes back.
        for (int i = 0; i < 2; i++) corpse(helper, player, true);
        check(Graves.risen(player).size() == 2, "there are " + Graves.risen(player).size() + " risen, not two");
        // A soldier of the side of its master is no enemy.
        var soldier = rpg.medievalrpg.stronghold.Strongholds.type(rpg.medievalrpg.stronghold.Faction.UNDEAD).spawn(helper.getLevel(), helper.absolutePos(new BlockPos(1, 2, 1)), MobSpawnType.COMMAND);
        check(!Blows.threatens(player, soldier), "the risen of the Legion go for its soldiers");
        soldier.discard();
        var victim = zombie(helper, 6, 6);
        victim.setNoAi(true);
        helper.succeedWhen(() -> {
            check(victim.getHealth() < victim.getMaxHealth(), "the risen did not fight");
            check(victim.getKillCredit() == player, "the kill would not be of the necromancer");
            for (var minion : Graves.risen(player)) minion.moveTo(victim.position());
            float before = victim.getHealth();
            check(use(player, "corpse_burst") && (victim.getHealth() < before || !victim.isAlive()) && Graves.risen(player).isEmpty(), "the risen did not burst");
            victim.discard();
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM, batch = "special", timeoutTicks = 240)
    public static void thePlagueSpreads(GameTestHelper helper) {
        var player = join(helper, "ratman", "plague_alchemist", "plague_flask", "burst_pustules");
        var first = zombie(helper, 4, 7);
        var second = zombie(helper, 6, 7);
        var cow = EntityType.COW.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 7)), MobSpawnType.COMMAND);
        first.setNoAi(true);
        second.setNoAi(true);
        cow.setNoAi(true);
        check(!use(player, "burst_pustules"), "the plague burst in nobody");
        Plague.infect(player, first, 8);
        helper.succeedWhen(() -> {
            check(Plague.sick(second), "the plague did not jump");
            check(second.getHealth() < second.getMaxHealth() && first.getHealth() < first.getMaxHealth(), "the plague does not hurt");
            check(!Plague.sick(cow) && cow.getHealth() == cow.getMaxHealth(), "a cow caught it");
            check(use(player, "plague_flask"), "the flask was not thrown");
            float before = first.getHealth();
            check(use(player, "burst_pustules") && (first.getHealth() < before || !first.isAlive()), "it did not burst in the sick");
            first.discard();
            second.discard();
            cow.discard();
            TestPlayers.leave(player);
            check(Plague.sick(player) == 0, "the plague outlived its alchemist");
        });
    }

    @GameTest(template = PLATFORM, batch = "special_beast", timeoutTicks = 240)
    public static void beastsBondFightAndGrow(GameTestHelper helper) {
        var player = join(helper, "beastfolk", "beast_master", "call_beast", "wild_bond", "savage_leap");
        var fox = EntityType.FOX.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 6)), MobSpawnType.COMMAND);
        fox.setNoAi(true);
        player.setXRot(25);
        check(use(player, "call_beast") && fox.isRemoved(), "the fox was not taken");
        var beast = Beasts.of(player);
        check(beast != null && Beasts.bond(player).species().filter(Species.FOX::equals).isPresent() && beast.species == Species.FOX, "the fox is not the companion");
        // It takes a part of what its master gets.
        player.hurt(player.damageSources().fellOutOfWorld(), 10);
        check(Math.abs(player.getMaxHealth() - player.getHealth() - 8.5F) < 0.05F && beast.getHealth() < beast.getMaxHealth(), "the beast did not share the blow: " + player.getHealth() + ", " + beast.getHealth());
        // Also of one right after another.
        float shared = beast.getHealth();
        check(Beasts.guard(player, 4) < 4 && beast.getHealth() < shared, "the beast let the second blow through");
        float hurt = beast.getHealth();
        Beasts.tend(player, beast, new ItemStack(Items.COOKED_BEEF));
        check(beast.getHealth() > hurt || hurt == beast.getMaxHealth(), "food did not heal it");
        // It learns from the kills of its master.
        double strength = beast.getAttributeValue(Attributes.ATTACK_DAMAGE);
        for (int i = 0; i < 4; i++) zombie(helper, 6, 6).hurt(player.damageSources().playerAttack(player), 1000);
        check(Beasts.bond(player).level() > 1 && beast.getAttributeValue(Attributes.ATTACK_DAMAGE) > strength, "it did not grow: " + Beasts.bond(player));
        var saved = Bond.CODEC.encodeStart(NbtOps.INSTANCE, Beasts.bond(player)).getOrThrow();
        check(Bond.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(Beasts.bond(player)), "the bond does not survive saving");
        // Sent to rest and called again.
        player.setXRot(0);
        player.setShiftKeyDown(true);
        check(use(player, "call_beast") && Beasts.of(player) == null && !Beasts.bond(player).out(), "it did not go to rest");
        player.setShiftKeyDown(false);
        check(use(player, "call_beast") && Beasts.of(player) != null, "it did not come back");
        var victim = zombie(helper, 4, 7);
        victim.setNoAi(true);
        check(use(player, "savage_leap"), "it did not leap");
        helper.succeedWhen(() -> {
            check(victim.getHealth() < victim.getMaxHealth() || !victim.isAlive(), "the leap did not hurt");
            var fighter = Beasts.of(player);
            check(fighter != null, "the beast is lost");
            fighter.kill();
            check(Beasts.bond(player).back() > helper.getLevel().getGameTime() && !use(player, "call_beast"), "a fallen beast came at once");
            var other = EntityType.WOLF.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 6)), MobSpawnType.COMMAND);
            other.setNoAi(true);
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, other.getEyePosition());
            check(!use(player, "call_beast") && !other.isRemoved(), "another animal takes the place of a fallen beast at once");
            other.discard();
            victim.discard();
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM, batch = "special", timeoutTicks = 200)
    public static void colossiThrowRocksAndEnemies(GameTestHelper helper) {
        var player = join(helper, "giant", "colossus", "hurl_rock", "seize", "earth_wave");
        var held = zombie(helper, 4, 6);
        var from = held.position();
        check(use(player, "seize"), "nobody was grabbed");
        check(held.getDeltaMovement().length() > 0.8 && held.getHealth() == held.getMaxHealth(), "it was not thrown");
        var stage = new int[]{0};
        var target = new Zombie[1];
        helper.succeedWhen(() -> {
            if (stage[0] == 0) {
                check(held.getHealth() < held.getMaxHealth(), "the landing did not hurt");
                check(held.distanceToSqr(from) > 2, "it did not fly");
                held.discard();
                target[0] = zombie(helper, 4, 7);
                target[0].setNoAi(true);
                check(use(player, "earth_wave"), "no wave");
                stage[0]++;
            }
            if (stage[0] == 1) {
                check(target[0].getHealth() < target[0].getMaxHealth(), "the wave did not reach it");
                target[0].setHealth(target[0].getMaxHealth());
                target[0].invulnerableTime = 0;
                check(use(player, "hurl_rock"), "no rock");
                stage[0]++;
            }
            check(target[0].getHealth() < target[0].getMaxHealth(), "the rock did not hit");
            target[0].discard();
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM, batch = "special", timeoutTicks = 200)
    public static void runesStandAndShatter(GameTestHelper helper) {
        var player = join(helper, "dwarf", "rune_guardian", "fire_rune", "ward_rune", "shatter_runes");
        var target = zombie(helper, 4, 6);
        target.setNoAi(true);
        check(!use(player, "shatter_runes"), "runes that are not there broke");
        check(use(player, "ward_rune") && use(player, "fire_rune"), "the runes were not set");
        var ward = Fixture.of(player, FixtureKind.Family.RUNE).getFirst();
        helper.runAfterDelay(30, () -> {
            check(player.hasEffect(MobEffects.DAMAGE_RESISTANCE) && !target.hasEffect(MobEffects.DAMAGE_RESISTANCE), "the ward does not shelter its side");
            check(target.getHealth() < target.getMaxHealth() && target.isOnFire(), "the fire rune does not burn");
            check(player.getHealth() == player.getMaxHealth(), "the rune hurt who set it");
            check(use(player, "fire_rune"), "the third rune was refused");
            check(Fixture.count(player, FixtureKind.Family.RUNE) == 2 && ward.isRemoved(), "the oldest rune should have gone");
            target.setHealth(target.getMaxHealth());
            check(use(player, "shatter_runes") && Fixture.count(player, FixtureKind.Family.RUNE) == 0, "the runes did not break");
            check(target.getHealth() < target.getMaxHealth() || !target.isAlive(), "breaking runes hurt nobody");
            target.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    /** Which blow of Better Combat it is the turn of; only with it installed. */
    private static void turn(ServerPlayer player, int blow) {
        try {
            player.getClass().getMethod("setComboCount", int.class).invoke(player, blow);
        } catch (ReflectiveOperationException wrong) {
            throw new net.minecraft.gametest.framework.GameTestAssertException(wrong.toString());
        }
    }

    @GameTest(template = PLATFORM, batch = "special", timeoutTicks = 200)
    public static void dancersCountTheirSteps(GameTestHelper helper) {
        var player = join(helper, "elf", "moon_dancer", "twin_cuts", "waning_cut");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
        var target = zombie(helper, 4, 6);
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        target.setHealth(500);
        check(Dance.weapon(player.getOffhandItem()) == 5, "an iron sword adds " + Dance.weapon(player.getOffhandItem()));
        // Each hand strikes with what it holds, and so with its runes, its edge and its essences.
        var struck = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent> listener = event -> {
            // Zombies also burn in the sun.
            if (event.getEntity() == target && event.getSource().getEntity() == player) struck.add(Dance.striking(player));
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.NORMAL, false, net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, listener);
        target.hurt(player.damageSources().playerAttack(player), 4);
        float after = target.getHealth();
        check(Dance.steps(player) == 1, "a blow is a step");
        helper.runAfterDelay(8, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
            if (rpg.medievalrpg.arsenal.BothHands.takeTurns(player)) {
                // Better Combat strikes with one hand and then with the other: nothing follows a blow by itself.
                check(struck.size() == 1 && Dance.other(player) == 1, "two blows for one: " + struck);
                turn(player, 1);
                check(Dance.other(player) >= 1.35, "the other hand hits " + Dance.other(player) + " times as hard");
                turn(player, 0);
            } else check(struck.size() == 2 && struck.get(0) == player.getMainHandItem() && struck.get(1) == player.getOffhandItem(), "a blow with the weapon of the wrong hand: " + struck);
            if (!rpg.medievalrpg.arsenal.BothHands.takeTurns(player)) check(target.getHealth() < after && Dance.steps(player) == 2, "the other hand did not strike");
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), 4);
        });
        helper.runAfterDelay(12, () -> check(use(player, "twin_cuts"), "no cuts"));
        helper.runAfterDelay(30, () -> {
            check(Dance.steps(player) == Dance.most(player), "the dance should be full: " + Dance.steps(player));
            check(Dance.harder(player) > 1.19, "steps do not make blows harder");
            float before = target.getHealth();
            check(use(player, "waning_cut") && target.getHealth() < before, "the finishing cut did not hurt");
            check(Dance.steps(player) <= 1, "the finishing cut did not spend the steps");
            target.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = "special_totems", timeoutTicks = 200)
    public static void totemsHealAndStrike(GameTestHelper helper) {
        var player = join(helper, "orc", "totem_shaman", "healing_totem", "storm_totem", "spirit_pulse");
        player.setHealth(4);
        var target = zombie(helper, 4, 7);
        target.setNoAi(true);
        check(use(player, "healing_totem") && use(player, "storm_totem"), "the totems were not planted");
        helper.runAfterDelay(50, () -> {
            check(player.getHealth() > 5, "the totem does not heal: " + player.getHealth());
            check(target.getHealth() < target.getMaxHealth() || !target.isAlive(), "the storm strikes nobody");
            float before = player.getHealth();
            check(use(player, "spirit_pulse") && player.getHealth() > before, "the totems did not act at once");
            check(Fixture.count(player, FixtureKind.Family.TOTEM) == 2, "a totem fell");
            target.discard();
            var totem = Fixture.of(player, FixtureKind.Family.TOTEM).getFirst();
            TestPlayers.leave(player);
            check(totem.isRemoved() && Fixture.count(player, FixtureKind.Family.TOTEM) == 0, "a totem outlives its shaman");
            check(Specials.gauge(player).values().size() == 2, "the gauge of the shaman is not two numbers");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, batch = "special", timeoutTicks = 200)
    public static void huntersMarkOilAndTrap(GameTestHelper helper) {
        var player = join(helper, "human", "monster_hunter", "mark_prey", "silver_oil", "snare_trap");
        var target = zombie(helper, 4, 7);
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        target.setHealth(500);
        float plain = blow(player, target);
        check(use(player, "mark_prey") && Hunt.marked(player, target) && target.hasEffect(MobEffects.GLOWING), "it was not marked");
        float marked = blow(player, target);
        check(marked > plain * 1.05, "the mark adds nothing: " + plain + ", " + marked);
        check(use(player, "silver_oil") && Hunt.oiled(player) == 40, "no oil");
        check(blow(player, target) > marked + 4, "silver does nothing to the undead");
        check(use(player, "snare_trap"), "no trap");
        var trap = Fixture.of(player, FixtureKind.Family.TRAP).getFirst();
        helper.runAfterDelay(25, () -> {
            check(!trap.isRemoved(), "the trap went off alone");
            target.moveTo(trap.position());
            helper.runAfterDelay(3, () -> {
                check(trap.isRemoved() && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the trap did not hold it");
                target.discard();
                TestPlayers.leave(player);
                helper.succeed();
            });
        });
    }

    // ---- helpers

    private static float blow(ServerPlayer player, LivingEntity target) {
        // The lowest of some: one in twenty is a critical hit.
        float least = Float.MAX_VALUE;
        for (int n = 0; n < 5; n++) {
            target.invulnerableTime = 0;
            float before = target.getHealth();
            target.hurt(player.damageSources().playerAttack(player), 10);
            least = Math.min(least, before - target.getHealth());
        }
        return least;
    }

    private static Zombie zombie(GameTestHelper helper, int x, int z) {
        var zombie = EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), MobSpawnType.COMMAND);
        check(zombie != null, "the zombie did not spawn");
        zombie.setBaby(false);
        zombie.stopRiding();
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) zombie.setItemSlot(slot, ItemStack.EMPTY);
        ((Mob) zombie).setPersistenceRequired();
        return zombie;
    }

    private static rpg.medievalrpg.player.skill.SkillCatalog.Effect effect(String skill) {
        return SkillService.catalog().skill(id(skill)).orElseThrow().effect();
    }

    private static boolean use(ServerPlayer player, String skill) {
        player.setData(ModAttachments.VITALS, Vitals.FULL);
        player.getData(ModAttachments.SKILL_COOLDOWNS).clear();
        player.setData(ModAttachments.SKILLS, SkillService.state(player).equip(0, Optional.of(id(skill))));
        return Medievalrpg.skills().use(player, 0);
    }

    private static ServerPlayer join(GameTestHelper helper, String race, String archetype, String... skills) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-special"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var identity = new CharacterIdentity("Aldric", id(race), id(archetype)).withSide(race.equals("undead") ? rpg.medievalrpg.player.character.Side.EVIL : rpg.medievalrpg.player.character.Side.GOOD);
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        var state = SkillService.state(player);
        for (var skill : skills) state = state.unlock(id(skill));
        player.setData(ModAttachments.SKILLS, state);
        Medievalrpg.skills().applyPassives(player);
        player.setHealth(player.getMaxHealth());
        player.setYRot(0);
        player.setXRot(0);
        return player;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
