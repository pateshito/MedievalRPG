package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.util.HashSet;

/** Survival players that join through the real {@code PlayerList}, for GameTests. */
public final class TestPlayers {
    private TestPlayers() {}

    public static ServerPlayer join(GameTestHelper helper, GameProfile profile) {
        var level = helper.getLevel();
        var server = level.getServer();
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(server, level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        // The mock connection never negotiates channels; accept every payload so server-side sync code runs as usual.
        connection.channel().attr(ChannelAttributes.ADHOC_CHANNELS).set(new HashSet<>() {
            @Override
            public boolean contains(Object id) {
                return true;
            }
        });
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    public static void leave(ServerPlayer player) {
        player.getServer().getPlayerList().remove(player);
    }

    /** As if a while had gone by since the last blow of {@code player}. */
    public static void rest(ServerPlayer player) {
        try {
            var field = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("attackStrengthTicker");
            field.setAccessible(true);
            field.setInt(player, 200);
        } catch (ReflectiveOperationException wrong) {
            throw new net.minecraft.gametest.framework.GameTestAssertException(wrong.toString());
        }
    }

    public static void moveTo(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
        var target = helper.absoluteVec(new Vec3(x + 0.5, y, z + 0.5));
        player.teleportTo(helper.getLevel(), target.x, target.y, target.z, 0, 0);
    }
}
