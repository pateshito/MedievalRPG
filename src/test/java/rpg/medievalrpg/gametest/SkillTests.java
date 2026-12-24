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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.block.GuildBoardBlock;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.ProgressionState;
import rpg.medievalrpg.player.skill.ClassQuests;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.player.skill.SkillState;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModBlocks;
import rpg.medievalrpg.village.StarterSettlement;

import java.util.Optional;
import java.util.UUID;

/** Design block 6: class quests unlock skills, skills are validated and used on the server, passives apply. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class SkillTests {
    private static final String PLATFORM = "rpg_platform";
    private static final ResourceLocation POWER_STRIKE = id("power_strike");
    private static final ResourceLocation WHIRLWIND = id("whirlwind");

    private SkillTests() {}

    @GameTest(template = PLATFORM)
    public static void classQuestUnlocksAndUsesSkill(GameTestHelper helper) {
        var quests = Medievalrpg.quests();
        var skills = Medievalrpg.skills();
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-warrior"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        become(player, "warrior");
        var board = openBoard(helper, player);

        check("level".equals(quests.accept(player, POWER_STRIKE)), "a level 0 player took a level 2 quest");
        setLevel(player, 5);
        check("after".equals(quests.accept(player, WHIRLWIND)), "the second quest was taken before the first");
        check(quests.accept(player, id("arcane_bolt")) != null, "a warrior took a mage quest");
        check(quests.accept(player, POWER_STRIKE) == null, "the first warrior quest was refused");
        check("active".equals(quests.accept(player, POWER_STRIKE)), "the same quest was taken twice");

        for (int i = 0; i < 6; i++) {
            var zombie = EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 6)), MobSpawnType.NATURAL);
            check(zombie != null, "the test zombie did not spawn");
            zombie.hurt(player.damageSources().playerAttack(player), 1_000);
        }
        var progress = SkillService.state(player).quests().get(POWER_STRIKE);
        check(progress != null && progress.progress() == 5, "kills should stop counting at 5, had " + progress);

        TestPlayers.moveTo(helper, player, 4, 2, 4);
        player.teleportTo(player.getX() + 40, player.getY(), player.getZ());
        check("away".equals(quests.turnIn(player, POWER_STRIKE)), "a quest was handed in far from the giver");
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        long funds = Wallet.funds(player);
        int xp = progression(player).xp();
        check(quests.turnIn(player, POWER_STRIKE) == null, "the finished quest could not be handed in");
        var state = SkillService.state(player);
        check(state.knows(POWER_STRIKE) && state.quests().isEmpty(), "handing in did not unlock the skill");
        check(state.slot(0).filter(POWER_STRIKE::equals).isPresent(), "the new active skill was not put on Z");
        check(Wallet.funds(player) == funds + 30, "the reward was not 30 copper");
        check(progression(player).xp() > xp || progression(player).level() > 5, "the reward gave no XP");

        // Use: a zombie straight ahead, two blocks away.
        player.setYRot(0);
        player.setXRot(0);
        var target = EntityType.ZOMBIE.spawn(helper.getLevel(), player.blockPosition().relative(Direction.SOUTH, 2),
                MobSpawnType.NATURAL);
        check(target != null, "the target zombie did not spawn");
        ((Mob) target).setNoAi(true);
        // A natural spawn is sometimes a baby or a chicken jockey, lower than the strike's aim: use a plain adult.
        target.setBaby(false);
        target.stopRiding();
        target.teleportTo(target.getX(), target.getY(), target.getZ());
        float health = target.getHealth();
        double stamina = Medievalrpg.vitals().current(player).stamina();
        check(skills.use(player, 0), "power strike did not work on a zombie in front");
        check(player.getData(rpg.medievalrpg.registry.ModAttachments.MANUAL).done().contains(rpg.medievalrpg.manual.FirstStep.SKILL), "the manual did not tick the skill");
        check(target.getHealth() < health || !target.isAlive(), "power strike did no damage");
        check(Math.abs(Medievalrpg.vitals().current(player).stamina() - (stamina - 6)) < 1e-6, "power strike did not cost 6 stamina");
        check(!skills.use(player, 0), "power strike ignored its cooldown");
        check(!skills.use(player, 1), "an empty slot did something");

        player.getData(ModAttachments.SKILL_COOLDOWNS).clear();
        player.setYRot(180);
        stamina = Medievalrpg.vitals().current(player).stamina();
        check(!skills.use(player, 0), "power strike worked with nothing in front");
        check(Medievalrpg.vitals().current(player).stamina() == stamina, "a failed skill cost stamina");

        skills.equip(player, 1, Optional.of(id("arcane_bolt")));
        check(SkillService.state(player).slot(1).isEmpty(), "a skill of another class was equipped");
        skills.equip(player, 2, Optional.of(POWER_STRIKE));
        check(SkillService.state(player).slot(0).isEmpty() && SkillService.state(player).slot(2).filter(POWER_STRIKE::equals)
                .isPresent(), "equipping did not move the skill to C");

        helper.getLevel().setBlockAndUpdate(board, Blocks.AIR.defaultBlockState());
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void gatherVisitAndPassives(GameTestHelper helper) {
        var quests = Medievalrpg.quests();
        var skills = Medievalrpg.skills();
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-ranger"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        become(player, "ranger");
        setLevel(player, 2);
        openBoard(helper, player);

        // Visit: the destination lies 150–300 blocks away and counts once the player is within 12 blocks.
        var trailcraft = id("trailcraft");
        check(quests.accept(player, trailcraft) == null, "the ranger's first quest was refused");
        var destination = SkillService.state(player).quests().get(trailcraft).destination().orElseThrow();
        double distance = Math.hypot(destination.getX() + 0.5 - player.getX(), destination.getZ() + 0.5 - player.getZ());
        check(distance >= 149 && distance <= 301, "the destination was " + distance + " blocks away");
        check("unfinished".equals(quests.turnIn(player, trailcraft)), "a visit was handed in before going");
        player.setData(ModAttachments.SKILLS, SkillService.state(player).withQuest(trailcraft,
                new SkillState.QuestProgress(0, Optional.of(player.blockPosition().offset(5, 0, 5)))));
        player.tickCount = 10;
        quests.onPlayerTick(new PlayerTickEvent.Post(player));
        check(SkillService.state(player).quests().get(trailcraft).progress() == 1, "reaching the place did not count");
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        check(quests.turnIn(player, trailcraft) == null, "the visit could not be handed in");
        check(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed, "the speed passive did not apply");
        skills.toggle(player, trailcraft, false);
        check(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 1e-9, "turning the passive off kept it");
        skills.toggle(player, trailcraft, true);

        // Gather: the quest takes exactly the goods asked for when handed in.
        setLevel(player, 8);
        player.setData(ModAttachments.SKILLS, SkillService.state(player).unlock(id("hunters_mark")));
        var balm = id("natures_balm");
        check(quests.accept(player, balm) == null, "the gather quest was refused");
        player.getInventory().add(new ItemStack(Items.SWEET_BERRIES, 10));
        check("missing_items".equals(quests.turnIn(player, balm)), "a gather quest was handed in short");
        player.getInventory().add(new ItemStack(Items.SWEET_BERRIES, 10));
        check(quests.turnIn(player, balm) == null, "the gather quest could not be handed in");
        check(player.getInventory().countItem(Items.SWEET_BERRIES) == 4, "the quest did not take exactly 16 berries");

        // Healing scales with Wisdom and heals.
        player.setHealth(5);
        int slot = SkillService.state(player).slots().indexOf(Optional.of(balm));
        check(slot >= 0, "the healing skill was not equipped");
        check(skills.use(player, slot), "the healing skill failed");
        check(player.getHealth() >= 9, "nature's balm should heal at least 4, health is " + player.getHealth());
        check(Medievalrpg.vitals().current(player).mana() < 20, "the healing skill cost no mana");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void damageReductionAndBoardPlacement(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-knight"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        become(player, "knight");
        player.setData(ModAttachments.SKILLS, SkillService.state(player).unlock(id("iron_guard")));
        float before = player.getHealth();
        player.hurt(player.damageSources().fellOutOfWorld(), 10);
        float taken = before - player.getHealth();
        check(Math.abs(taken - 9) < 0.05, "iron guard should cut 10 damage to 9, took " + taken);
        Medievalrpg.skills().toggle(player, id("iron_guard"), false);
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        before = player.getHealth();
        player.hurt(player.damageSources().fellOutOfWorld(), 10);
        check(Math.abs(before - player.getHealth() - 10) < 0.05, "a disabled passive still reduced damage");

        var level = helper.getLevel();
        var entrance = helper.absolutePos(new BlockPos(6, 2, 4));
        var origin = StarterSettlement.placeGuildBoard(level, entrance, Direction.NORTH);
        check(origin != null, "no place was found for the guild board");
        var block = (GuildBoardBlock) ModBlocks.GUILD_BOARD.get();
        for (int column = 0; column < GuildBoardBlock.WIDTH; column++) {
            for (int row = 0; row < GuildBoardBlock.HEIGHT; row++) {
                var state = level.getBlockState(GuildBoardBlock.part(origin, Direction.NORTH, column, row));
                check(state.is(block) && state.getValue(GuildBoardBlock.FACING) == Direction.NORTH
                                && state.getValue(GuildBoardBlock.COLUMN) == column && state.getValue(GuildBoardBlock.ROW) == row,
                        "part " + column + "," + row + " of the guild board is missing or wrong: " + state);
            }
        }
        check(origin.distManhattan(entrance) <= 10, "the guild board is far from the door");
        for (int along = -1; along <= 1; along++) {
            check(!level.getBlockState(entrance.relative(Direction.NORTH).relative(Direction.WEST, along)).is(block),
                    "the guild board blocks the door");
        }
        // Breaking one part takes the whole board down.
        level.destroyBlock(GuildBoardBlock.part(origin, Direction.NORTH, 2, 1), false);
        for (int column = 0; column < GuildBoardBlock.WIDTH; column++) {
            for (int row = 0; row < GuildBoardBlock.HEIGHT; row++) {
                check(!level.getBlockState(GuildBoardBlock.part(origin, Direction.NORTH, column, row)).is(block),
                        "part " + column + "," + row + " survived when the board was broken");
            }
        }
        // A one-block board from an earlier version grows into a whole board where there is room.
        var lone = helper.absolutePos(new BlockPos(4, 2, 7));
        level.setBlockAndUpdate(lone, block.defaultBlockState().setValue(GuildBoardBlock.FACING, Direction.SOUTH));
        check(block.grow(level, lone, level.getBlockState(lone)), "the one-block board did not grow");
        var grown = GuildBoardBlock.origin(level.getBlockState(lone), lone);
        check(level.getBlockState(GuildBoardBlock.part(grown, Direction.SOUTH, GuildBoardBlock.WIDTH - 1, GuildBoardBlock.HEIGHT - 1)).is(block),
                "the grown board is not 3x2");
        level.destroyBlock(lone, false);
        TestPlayers.leave(player);
        helper.succeed();
    }

    /**
     * Every skill of the catalog is wired to the game: its icon, mob effect, attribute and quest target exist, each
     * attribute passive changes its attribute, and each active skill takes effect on a zombie in front of the caster.
     */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void everySkillIsWiredAndUsable(GameTestHelper helper) {
        var catalog = SkillService.catalog();
        for (var skill : catalog.list()) {
            String name = skill.id().getPath();
            check(BuiltInRegistries.ITEM.containsKey(skill.icon()), name + ": unknown icon " + skill.icon());
            var effect = skill.effect();
            if (effect.type().equals("attribute")) {
                var attribute = ResourceLocation.tryParse(effect.target().orElseThrow());
                check(attribute != null && BuiltInRegistries.ATTRIBUTE.containsKey(attribute), name + ": unknown attribute");
            } else if (skill.active() && effect.target().isPresent() && !effect.type().startsWith("robot_")) {
                check(SkillService.mobEffect(effect.target().get()).isPresent(), name + ": unknown mob effect");
            }
            var objective = skill.quest().objective();
            if (!objective.tag() && !objective.type().equals("visit")
                    && objective.target().filter("monster"::equals).isEmpty()
                    && !(objective.type().equals("kill") && rpg.medievalrpg.stronghold.Foes.role(objective.targetId()))) {
                var target = ResourceLocation.parse(objective.targetId());
                check(objective.type().equals("kill") ? BuiltInRegistries.ENTITY_TYPE.containsKey(target)
                        : BuiltInRegistries.ITEM.containsKey(target), name + ": unknown quest target " + target);
            }
        }

        var skills = Medievalrpg.skills();
        var archetypes = new java.util.LinkedHashSet<ResourceLocation>();
        catalog.list().forEach(skill -> archetypes.add(skill.archetype()));
        for (var archetype : archetypes) {
            var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-" + archetype.getPath()));
            become(player, archetype.getPath());
            var state = SkillService.state(player);
            for (var skill : catalog.of(archetype)) state = state.unlock(skill.id());
            player.setData(ModAttachments.SKILLS, state);
            skills.applyPassives(player);
            // An engineer works on a robot: one with some damage and little steam, so that there is something to do.
            var robot = archetype.getPath().equals("engineer") ? RobotTests.beside(helper, player) : null;
            for (var skill : catalog.of(archetype)) {
                String name = skill.id().getPath();
                if (skill.effect().type().equals("attribute")) {
                    var attribute = BuiltInRegistries.ATTRIBUTE.getHolder(
                            ResourceLocation.parse(skill.effect().target().orElseThrow())).orElseThrow();
                    var instance = player.getAttribute(attribute);
                    check(instance != null && instance.hasModifier(SkillService.modifierId(skill.id())),
                            name + ": the attribute passive did not apply");
                }
                if (!skill.active()) continue;
                TestPlayers.moveTo(helper, player, 4, 2, 4);
                if (robot != null) RobotTests.wearOut(robot, player);
                // The whistle is for calling the robot from outside.
                if (skill.effect().type().equals("robot_call")) player.stopRiding();
                player.setYRot(0);
                player.setXRot(0);
                player.setData(ModAttachments.VITALS, rpg.medievalrpg.player.progression.Vitals.FULL);
                player.getData(ModAttachments.SKILL_COOLDOWNS).clear();
                var zombie = EntityType.ZOMBIE.spawn(helper.getLevel(), player.blockPosition().relative(Direction.SOUTH, 2),
                        MobSpawnType.NATURAL);
                check(zombie != null, "the target zombie did not spawn");
                zombie.setNoAi(true);
                zombie.setBaby(false);
                zombie.stopRiding();
                zombie.teleportTo(zombie.getX(), zombie.getY(), zombie.getZ());
                player.setData(ModAttachments.SKILLS, SkillService.state(player).equip(0, Optional.of(skill.id())));
                rpg.medievalrpg.special.SpecialTests.ready(helper, player, skill.id(), zombie);
                check(skills.use(player, 0), name + " did not take effect");
                zombie.discard();
            }
            if (robot != null) robot.discard();
            TestPlayers.leave(player);
        }
        helper.succeed();
    }

    private static BlockPos openBoard(GameTestHelper helper, ServerPlayer player) {
        var board = helper.absolutePos(new BlockPos(2, 2, 2));
        // A part that is not the bottom-left one never grows into a whole board, which would stand in the way here.
        helper.getLevel().setBlockAndUpdate(board, ModBlocks.GUILD_BOARD.get().defaultBlockState()
                .setValue(GuildBoardBlock.COLUMN, 1));
        Medievalrpg.quests().open(player, new ClassQuests.Giver(Optional.empty(), Optional.of(board)), "");
        return board;
    }

    private static void become(ServerPlayer player, String archetype) {
        var identity = new CharacterIdentity("Aldric", ResourceLocation.parse("medievalrpg:human"), id(archetype));
        var updated = player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity);
        check(updated.isPresent(), "the character could not be created");
        player.setData(ModAttachments.PLAYER_PROFILE, updated.orElseThrow());
    }

    private static void setLevel(ServerPlayer player, int level) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var state = profile.progression().orElseThrow();
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(new ProgressionState(level, 0,
                state.earnedPoints(), state.revision(), state.invested())));
    }

    private static ProgressionState progression(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).progression().orElseThrow();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
