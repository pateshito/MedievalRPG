package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;

import java.util.UUID;

/** Talking to villagers: what they like depends on their personality and mood, and they tire of long chats. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class NpcSocialTests {
    private static final String PLATFORM = "rpg_platform";

    private NpcSocialTests() {}

    @GameTest(template = PLATFORM)
    public static void personalityAndMoodDecide(GameTestHelper helper) {
        int proud = NpcSocial.chance(NpcSocial.COMPLIMENT, NpcSocial.affinity("proud", NpcSocial.COMPLIMENT, false), 0, 0, false, 0);
        int reserved = NpcSocial.chance(NpcSocial.COMPLIMENT, NpcSocial.affinity("reserved", NpcSocial.COMPLIMENT, false), 0, 0, false, 0);
        helper.assertTrue(proud > reserved + 40, "a proud villager likes compliments far more than a reserved one");
        int jokeGrumpy = NpcSocial.chance(NpcSocial.JOKE, NpcSocial.affinity("grumpy", NpcSocial.JOKE, false), 0, 0, false, 0);
        int jokeCheerful = NpcSocial.chance(NpcSocial.JOKE, NpcSocial.affinity("cheerful", NpcSocial.JOKE, false), 0, 0, false, 0);
        helper.assertTrue(jokeCheerful > jokeGrumpy + 40, "jokes land with cheerful villagers, not grumpy ones");
        helper.assertTrue(NpcSocial.chance(NpcSocial.CHAT, 0, 2, 0, false, 0) > NpcSocial.chance(NpcSocial.CHAT, 0, -2, 0, false, 0),
                "a good mood makes any talk go better");
        helper.assertTrue(NpcSocial.chance(NpcSocial.CHEER, 0, -2, 0, false, 0) > NpcSocial.chance(NpcSocial.CHEER, 0, 2, 0, false, 0),
                "cheering up works on someone in a bad mood, not on someone already happy");
        helper.assertTrue(NpcSocial.chance(NpcSocial.STORY, 0, 0, 0, true, 0) < NpcSocial.chance(NpcSocial.STORY, 0, 0, 0, false, 0),
                "repeating the same thing bores them");
        for (int i = 0; i < 20; i++) {
            helper.assertTrue(NpcSocial.PERSONALITIES.contains(NpcSocial.personality(UUID.randomUUID(), java.util.Optional.empty())),
                    "villagers without an identity still get one of the personalities");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void villagerComesCloserWhileTalking(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "Listener"));
        TestPlayers.moveTo(helper, player, 1, 2, 1);
        var villager = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 6)));
        NpcSocial.startConversation(villager, player);
        helper.assertTrue(NpcSocial.talking(villager), "talking starts a conversation");
        helper.succeedWhen(() -> {
            helper.assertTrue(villager.distanceTo(player) <= NpcSocial.APPROACH + 0.5,
                    "the villager should walk up to the player, still " + villager.distanceTo(player) + " away");
            NpcSocial.endConversation(villager, player);
            helper.assertFalse(NpcSocial.talking(villager), "saying goodbye ends the conversation");
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM)
    public static void somePeopleHateYouForNoReason(GameTestHelper helper) {
        var player = UUID.randomUUID();
        int haters = 0, friends = 0;
        long grumpy = 0, cheerful = 0;
        for (int i = 0; i < 400; i++) {
            var villager = UUID.randomUUID();
            int neutral = NpcSocial.disposition(villager, player, "shy", false);
            helper.assertTrue(neutral == NpcSocial.disposition(villager, player, "shy", false),
                    "a villager always feels the same about the same player");
            if (neutral <= NpcSocial.ENEMY) haters++;
            if (neutral >= NpcSocial.FRIEND) friends++;
            grumpy += NpcSocial.disposition(villager, player, "grumpy", false);
            cheerful += NpcSocial.disposition(villager, player, "cheerful", false);
        }
        helper.assertTrue(haters > 10 && haters < 80, "a few villagers hate the player from the start, got " + haters + " of 400");
        helper.assertTrue(friends > 10, "a few like the player from the start, got " + friends);
        helper.assertTrue(grumpy < cheerful, "grumpy villagers dislike strangers more than cheerful ones");
        helper.assertTrue(NpcSocial.purchaseFactor(NpcSocial.ENEMY) > NpcSocial.purchaseFactor(NpcSocial.HOSTILE)
                && NpcSocial.purchaseFactor(NpcSocial.HOSTILE) > NpcSocial.purchaseFactor(0), "the more they hate, the dearer");
        helper.assertTrue(NpcSocial.saleFactor(NpcSocial.ENEMY) < NpcSocial.saleFactor(0), "and the less they pay");
        helper.assertTrue(NpcSocial.refusedShare(NpcSocial.ENEMY) > NpcSocial.refusedShare(NpcSocial.HOSTILE)
                && NpcSocial.refusedShare(0) == 0, "haters keep back their best goods");
        helper.assertTrue(NpcSocial.refusesToTeach(NpcSocial.HOSTILE) && !NpcSocial.refusesToTeach(0),
                "a hostile villager will not teach");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void hatedPlayerPaysMoreAndIsRefused(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "Disliked"));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var armorer = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 4)));
        armorer.setNoAi(true);
        armorer.setVillagerData(armorer.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.ARMORER));
        helper.assertTrue(NpcSocial.friendship(player, armorer) == NpcSocial.disposition(armorer, player.getUUID()),
                "before meeting, the friendship is the villager's innate attitude");
        NpcSocial.setFriendship(player, armorer, 0);
        helper.assertTrue(NpcTrade.open(player, armorer), "the armorer did not open a shop");
        var neutral = lastOffer(player);
        NpcSocial.setFriendship(player, armorer, -80);
        NpcTrade.open(player, armorer);
        var hated = lastOffer(player);
        for (int i = 0; i < neutral.sells().size(); i++) {
            helper.assertTrue(hated.sells().get(i).price() > neutral.sells().get(i).price(), "an enemy charges more");
        }
        helper.assertTrue(hated.sells().stream().anyMatch(entry -> entry.available() == rpg.medievalrpg.networking.TradePackets.Entry.REFUSED),
                "an enemy refuses to sell some goods");
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static rpg.medievalrpg.networking.TradePackets.Offer lastOffer(net.minecraft.server.level.ServerPlayer player) {
        return NpcTrade.lastOffer(player);
    }

    @GameTest(template = PLATFORM)
    public static void phrasesAndTastesVary(GameTestHelper helper) {
        for (int interaction = 0; interaction < 6; interaction++) {
            helper.assertTrue(SocialTopics.of(interaction).size() == 8, "each way of talking has eight phrases");
        }
        var tastes = new java.util.HashSet<java.util.List<String>>();
        for (int i = 0; i < 30; i++) {
            var id = UUID.randomUUID();
            var likes = SocialTopics.likes(id);
            var dislikes = SocialTopics.dislikes(id);
            helper.assertTrue(likes.size() == 2 && dislikes.size() == 2 && java.util.Collections.disjoint(likes, dislikes),
                    "two loved topics and two hated ones, never the same");
            helper.assertTrue(SocialTopics.likes(id).equals(likes), "a villager's tastes never change");
            tastes.add(likes);
        }
        helper.assertTrue(tastes.size() > 10, "villagers have different tastes, got " + tastes.size() + " of 30");
        int plain = NpcSocial.topicChance(50, 0, false, false, false);
        helper.assertTrue(NpcSocial.topicChance(50, 0, true, false, false) > plain + 20, "a loved topic goes much better");
        helper.assertTrue(NpcSocial.topicChance(50, 0, false, true, false) < plain - 20, "a hated topic goes much worse");
        helper.assertTrue(NpcSocial.topicChance(50, -15, false, false, false) < plain, "a risky phrase lands less often");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void talkingChangesFriendshipUntilTired(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "Talker"));
        var villager = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)));
        long now = helper.getLevel().getGameTime();
        for (int i = 0; i < NpcSocial.PATIENCE; i++) {
            int before = NpcSocial.friendship(player, villager);
            NpcSocial.interact(player, villager, SocialTopics.of(i % 6).get(i % SocialTopics.OFFERED), now);
            helper.assertTrue(NpcSocial.friendship(player, villager) != before,
                    "talk number " + (i + 1) + " should change the friendship");
            now += 20; // talks closer together than half a second are ignored
        }
        int before = NpcSocial.friendship(player, villager);
        NpcSocial.interact(player, villager, SocialTopics.of(NpcSocial.ASK).getFirst(), now);
        helper.assertTrue(NpcSocial.friendship(player, villager) == before, "a tired villager no longer changes friendship");
        TestPlayers.leave(player);
        helper.succeed();
    }
}
