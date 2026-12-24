package rpg.medievalrpg.party;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.PartyPackets;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.UUID;

@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class PartyTests {
    private static final String PLATFORM = "rpg_platform";

    private PartyTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer join(GameTestHelper helper, String name, int x) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, x, 2, 4);
        var identity = new CharacterIdentity(name, ResourceLocation.fromNamespaceAndPath("medievalrpg", "human"), ResourceLocation.fromNamespaceAndPath("medievalrpg", "warrior"));
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        return player;
    }

    @GameTest(template = PLATFORM, batch = "party")
    public static void partiesComeAndGo(GameTestHelper helper) {
        var one = join(helper, "rpg-one", 2);
        var two = join(helper, "rpg-two", 4);
        var three = join(helper, "rpg-three", 6);
        check("self".equals(Parties.invite(one, one)) && "gone".equals(Parties.invite(one, null)), "invited nobody");
        check("no_invitation".equals(Parties.accept(two)), "joined without being asked");
        check(Parties.invite(one, two) == null, "cannot invite");
        check("waiting".equals(Parties.invite(one, two)), "invited twice");
        check(Parties.state(two).invitedBy().equals("rpg-one"), "the guest does not know");
        check(Parties.accept(two) == null && Parties.together(one, two) && !Parties.together(one, three), "they are not together");
        check("not_leader".equals(Parties.invite(two, three)), "anybody leads");
        check(Parties.invite(one, three) == null && Parties.decline(three) == null && "no_invitation".equals(Parties.accept(three)), "no means yes");
        check(Parties.invite(one, three) == null && Parties.accept(three) == null, "the third cannot come");
        var state = Parties.state(two);
        check(state.members().size() == 3 && state.members().getFirst().id().equals(one.getUUID()) && state.members().getFirst().distance() == 2 && state.members().getFirst().health() > 0, "wrong news: " + state);
        check("not_leader".equals(Parties.kick(two, three.getUUID())) && Parties.kick(one, three.getUUID()) == null && !Parties.together(one, three), "not removed");
        TestPlayers.leave(two);
        check(Parties.state(one).members().get(1).distance() == PartyPackets.AWAY, "who left the game left the party");
        check(Parties.leave(one) == null && Parties.state(one).members().isEmpty() && "none".equals(Parties.leave(one)), "a party of one");
        TestPlayers.leave(one);
        TestPlayers.leave(three);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "party", timeoutTicks = 200)
    public static void partiesFightTogether(GameTestHelper helper) {
        var one = join(helper, "rpg-friend", 2);
        var two = join(helper, "rpg-mate", 4);
        var other = join(helper, "rpg-stranger", 6);
        Parties.invite(one, two);
        check(Parties.accept(two) == null, "not together");
        // Whoever has just come in cannot be hurt for a while.
        helper.runAfterDelay(65, () -> {
            for (var player : new ServerPlayer[]{one, two, other}) player.invulnerableTime = 0;
            boolean fair = one.server.isPvpAllowed();
            one.server.setPvpAllowed(true);
            check(!two.hurt(one.damageSources().playerAttack(one), 4) && two.getHealth() == two.getMaxHealth(), "they hurt each other");
            check(other.hurt(one.damageSources().playerAttack(one), 4), "a stranger is not hurt");
            var wolf = (Wolf) EntityType.WOLF.spawn(helper.getLevel(), helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 6)), MobSpawnType.COMMAND);
            wolf.tame(two);
            check(!wolf.hurt(one.damageSources().playerAttack(one), 2) && !SkillService.hostileTo(one, wolf) && !SkillService.hostileTo(one, two) && SkillService.hostileTo(one, other), "their creatures are fair game");
            wolf.discard();
            var data = two.getData(ModAttachments.PLAYER_PROFILE);
            int level = ProgressionService.level(two);
            for (int k = 0; k < 40; k++) {
                var zombie = (Zombie) EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 6)), MobSpawnType.NATURAL);
                zombie.hurt(one.damageSources().playerAttack(one), 1_000);
                zombie.discard();
            }
            check(ProgressionService.level(two) > level || !two.getData(ModAttachments.PLAYER_PROFILE).equals(data), "nothing learned from the kills of the party");
            check(ProgressionService.level(other) == level, "a stranger learned from them");
            one.server.setPvpAllowed(fair);
            Parties.leave(one);
            for (var player : new ServerPlayer[]{one, two, other}) TestPlayers.leave(player);
            helper.succeed();
        });
    }
}
