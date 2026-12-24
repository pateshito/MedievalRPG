package rpg.medievalrpg.king;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.npc.NpcGuilds;
import rpg.medievalrpg.npc.NpcIdentity;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.ProgressionState;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.player.skill.SkillState;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.stronghold.Strongholds;
import rpg.medievalrpg.village.RoyalHall;
import rpg.medievalrpg.village.TestCapital;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The road to the king: pass, hall, duel, quests, trust and the ultimate skill. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class RoyalTests {
    private static final String PLATFORM = "rpg_platform";

    private RoyalTests() {}

    // ---- pass

    @GameTest(template = PLATFORM)
    public static void thePassIsEarnedAndPersonal(GameTestHelper helper) {
        var level = helper.getLevel();
        var royal = Medievalrpg.royal();
        var profile = new GameProfile(UUID.randomUUID(), "rpg-courtier");
        var player = join(helper, profile, "warrior", 10);
        var other = join(helper, new GameProfile(UUID.randomUUID(), "rpg-stranger"), "mage", 10);
        var center = helper.absolutePos(new BlockPos(4, 1, 4));
        TestCapital.during(level, center, () -> {
            check(!RoyalQuests.mayEnter(player, center), "the tower let in someone without the pass");
            check("away".equals(royal.accept(player, "royal_pass")), "the pass was given by nobody");
            var master = rpg.medievalrpg.npc.TestVillagers.spawn(level, helper.absolutePos(new BlockPos(5, 2, 4)));
            RoyalQuests.open(player, master);
            check("rank".equals(royal.accept(player, "royal_pass")), "the pass was offered to someone without guild rank");
            NpcGuilds.setReputation(player, 299);
            check("rank".equals(royal.accept(player, "royal_pass")), "rank C was enough");
            NpcGuilds.setReputation(player, 300);
            NpcLaw.crime(level, player, center, NpcLaw.WANTED, "assault");
            check("wanted".equals(royal.accept(player, "royal_pass")), "an outlaw was offered the pass");
            clearName(level, player, center);
            check(royal.accept(player, "royal_pass") == null, "a member of rank B was refused");
            check("active".equals(royal.accept(player, "royal_pass")), "the same quest was taken twice");
            check("unfinished".equals(royal.turnIn(player)), "the pass was given for nothing");
            for (int i = 0; i < 41; i++) kill(helper, player, EntityType.ZOMBIE);
            check(RoyalQuests.state(player).quest().orElseThrow().step(0) == 40, "kills must be counted up to forty");
            check(RoyalQuests.state(other).equals(RoyalState.EMPTY), "another player's progress changed");
            check("missing_items".equals(royal.turnIn(player)), "the gold was not asked for");
            player.getInventory().add(new ItemStack(Items.GOLD_INGOT, 20));
            long funds = Wallet.funds(player);
            check(royal.turnIn(player) == null, "the finished quest could not be handed in");
            check(player.getInventory().countItem(Items.GOLD_INGOT) == 4, "exactly sixteen ingots must be taken");
            check(Wallet.funds(player) == funds + KingCatalog.get().pass().copper(), "the copper was not paid");
            check(RoyalQuests.mayEnter(player, center) && !RoyalQuests.mayEnter(other, center), "the pass must open the tower to its owner alone");
            check("has_pass".equals(royal.accept(player, "royal_pass")), "the pass was offered twice");
            NpcLaw.crime(level, player, center, NpcLaw.WANTED, "assault");
            check(!RoyalQuests.mayEnter(player, center), "an outlaw was let in");
            clearName(level, player, center);
            check(RoyalQuests.mayEnter(player, center), "the pass must be good again once the fine is paid");
            master.discard();
        });
        TestPlayers.leave(player);
        // Out and in again: read back from the player's file.
        var back = TestPlayers.join(helper, profile);
        check(RoyalQuests.state(back).pass(), "the pass was lost on logging out");
        TestPlayers.leave(back);
        TestPlayers.leave(other);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void progressIsKeptInFull(GameTestHelper helper) {
        var state = new RoyalState(true, true, 7, 63, Optional.of(new RoyalState.Active("swamp_coven", List.of(3))), java.util.Map.of("night_watch", 5L));
        var saved = RoyalState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, state).getOrThrow();
        check(RoyalState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow().equals(state), "the state changed when saved");
        check(state.daysLeft("night_watch", 6) == 2 && state.daysLeft("night_watch", 8) == 0 && state.daysLeft("road_wardens", 6) == 0,
                "days before a quest is offered again");
        var data = new KingData();
        data.identity = who("elf");
        data.entity = UUID.randomUUID();
        data.hall = true;
        var loaded = KingData.load(data.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        check(loaded.identity.equals(data.identity) && loaded.entity.equals(data.entity) && loaded.hall, "the king was lost when saved");
        helper.succeed();
    }

    // ---- the king and his hall

    @GameTest(template = PLATFORM)
    public static void theKingIsTallerThanHisPeople(GameTestHelper helper) {
        for (var race : CharacterCatalog.loadBuiltIn().races().entrySet()) {
            var identity = new NpcIdentity("Test", race.getKey(), "reserved", false, 40, Optional.empty());
            var king = Medievalrpg.king().spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)), identity);
            check(king != null && King.is(king), "no king of race " + race.getKey());
            double average = race.getValue().standingScale();
            check(king.getAttributeValue(Attributes.SCALE) > average * 1.3, "the king is no taller than any " + race.getKey());
            check(king.getMaxHealth() == King.HEALTH, "the king has the health of a villager");
            king.discard();
        }
        helper.succeed();
    }

    /** The stair of the tower ends in the hall, whoever climbs it can walk to the king, and he comes once and stays one. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void theHallIsReachedByTheStair(GameTestHelper helper) {
        var level = helper.getLevel();
        // Far above the other tests, which share this ground.
        var center = helper.absolutePos(new BlockPos(4, 30, 4));
        int base = center.getY() + 3;
        for (int k = 140; k < 202; k++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            double r = Math.sqrt(dx * dx + dz * dz), angle = Math.PI / 2 + k * Math.PI / 9;
            if (r < 0.9 || r > 3.4 || Math.abs(Math.IEEEremainder(Math.atan2(dz, dx) - angle, Math.PI * 2)) > Math.PI / 12) continue;
            level.setBlockAndUpdate(new BlockPos(center.getX() + dx, base + k / 2, center.getZ() + dz), Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE, k % 2 == 0 ? SlabType.BOTTOM : SlabType.TOP));
        }
        for (int h = 70; h < 104; h++) level.setBlockAndUpdate(new BlockPos(center.getX(), base + h, center.getZ()), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        // One of the chests the old floors had, never opened.
        var chest = center.offset(4, 90, 4);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((net.minecraft.world.RandomizableContainer) level.getBlockEntity(chest)).setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON);
        RoyalHall.build(level, center);
        check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(chest).inflate(8)).isEmpty(), "the old chests spilt their loot");
        var post = RoyalHall.post(center);
        check(level.getBlockState(post).isAir() && level.getBlockState(post.above(3)).isAir(), "the king has no room to stand");
        check(level.getBlockState(post.below()).isSolid(), "the king has no floor under him");
        var plan = snapshot(level, center);
        RoyalHall.build(level, center);
        check(plan.equals(snapshot(level, center)), "building the hall twice gave another hall");
        helper.runAfterDelay(5, () -> {
            // The top of the tower may be over a chunk that the ground of the test does not keep loaded.
            level.getChunk(post);
            var climber = EntityType.HUSK.spawn(level, stairStep(center, base, 148), MobSpawnType.COMMAND);
            climber.setBaby(false);
            climber.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(64);
            climber.setOnGround(true);
            var path = climber.getNavigation().createPath(post, 1);
            check(path != null && path.canReach(), "the stair does not lead to the king: from " + climber.position() + " to " + (path == null ? null : path.getEndNode()));
            climber.discard();
            TestCapital.during(level, center, () -> {
                var king = Medievalrpg.king();
                king.ensure(level, center);
                king.ensure(level, center);
                var kings = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(post).inflate(12), King::is);
                check(kings.size() == 1, "there are " + kings.size() + " kings");
                var identity = KingData.get(level).identity;
                kings.getFirst().discard();
                king.ensure(level, center);
                kings = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(post).inflate(12), King::is);
                check(kings.size() == 1 && KingData.get(level).identity.equals(identity), "the king who comes back must be the same one");
                kings.getFirst().discard();
            });
            for (int dy = 65; dy <= 118; dy++) for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
                level.setBlock(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            helper.succeed();
        });
    }

    private static BlockPos stairStep(BlockPos center, int base, int step) {
        double angle = Math.PI / 2 + step * Math.PI / 9;
        return new BlockPos(center.getX() + (int) Math.round(Math.cos(angle) * 2.4), base + step / 2 + 1, center.getZ() + (int) Math.round(Math.sin(angle) * 2.4));
    }

    private static List<String> snapshot(net.minecraft.server.level.ServerLevel level, BlockPos center) {
        var blocks = new java.util.ArrayList<String>();
        for (var pos : BlockPos.betweenClosed(center.offset(-8, 80, -8), center.offset(8, 116, 8))) {
            // The banners take turns by chance; what matters is that one hangs there.
            blocks.add(level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.AbstractBannerBlock ? "banner" : level.getBlockState(pos).toString());
        }
        return blocks;
    }

    // ---- the duel

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void woundingTheKingWinsTheDuel(GameTestHelper helper) {
        var royal = Medievalrpg.royal();
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-duelist"), "warrior", 29);
        var king = king(helper);
        check("away".equals(royal.duel(player)), "a duel without having spoken to the king");
        RoyalQuests.open(player, king);
        check("not_approved".equals(royal.accept(player, "road_wardens")), "the king gave a quest before the duel");
        check("level".equals(royal.duel(player)), "level 29 was enough");
        setLevel(player, 30);
        check(royal.duel(player) == null, "the king refused the duel");
        check(King.busy(king) && King.fighting(player), "the duel did not start");
        check("busy".equals(royal.duel(player)), "two duels at once");
        king.hurt(player.damageSources().playerAttack(player), 60);
        check(king.getHealth() < king.getMaxHealth(), "the king cannot be wounded in the duel");
        king.invulnerableTime = 0;
        king.hurt(player.damageSources().playerAttack(player), 5_000);
        check(king.isAlive() && king.getHealth() >= 1, "the king died");
        helper.succeedWhen(() -> {
            helper.assertTrue(RoyalQuests.state(player).approved(), "the king has not approved of the player");
            helper.assertTrue(!King.busy(king) && king.getHealth() == king.getMaxHealth(), "the duel did not end");
            helper.assertTrue("approved".equals(royal.duel(player)), "a second duel after winning");
            king.discard();
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void losingTheDuelKillsNobody(GameTestHelper helper) {
        var royal = Medievalrpg.royal();
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-loser"), "warrior", 30);
        var king = king(helper);
        RoyalQuests.open(player, king);
        check(royal.duel(player) == null, "the king refused the duel");
        helper.runAfterDelay(70, () -> {
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().mobAttack(king), 1_000);
            check(player.isAlive() && player.getHealth() >= 1, "the player died in the duel");
        });
        helper.runAfterDelay(75, () -> {
            check(!King.busy(king), "the duel did not end");
            check(!RoyalQuests.state(player).approved(), "the king approved of someone he beat");
            check("tomorrow".equals(royal.duel(player)), "two duels in one day");
            RoyalQuests.change(player, RoyalQuests.state(player).withDuelDay(RoyalQuests.today(player) - 1));
            check(royal.duel(player) == null, "the king refused a duel the next day");
            // Leaving the hall is losing.
            player.teleportTo(player.getX(), player.getY() + 40, player.getZ());
            player.setNoGravity(true);
        });
        helper.runAfterDelay(160, () -> {
            check(!King.busy(king) && !RoyalQuests.state(player).approved(), "running away did not lose the duel");
            king.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    /** Neither logging out nor a king who is no longer there leaves a duel behind, which would be won by time and spare its player any death. */
    @GameTest(template = PLATFORM, timeoutTicks = 160)
    public static void aDuelDoesNotOutliveThoseWhoFight(GameTestHelper helper) {
        var royal = Medievalrpg.royal();
        var profile = new GameProfile(UUID.randomUUID(), "rpg-quitter");
        var player = join(helper, profile, "warrior", 30);
        var king = king(helper);
        RoyalQuests.open(player, king);
        check(royal.duel(player) == null, "the king refused the duel");
        TestPlayers.leave(player);
        check(!King.busy(king), "the duel goes on without its player");
        var back = TestPlayers.join(helper, profile);
        TestPlayers.moveTo(helper, back, 4, 2, 4);
        check(!King.fighting(back) && !RoyalQuests.state(back).approved(), "the duel waited for its player");
        RoyalQuests.change(back, RoyalQuests.state(back).withDuelDay(RoyalQuests.today(back) - 1));
        RoyalQuests.open(back, king);
        check(royal.duel(back) == null, "the king refused another duel");
        king.discard();
        // Whoever has just come in cannot be hurt for three seconds.
        helper.runAfterDelay(70, () -> {
            check(!King.fighting(back) && !RoyalQuests.state(back).approved(), "the duel goes on without the king");
            back.invulnerableTime = 0;
            back.hurt(back.damageSources().generic(), 10_000);
            check(!back.isAlive(), "a duel that is over still keeps its player from dying");
            TestPlayers.leave(back);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 1_400)
    public static void lastingAMinuteWinsTheDuel(GameTestHelper helper) {
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-survivor"), "knight", 30);
        var king = king(helper);
        // Nothing hurts it, but the king's blows do land.
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2_000, 9));
        RoyalQuests.open(player, king);
        check(Medievalrpg.royal().duel(player) == null, "the king refused the duel");
        helper.runAfterDelay(1_100, () -> check(King.busy(king), "the duel ended before its time"));
        helper.runAfterDelay(1_230, () -> {
            check(RoyalQuests.state(player).approved(), "lasting a minute was not enough");
            king.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void whoeverAttacksTheKingPaysForIt(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-traitor"), "warrior", 40);
        var king = king(helper);
        var center = helper.absolutePos(new BlockPos(4, 1, 4));
        RoyalQuests.change(player, RoyalQuests.state(player).withPass(true).withApproval(true).withTrust(50));
        helper.runAfterDelay(70, () -> {
            TestCapital.during(level, center, () -> {
                float health = player.getHealth();
                king.hurt(player.damageSources().playerAttack(player), 1_000);
                check(king.getHealth() == king.getMaxHealth(), "the king was wounded outside a duel");
                check(RoyalQuests.state(player).trust() == 50 - King.TRUST_LOST, "the king's trust did not fall");
                check(NpcLaw.notoriety(level, center, player.getUUID()) == NpcLaw.ASSAULT, "it was no crime");
                check(level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL || player.getHealth() < health, "the king did not strike back");
                king.hurt(player.damageSources().playerAttack(player), 1_000);
                check(RoyalQuests.state(player).trust() == 50 - King.TRUST_LOST, "one volley counted as two offences");
                king.hurt(level.damageSources().lava(), 1_000);
                check(king.getHealth() == king.getMaxHealth(), "the king burnt");
                clearName(level, player, center);
            });
            king.discard();
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    // ---- the other side

    private static ServerPlayer legionary(GameTestHelper helper, String name) {
        var player = join(helper, new GameProfile(UUID.randomUUID(), name), "warrior", 30);
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withCharacter(profile.character().orElseThrow().withSide(Side.EVIL)));
        check(Sides.evil(player), "the side is not changed");
        return player;
    }

    private static Lord darkKing(GameTestHelper helper) {
        var king = helper.spawn(Strongholds.lord(LordKind.DARK_KING), new BlockPos(4, 2, 7));
        king.station(king.blockPosition(), 20);
        return king;
    }

    /** The soldiers of the Legion attack those of the Crown and leave their own alone, until one of these strikes them. */
    @GameTest(template = PLATFORM)
    public static void theLegionKnowsItsOwn(GameTestHelper helper) {
        var good = join(helper, new GameProfile(UUID.randomUUID(), "rpg-loyal"), "warrior", 30);
        var evil = legionary(helper, "rpg-legion");
        var soldier = helper.spawn(Strongholds.type(Faction.ORC), new BlockPos(2, 2, 2));
        check(soldier.isAlliedTo(evil) && !soldier.isAlliedTo(good), "the soldiers do not know their own");
        check(Sides.legion(evil) && !Sides.legion(good), "the sides are mixed up");
        soldier.hurt(evil.damageSources().playerAttack(evil), 1);
        check(!soldier.isAlliedTo(evil), "who strikes a soldier is still a friend");
        soldier.discard();
        TestPlayers.leave(good);
        TestPlayers.leave(evil);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void theDarkKingTestsHisOwn(GameTestHelper helper) {
        var royal = Medievalrpg.royal();
        var player = legionary(helper, "rpg-dark-duelist");
        var king = darkKing(helper);
        check(King.serves(player, king), "he is not the king of the Legion");
        float health = king.getHealth();
        king.hurt(player.damageSources().playerAttack(player), 100);
        check(king.getHealth() == health, "one of his own wounded him outside a duel");
        RoyalQuests.open(player, king);
        check("not_approved".equals(royal.accept(player, "crown_patrols")), "a quest before the duel");
        check("unknown".equals(royal.accept(player, "road_wardens")), "the quests of the other king are offered too");
        check(royal.duel(player) == null, "the duel was refused");
        check(King.busy(king) && King.fighting(king, player) && !king.isAlliedTo(player), "the duel did not start");
        for (int k = 0; k < 4; k++) {
            king.invulnerableTime = 0;
            king.hurt(player.damageSources().playerAttack(player), 170);
        }
        helper.succeedWhen(() -> {
            helper.assertTrue(RoyalQuests.state(player).approved() && !King.busy(king), "he has not approved of the player");
            helper.assertTrue(king.isAlive() && king.getHealth() == king.getMaxHealth() && king.isAlliedTo(player), "the duel left something behind");
            helper.assertTrue(royal.accept(player, "crown_patrols") == null, "he gives no quests");
            king.discard();
            TestPlayers.leave(player);
        });
    }

    /** For an enemy of the Crown there is no duel in the tower but a fight to the death. */
    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void theLegionCanKillTheKing(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = legionary(helper, "rpg-regicide");
        var king = king(helper);
        check(!King.serves(player, king), "he is their king");
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2_000, 9));
        king.hurt(player.damageSources().playerAttack(player), 1);
        check(King.fighting(king, player), "he did not answer");
        for (int k = 0; k < 16; k++) {
            king.invulnerableTime = 0;
            king.hurt(player.damageSources().playerAttack(player), 5_000);
        }
        check(king.isAlive(), "a few blows were enough");
        helper.succeedWhen(() -> {
            helper.assertTrue(king.isRemoved() && !King.busy(king), "the king lives");
            helper.assertTrue(KingData.get(level).fallen >= 0, "nobody knows he is dead");
            KingData.get(level).fallen = -1;
            for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(12))) item.discard();
            TestPlayers.leave(player);
        });
    }

    // ---- quests and the ultimate skill

    @GameTest(template = PLATFORM)
    public static void questsEarnTrustAndTheOathTeachesTheUltimate(GameTestHelper helper) {
        var royal = Medievalrpg.royal();
        var skills = Medievalrpg.skills();
        var catalog = KingCatalog.get();
        var profile = new GameProfile(UUID.randomUUID(), "rpg-champion");
        var player = join(helper, profile, "warrior", 40);
        var king = king(helper);
        RoyalQuests.change(player, RoyalState.EMPTY.withPass(true).withApproval(true));
        RoyalQuests.open(player, king);
        check("trust".equals(royal.accept(player, "crown_smith")), "a quest of a higher level was given");
        check("trust".equals(royal.accept(player, "crown_oath")), "the last quest was given to a stranger");
        check(royal.accept(player, "royal_granary") == null, "the first quest was refused");
        check("active".equals(royal.accept(player, "night_watch")), "two quests at once");
        player.getInventory().add(new ItemStack(Items.HAY_BLOCK, 32));
        check("missing_items".equals(royal.turnIn(player)) && player.getInventory().countItem(Items.HAY_BLOCK) == 32,
                "half a delivery must take nothing");
        player.getInventory().add(new ItemStack(Items.GOLDEN_CARROT, 16));
        check(royal.turnIn(player) == null, "the delivery was refused");
        check(player.getInventory().countItem(Items.HAY_BLOCK) == 0 && player.getInventory().countItem(Items.GOLDEN_CARROT) == 0, "the goods were not taken");
        check(player.getInventory().countItem(Items.GOLDEN_APPLE) == 4, "the reward was not given");
        check(RoyalQuests.state(player).trust() == 10, "the quest earned no trust");
        check("waiting".equals(royal.accept(player, "royal_granary")), "a quest was repeated on the same day");
        // Three days later it can be done again, without its items.
        RoyalQuests.change(player, new RoyalState(true, true, RoyalState.NEVER, 10, Optional.empty(),
                java.util.Map.of("royal_granary", RoyalQuests.today(player) - KingCatalog.REPEAT_DAYS)));
        check(royal.accept(player, "royal_granary") == null, "the quest was not offered again");
        player.getInventory().add(new ItemStack(Items.HAY_BLOCK, 32));
        player.getInventory().add(new ItemStack(Items.GOLDEN_CARROT, 16));
        check(royal.turnIn(player) == null && player.getInventory().countItem(Items.GOLDEN_APPLE) == 4, "the items must be given only once");
        check(RoyalQuests.state(player).trust() == 20 && catalog.level(20) == 2, "twenty points are the second level");

        var titan = SkillCatalog.get().ultimate(id("warrior")).orElseThrow();
        check(!skills.use(player, SkillState.ULTIMATE), "an ultimate skill was used before learning it");
        check("royal".equals(Medievalrpg.quests().acceptProblem(player, titan)), "an instructor taught an ultimate skill");
        RoyalQuests.change(player, RoyalQuests.state(player).withTrust(catalog.threshold(KingCatalog.MAX_LEVEL)));
        check(royal.accept(player, "crown_oath") == null, "the last quest was refused");
        kill(helper, player, EntityType.WITHER);
        check("unfinished".equals(royal.turnIn(player)), "the enemies of the class were not asked for");
        for (int i = 0; i < 3; i++) kill(helper, player, EntityType.RAVAGER);
        check("unfinished".equals(royal.turnIn(player)), "half of the enemies of the class were enough");
        // The trolls of the strongholds count as much as the beasts of a raid.
        for (int i = 0; i < 3; i++) kill(helper, player, rpg.medievalrpg.stronghold.Strongholds.type(rpg.medievalrpg.stronghold.Faction.TROLL));
        check(royal.turnIn(player) == null, "the last quest could not be handed in");
        check(SkillService.state(player).knows(titan.id()), "the king did not teach the ultimate skill");
        check("learned".equals(royal.accept(player, "crown_oath")), "the last quest was offered again");
        skills.equip(player, 0, Optional.of(titan.id()));
        check(SkillService.state(player).slot(0).isEmpty(), "an ultimate skill was put on a common key");

        check(!skills.use(player, SkillState.ULTIMATE), "it was wasted on an empty field");
        var target = EntityType.IRON_GOLEM.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 4)), MobSpawnType.COMMAND);
        ((Mob) target).setNoAi(true);
        target.setTarget(player);
        float health = target.getHealth();
        check(skills.use(player, SkillState.ULTIMATE), "the ultimate skill did not work");
        check(target.getHealth() < health - 15, "the ultimate skill did " + (health - target.getHealth()) + " damage");
        check(player.hasEffect(MobEffects.DAMAGE_BOOST), "its second effect was not applied");
        check(!skills.use(player, SkillState.ULTIMATE), "it has no cooldown");
        target.discard();
        king.discard();
        TestPlayers.leave(player);
        var back = TestPlayers.join(helper, profile);
        check(SkillService.state(back).knows(titan.id()) && RoyalQuests.state(back).trust() == catalog.threshold(KingCatalog.MAX_LEVEL), "progress was lost on logging out");
        check(back.getData(ModAttachments.SKILL_COOLDOWNS).containsKey(titan.id()), "logging out cleared the cooldown of the ultimate skill");
        back.getData(ModAttachments.SKILL_COOLDOWNS).put(id("power_strike"), Long.MAX_VALUE);
        back.setHealth(0);
        back = helper.getLevel().getServer().getPlayerList().respawn(back, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        check(back.getData(ModAttachments.SKILL_COOLDOWNS).keySet().equals(java.util.Set.of(titan.id())), "dying should clear every cooldown but that of the ultimate skill");
        TestPlayers.leave(back);
        helper.succeed();
    }

    /** The ultimate skill of every class takes effect, with all it does. */
    @GameTest(template = PLATFORM)
    public static void everyClassHasAnUltimate(GameTestHelper helper) {
        for (var archetype : CharacterCatalog.loadBuiltIn().classes().keySet()) {
            var skill = SkillCatalog.get().ultimate(archetype).orElseThrow(() -> new GameTestAssertException(archetype + " has no ultimate skill"));
            check(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(skill.icon()), "unknown icon " + skill.icon());
            var player = join(helper, new GameProfile(UUID.randomUUID(), "rpg-ult"), archetype.getPath(), 40);
            player.setData(ModAttachments.SKILLS, SkillService.state(player).unlock(skill.id()));
            player.setYRot(-90);
            player.setXRot(0);
            var target = EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 4)), MobSpawnType.COMMAND);
            target.setNoAi(true);
            target.setBaby(false);
            var robot = archetype.getPath().equals("engineer") ? rpg.medievalrpg.gametest.RobotTests.beside(helper, player) : null;
            check(Medievalrpg.skills().use(player, SkillState.ULTIMATE), skill.id() + " did not work");
            if (robot != null) {
                check(!robot.wrecked(), "the ultimate of the engineers did not mend the wreck");
                robot.discard();
            }
            for (var effect : skill.extra()) {
                effect.target().filter(name -> effect.type().equals("buff")).flatMap(SkillService::mobEffect)
                        .ifPresent(holder -> check(player.hasEffect(holder), skill.id() + " did not give " + holder.key().location()));
            }
            target.discard();
            TestPlayers.leave(player);
        }
        helper.succeed();
    }

    // ---- helpers

    private static ServerPlayer join(GameTestHelper helper, GameProfile profile, String archetype, int level) {
        var player = TestPlayers.join(helper, profile);
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var identity = new CharacterIdentity("Aldric", id("human"), id(archetype));
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        setLevel(player, level);
        return player;
    }

    private static void setLevel(ServerPlayer player, int level) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var state = profile.progression().orElseThrow();
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(new ProgressionState(level, 0, state.earnedPoints(), state.revision(), state.invested())));
    }

    private static NpcIdentity who(String race) {
        return new NpcIdentity("Test", id(race), "reserved", false, 40, Optional.empty());
    }

    private static Villager king(GameTestHelper helper) {
        return Medievalrpg.king().spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 7)), who("human"));
    }

    private static <T extends Mob> void kill(GameTestHelper helper, ServerPlayer player, EntityType<T> type) {
        var victim = type.create(helper.getLevel());
        victim.moveTo(player.getX() + 2, player.getY(), player.getZ());
        victim.setNoAi(true);
        helper.getLevel().addFreshEntity(victim);
        victim.hurt(player.damageSources().playerAttack(player), 10_000);
        check(!victim.isAlive(), type + " did not die");
        victim.discard();
    }

    /** Pays the fine. */
    private static void clearName(net.minecraft.server.level.ServerLevel level, ServerPlayer player, BlockPos center) {
        if (NpcLaw.wanted(level, center, player)) {
            check(Wallet.exchange(player, stack -> false, 0, 1_000), "no room for the money of the fine");
            check(NpcLaw.surrender(level, player, center) && !NpcLaw.wanted(level, center, player), "the fine was not paid");
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
