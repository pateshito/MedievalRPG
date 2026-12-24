package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.player.character.Betrayal;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Foes;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.stronghold.Strongholds;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.TestSettlement;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/** Taking a village of the Crown, getting it back and going over to the other side. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class SiegeTests {
    private static final String PLATFORM = "rpg_platform";
    private static final int RADIUS = 8;

    private SiegeTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer join(GameTestHelper helper, String name, String race, Side side) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var identity = new CharacterIdentity(name, ResourceLocation.fromNamespaceAndPath("medievalrpg", race), ResourceLocation.fromNamespaceAndPath("medievalrpg", "warrior")).withSide(side);
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 4_000, 9));
        return player;
    }

    private static List<Villager> people(GameTestHelper helper, BlockPos center) {
        return helper.getLevel().getEntitiesOfClass(Villager.class, new AABB(center).inflate(40), one -> one.isAlive() && one.getPersistentData().getLong(NpcLife.VILLAGE) == center.asLong());
    }

    private static void clean(GameTestHelper helper, BlockPos center) {
        var level = helper.getLevel();
        people(helper, center).forEach(Villager::discard);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(20)).forEach(ItemEntity::discard);
        level.getEntitiesOfClass(Renegade.class, new AABB(center).inflate(30)).forEach(Renegade::discard);
        TestSettlement.remove(level, center);
    }

    /** From the banner to the ruins: three waves with a champion, the neighbours flee, and all is as before when it recovers. */
    @GameTest(template = PLATFORM, batch = "siege", timeoutTicks = 1_200)
    public static void aVillageFallsAndRecovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        TestSettlement.add(level, center, "human", RADIUS);
        var good = join(helper, "rpg-defender", "human", Side.GOOD);
        var evil = join(helper, "rpg-besieger", "undead", Side.EVIL);
        var home = helper.absolutePos(new BlockPos(1, 2, 1));
        check(Medievalrpg.villagers().spawnResident(level, home, center, home, "home", null, 0, VillagerProfession.NONE, null, null, ResourceLocation.fromNamespaceAndPath("medievalrpg", "human")), "no neighbour");
        var neighbour = people(helper, center).getFirst().getUUID();
        check("side".equals(Siege.begin(level, good, center)), "one of the Crown may besiege its villages");
        check("nowhere".equals(Siege.begin(level, evil, center.offset(3_000, 0, 0))), "a siege of nothing");
        check(NpcLaw.war(level, center, evil) && !NpcLaw.war(level, center, good), "the village does not know its enemies");
        check(Siege.begin(level, evil, center) == null, "the siege does not begin");
        check("active".equals(Siege.begin(level, evil, center)), "two sieges at once");
        var before = new HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (var pos : BlockPos.betweenClosed(center.offset(-RADIUS, -3, -RADIUS), center.offset(RADIUS, 6, RADIUS))) before.put(pos.immutable(), level.getBlockState(pos));
        int[] seen = new int[2];
        boolean[] recovered = {false};
        String[] failure = {null};
        helper.onEachTick(() -> {
            for (var one : people(helper, center)) {
                if (!Siege.defender(one)) continue;
                seen[0]++;
                if (one.getPersistentData().getBoolean(Foes.CHAMPION_TAG)) {
                    seen[1]++;
                    check(one.getMaxHealth() > 150, "a weak champion: " + one.getMaxHealth());
                    check(Foes.counts(Foes.CHAMPION, one) && Foes.counts(Foes.GUARD, one), "the champion does not count for the quests");
                }
                one.invulnerableTime = 0;
                one.hurt(evil.damageSources().playerAttack(evil), 5_000);
            }
        });
        helper.succeedWhen(() -> {
            if (!recovered[0]) {
                helper.assertTrue(Conquest.fallen(level, center), "the village holds");
                recovered[0] = true;
                try {
                    check(seen[0] >= 12 && seen[1] == 1, "only " + seen[0] + " defenders and " + seen[1] + " champions");
                    check(people(helper, center).isEmpty(), "somebody stays in the ruins");
                    check(before.entrySet().stream().anyMatch(entry -> level.getBlockState(entry.getKey()) != entry.getValue()), "nothing is ruined");
                    check(level.getBlockStates(new AABB(center).inflate(RADIUS)).anyMatch(state -> state.is(Blocks.BLACK_BANNER)), "no banner flies");
                    check("fallen".equals(Siege.begin(level, evil, center)), "taken twice");
                    check(Settlements.get(level).at(center).isPresent(), "the village is gone for good");
                    var captain = level.getEntitiesOfClass(Renegade.class, new AABB(center).inflate(20), one -> one.role() == Faction.Role.CAPTAIN);
                    check(captain.size() == 1, captain.size() + " captains hold the village");
                    captain.getFirst().hurt(good.damageSources().playerAttack(good), 10_000);
                    check(!Conquest.fallen(level, center), "the death of the captain does not free it");
                    before.forEach((pos, state) -> check(level.getBlockState(pos) == state, "not put back: " + state + " but " + level.getBlockState(pos)));
                    check("rests".equals(Siege.begin(level, evil, center)), "besieged again at once");
                } catch (GameTestAssertException wrong) {
                    // It must not be tried again until what is wrong goes unseen.
                    failure[0] = wrong.getMessage();
                }
            }
            check(failure[0] == null, failure[0]);
            helper.assertTrue(level.getEntity(neighbour) instanceof Villager back && back.isAlive() && !Siege.defender(back), "the neighbour does not come back");
            check(level.getEntitiesOfClass(Renegade.class, new AABB(center).inflate(20), Renegade::isAlive).isEmpty(), "the soldiers stay");
            clean(helper, center);
            TestPlayers.leave(good);
            TestPlayers.leave(evil);
        });
    }

    /** A banner high over the roofs brings the defenders all the same, and what the Legion leaves in the ruins may be torn down by anybody. */
    @GameTest(template = PLATFORM, batch = "siege_high", timeoutTicks = 600)
    public static void defendersComeWhereverTheBannerIs(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        TestSettlement.add(level, center, "human", RADIUS);
        for (var pos : BlockPos.betweenClosed(center.offset(-26, 1, -26), center.offset(26, 24, 26))) if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        var evil = join(helper, "rpg-climber", "undead", Side.EVIL);
        check(Siege.begin(level, evil, center.offset(0, 11, 0)) == null, "the siege does not begin");
        helper.runAfterDelay(140, () -> {
            check(people(helper, center).stream().filter(Siege::defender).count() >= 2, "nobody came to defend the village");
            TestPlayers.leave(evil);
            var good = join(helper, "rpg-cleaner", "human", Side.GOOD);
            var home = helper.absolutePos(new BlockPos(1, 2, 1));
            check(Medievalrpg.villagers().spawnResident(level, home, center, home, "home", null, 0, VillagerProfession.NONE, null, null, ResourceLocation.fromNamespaceAndPath("medievalrpg", "human")), "no neighbour");
            var neighbour = people(helper, center).stream().filter(one -> !Siege.defender(one)).findFirst().orElseThrow();
            // Somebody who was in another world when it fell.
            var away = new net.minecraft.nbt.CompoundTag();
            neighbour.saveAsPassenger(away);
            neighbour.discard();
            check(Conquest.order(level, Settlements.get(level).at(center).orElseThrow(), true), "it does not fall");
            int torn = 0;
            for (var pos : BlockPos.betweenClosed(center.offset(-12, -8, -12), center.offset(12, 12, 12))) {
                if (!level.getBlockState(pos).is(Blocks.BLACK_BANNER)) continue;
                var at = pos.immutable();
                good.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                if (good.gameMode.destroyBlock(at)) torn++;
            }
            check(torn > 0 && NpcLaw.notoriety(level, center, good.getUUID()) == 0, "tearing down " + torn + " banners of the Legion is a crime");
            var back = net.minecraft.world.entity.EntityType.loadEntityRecursive(away, level, one -> one);
            check(!level.addFreshEntity(back), "somebody lives in the ruins");
            check(Conquest.order(level, Settlements.get(level).at(center).orElseThrow(), false), "it does not recover");
            TestPlayers.leave(good);
            helper.succeedWhen(() -> {
                helper.assertTrue(level.getEntity(away.getUUID("UUID")) instanceof Villager one && one.isAlive(), "who came through the portal is lost");
                clean(helper, center);
            });
        });
    }

    /** With nobody left to attack it, the village holds and its defenders go. */
    @GameTest(template = PLATFORM, batch = "siege_held", timeoutTicks = 1_000)
    public static void aVillageHoldsWhenTheAttackersLeave(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        TestSettlement.add(level, center, "goblin", RADIUS);
        var evil = join(helper, "rpg-deserter", "demon", Side.EVIL);
        check(Siege.begin(level, evil, center) == null, "the siege does not begin");
        helper.runAfterDelay(130, () -> {
            check(!people(helper, center).isEmpty(), "nobody defends the village");
            TestPlayers.leave(evil);
        });
        helper.runAfterDelay(800, () -> {
            check(!Conquest.fallen(level, center), "it fell to nobody");
            check(people(helper, center).isEmpty(), "the defenders stay");
            check(Conquest.rests(level, center), "it may be besieged again at once");
            clean(helper, center);
            helper.succeed();
        });
    }

    /** Only the peoples with folk on both sides may change, and only after proving it. */
    @GameTest(template = PLATFORM, batch = "betrayal")
    public static void changingSidesHasItsPrice(GameTestHelper helper) {
        var elf = join(helper, "rpg-elf", "elf", Side.GOOD);
        check("race".equals(Betrayal.begin(elf, Side.EVIL)), "an elf joins the Legion");
        var human = join(helper, "rpg-turncoat", "human", Side.GOOD);
        check("same".equals(Betrayal.begin(human, Side.GOOD)), "swearing to one's own side");
        check(!Siege.attacker(human), "anybody may besiege");
        check(Betrayal.begin(human, Side.EVIL) == null && Betrayal.sworn(human) == Side.EVIL, "the oath is not taken");
        check("sworn".equals(Betrayal.begin(human, Side.EVIL)), "sworn twice");
        check(!Sides.evil(human) && Siege.attacker(human), "the oath alone is enough, or gives no way to prove it");
        RoyalQuests.change(human, RoyalQuests.state(human).withPass(true).withApproval(true).withTrust(80));
        Betrayal.fulfil(human);
        check(Sides.evil(human) && Betrayal.sworn(human) == null, "the side does not change");
        check(!RoyalQuests.state(human).pass() && RoyalQuests.state(human).trust() == 0, "the king left still trusts them");
        // And back: with the lord of a bastion.
        check(Betrayal.begin(human, Side.GOOD) == null, "no way back");
        var lord = helper.spawn(Strongholds.lord(LordKind.LICH), new BlockPos(5, 2, 5));
        lord.setHealth(1);
        lord.hurt(human.damageSources().playerAttack(human), 10_000);
        check(!Sides.evil(human), "the head of a lord is not enough");
        lord.discard();
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, human.getBoundingBox().inflate(12)).forEach(ItemEntity::discard);
        TestPlayers.leave(elf);
        TestPlayers.leave(human);
        helper.succeed();
    }

    /** What asks the Crown for the heads of the strongholds asks the Legion for those of the guards; the rest does not change. */
    @GameTest(template = PLATFORM)
    public static void questsKnowTheSides(GameTestHelper helper) {
        check(Foes.facing("#medievalrpg:raiders", Side.EVIL).equals(Foes.GUARD) && Foes.facing(Foes.CAPTAIN, Side.EVIL).equals(Foes.CHAMPION)
                && Foes.facing("#medievalrpg:lords", Side.EVIL).equals(Foes.CHAMPION), "the Legion is sent against its own");
        check(Foes.facing("#medievalrpg:raiders", Side.GOOD).equals("#medievalrpg:raiders") && Foes.facing("minecraft:zombie", Side.EVIL).equals("minecraft:zombie"), "changed for nothing");
        for (var skill : SkillService.catalog().list()) {
            var objective = Foes.facing(skill.quest().objective(), Side.EVIL);
            check(!objective.type().equals("kill") || !Foes.inStrongholds(objective.targetId()), skill.id() + " sends the Legion against its own");
            check(objective.problem() == null, skill.id() + ": " + objective.problem());
        }
        helper.succeed();
    }
}
