package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.WarPackets;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.TestSettlement;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** The armies that march by themselves: a village defended, one taken and set free, and those nobody goes to. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class WarTests {
    private static final String PLATFORM = "rpg_platform";
    private static final int RADIUS = 8;

    private WarTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer join(GameTestHelper helper, String name, String race, Side side) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var identity = new CharacterIdentity(name, ResourceLocation.fromNamespaceAndPath("medievalrpg", race), ResourceLocation.fromNamespaceAndPath("medievalrpg", "warrior")).withSide(side);
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20_000, 9));
        return player;
    }

    private static Settlement village(ServerLevel level, BlockPos center) {
        return Settlements.get(level).at(center).orElseThrow();
    }

    private static List<Renegade> soldiers(ServerLevel level, BlockPos center) {
        return level.getEntitiesOfClass(Renegade.class, new AABB(center).inflate(40), Renegade::isAlive);
    }

    private static void clean(ServerLevel level, BlockPos center) {
        level.getEntitiesOfClass(Villager.class, new AABB(center).inflate(40), one -> one.getPersistentData().getLong(NpcLife.VILLAGE) == center.asLong()).forEach(Villager::discard);
        soldiers(level, center).forEach(Renegade::discard);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(20)).forEach(ItemEntity::discard);
        TestSettlement.remove(level, center);
    }

    @GameTest(template = PLATFORM, batch = "war_held", timeoutTicks = 1_600)
    public static void aVillageIsSavedByItsDefenders(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        TestSettlement.add(level, center, "human", RADIUS);
        var good = join(helper, "rpg-saviour", "human", Side.GOOD);
        var home = helper.absolutePos(new BlockPos(1, 2, 1));
        check(Medievalrpg.villagers().spawnResident(level, home, center, home, "home", null, 0, VillagerProfession.NONE, null, null, ResourceLocation.fromNamespaceAndPath("medievalrpg", "human")), "no neighbour");
        War.march(level, village(level, center), Side.EVIL, 40);
        var chart = WarPackets.chart(level);
        check(chart.seconds() >= 0 && chart.places().stream().anyMatch(place -> place.pos().equals(center) && place.is(WarPackets.ATTACKED) && !place.is(WarPackets.LEGION)), "the map does not show the army");
        var seen = new HashSet<UUID>();
        int[] captains = {0};
        helper.onEachTick(() -> {
            for (var one : soldiers(level, center)) {
                check(Battle.troop(one), "a soldier of no army");
                check(!(one.getTarget() instanceof Villager target) || NpcLaw.guard(target), "the army goes for the neighbours");
                if (seen.add(one.getUUID()) && one.role() == Faction.Role.CAPTAIN) captains[0]++;
                if (one.tickCount < 5) continue;
                one.invulnerableTime = 0;
                one.hurt(good.damageSources().playerAttack(good), 5_000);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(War.campaign(level) == null, "the army is still there: " + War.describe() + ", alive " + good.isAlive() + " " + good.blockPosition().subtract(center));
            check(!Conquest.fallen(level, center) && Conquest.rests(level, center), "the village did not hold");
            check(seen.size() >= 15 && captains[0] == 1, "only " + seen.size() + " soldiers and " + captains[0] + " captains");
            check(good.getAdvancements().getOrStartProgress(level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("medievalrpg", "defend_village"))).isDone(), "no thanks for it");
            clean(level, center);
            TestPlayers.leave(good);
        });
    }

    /** With only friends of the Legion in the square the village loses heart and falls; an army of the Crown sets it free. */
    @GameTest(template = PLATFORM, batch = "war_taken", timeoutTicks = 6_000)
    public static void aVillageIsTakenAndSetFree(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        TestSettlement.add(level, center, "human", RADIUS);
        var evil = join(helper, "rpg-raider", "undead", Side.EVIL);
        War.march(level, village(level, center), Side.EVIL, 0);
        ServerPlayer[] good = {null};
        boolean[] cleared = {false};
        helper.onEachTick(() -> {
            if (good[0] == null || cleared[0] || !War.fighting(center)) return;
            // Nobody is left to hold it.
            soldiers(level, center).forEach(Renegade::discard);
            cleared[0] = true;
        });
        helper.succeedWhen(() -> {
            if (good[0] == null) {
                helper.assertTrue(Conquest.fallen(level, center), "the village holds against nobody");
                check(War.campaign(level) == null && soldiers(level, center).stream().noneMatch(Battle::troop), "the army stays");
                check(Conquest.held(level, village(level, center)), "the map does not know");
                TestPlayers.leave(evil);
                good[0] = join(helper, "rpg-liberator", "human", Side.GOOD);
                War.march(level, village(level, center), Side.GOOD, 0);
            }
            helper.assertTrue(!Conquest.fallen(level, center), "the Crown does not set it free");
            check(War.campaign(level) == null, "the army of the Crown stays");
            clean(level, center);
            TestPlayers.leave(good[0]);
        });
    }

    @GameTest(template = PLATFORM, batch = "war_far", timeoutTicks = 3_200)
    public static void nobodyComes(GameTestHelper helper) {
        var level = helper.getLevel();
        var near = helper.absolutePos(new BlockPos(4, 2, 4));
        var far = near.offset(1_000, 0, 0);
        var good = join(helper, "rpg-absent", "human", Side.GOOD);
        var others = TestSettlement.alone(level);
        TestSettlement.add(level, far, "human", RADIUS);
        check(War.targets(level, Side.EVIL).isEmpty(), "the only village there is may fall");
        TestSettlement.add(level, near, "giant", RADIUS);
        check(War.targets(level, Side.EVIL).size() == 2 && War.targets(level, Side.EVIL).getFirst().center.equals(near), "wrong villages to attack");
        check(War.targets(level, Side.GOOD).isEmpty(), "nothing to set free, yet the Crown marches");
        check(War.odds(village(level, near), Side.EVIL) > War.odds(village(level, far), Side.EVIL), "giants defend themselves no better than humans");
        // Far from everybody it falls without a ruin, until somebody sees it.
        check(!level.isLoaded(far), "somebody is there");
        Conquest.fall(level, village(level, far));
        check(Conquest.fallen(level, far) && War.targets(level, Side.EVIL).isEmpty(), "more than a third may fall");
        check(War.targets(level, Side.GOOD).size() == 1, "nobody would set it free");
        Conquest.free(level, far);
        check(!Conquest.fallen(level, far), "not set free from afar");
        War.march(level, village(level, far), Side.EVIL, 0);
        helper.succeedWhen(() -> {
            helper.assertTrue(War.campaign(level) == null, "the army waits for ever");
            check(Conquest.fallen(level, far) || Conquest.rests(level, far), "nothing was settled");
            Conquest.free(level, far);
            TestSettlement.remove(level, far);
            TestSettlement.remove(level, near);
            others.run();
            TestPlayers.leave(good);
        });
    }
}
