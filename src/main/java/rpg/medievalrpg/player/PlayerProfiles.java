package rpg.medievalrpg.player;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import rpg.medievalrpg.config.ServerSettings;
import rpg.medievalrpg.networking.ProfileSnapshot;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.player.progression.ProgressionService;

import java.util.OptionalLong;

public final class PlayerProfiles {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final ServerSettings settings;

    private final ProgressionService progression;

    public PlayerProfiles(ServerSettings settings, ProgressionService progression) {
        this.settings = settings;
        this.progression = progression;
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (synchronize(player).isEmpty()) {
                LOGGER.warn("Medieval RPG player profile is invalid or has an unsupported schema for {}", player.getUUID());
            }
            progression.restore(player);
            CharacterPackets.synchronize(player);
        }
    }

    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            synchronize(player);
            progression.restore(player);
            CharacterPackets.synchronize(player);
        }
    }

    public void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            synchronize(player);
            progression.restore(player);
            CharacterPackets.synchronize(player);
        }
    }

    public OptionalLong synchronize(ServerPlayer player) {
        var firstLogin = player.getData(ModAttachments.PLAYER_PROFILE).firstLoginEpochMillis();
        firstLogin.ifPresent(timestamp -> {
            PacketDistributor.sendToPlayer(player, new ProfileSnapshot(timestamp));
            if (settings.logPlayerSync()) {
                LOGGER.info("Sent Medieval RPG profile snapshot to {}", player.getUUID());
            }
        });
        return firstLogin;
    }
}
