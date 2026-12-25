package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.networking.MapPackets;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * El cartel «Bienvenido a …» al llegar a un pueblo: la aldea inicial del mod o cualquier aldea vanilla. Se comprueba
 * una vez por segundo y por jugador. Al aparecer (entrar al mundo, reaparecer o cambiar de dimensión) dentro de un
 * pueblo también sale, tras una breve espera para que el cliente termine de cargar. Para que no se repita al
 * pasear por el borde, el pueblo no se da por abandonado hasta alejarse {@value #LEAVE_MARGIN} bloques de su área.
 */
public final class VillageWelcome {
    static final int CHECK_INTERVAL = 20;
    static final int LEAVE_MARGIN = 24;
    static final int SPAWN_DELAY = 40;
    static final String STARTER_KEY = "starter";

    /** Un pueblo: su clave para el nombre y su área en planta. */
    record Place(String key, BoundingBox area) {
        boolean contains(BlockPos pos, int margin) {
            return pos.getX() >= area.minX() - margin && pos.getX() <= area.maxX() + margin
                    && pos.getZ() >= area.minZ() - margin && pos.getZ() <= area.maxZ() + margin;
        }
    }

    private static final class Visit {
        Place place;
        long readyAt;
    }

    private final Map<UUID, Visit> visits = new HashMap<>();

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        var visit = visits.computeIfAbsent(player.getUUID(), id -> new Visit());
        long now = player.server.getTickCount();
        if (now < visit.readyAt || player.isSpectator()) return;
        var pos = player.blockPosition();
        var place = locate(player.serverLevel(), pos);
        if (place != null) {
            if (visit.place == null || !visit.place.key().equals(place.key())) {
                visit.place = place;
                var settlement = Settlements.get(player.server.overworld()).containing(pos).filter(found -> found.nameKey().equals(place.key())).orElse(null);
                // Those of the Crown are not welcome in the dark capital: its own title warns them.
                if (settlement != null && settlement.dark() && !rpg.medievalrpg.player.character.Sides.evil(player)) return;
                boolean fallen = settlement != null && rpg.medievalrpg.npc.Conquest.fallen(player.serverLevel(), settlement.center);
                MapPackets.welcome(player, name(player.serverLevel(), place.key()) + (fallen ? ", en ruinas" : ""));
                if (settlement != null && !fallen) {
                    rpg.medievalrpg.dragon.Lairs.rumour(player);
                    rpg.medievalrpg.sea.Shipyard.rumour(player);
                }
            }
        } else if (visit.place != null && !visit.place.contains(pos, LEAVE_MARGIN)) {
            visit.place = null;
        }
    }

    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        arrive(event.getEntity());
    }

    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        arrive(event.getEntity());
    }

    public void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        arrive(event.getEntity());
    }

    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        visits.remove(event.getEntity().getUUID());
    }

    /** Olvida el pueblo en el que estaba, para que el cartel vuelva a salir donde aparezca. */
    private void arrive(Player player) {
        if (!(player instanceof ServerPlayer server)) return;
        var visit = new Visit();
        visit.readyAt = server.server.getTickCount() + SPAWN_DELAY;
        visits.put(player.getUUID(), visit);
    }

    /** El nombre del pueblo {@code key}, inventado y guardado la primera vez. */
    public static String name(ServerLevel level, String key) {
        var server = level.getServer();
        String name = VillageNameData.get(server).nameFor(key, server.overworld().getSeed(), VillageNames.get());
        if (Settlements.get(server.overworld()).dark().filter(capital -> capital.nameKey().equals(key)).isPresent()) return name + ", Capital Malvada";
        return Settlements.get(server.overworld()).capital().filter(capital -> capital.nameKey().equals(key)).isPresent() ? name + ", Capital" : name;
    }

    /** The name a player gives to the village {@code key}. */
    public static void rename(ServerLevel level, String key, String name) {
        VillageNameData.get(level.getServer()).rename(key, name);
    }

    /** Some name for a village that has none yet. */
    public static String suggest(ServerLevel level) {
        return VillageNames.get().draw(level.random);
    }

    /** El pueblo en el que está {@code pos}, o {@code null}. */
    static Place locate(ServerLevel level, BlockPos pos) {
        if (level == level.getServer().overworld()) {
            var settlement = Settlements.get(level).containing(pos).orElse(null);
            if (settlement != null) {
                var center = settlement.center;
                int radius = settlement.radius();
                return new Place(settlement.nameKey(), new BoundingBox(center.getX() - radius, center.getY(),
                        center.getZ() - radius, center.getX() + radius - 1, center.getY(), center.getZ() + radius - 1));
            }
        }
        if (!level.structureManager().hasAnyStructureAt(pos)) return null;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var start : level.structureManager().startsForStructure(new ChunkPos(pos),
                structure -> structures.wrapAsHolder(structure).is(StructureTags.VILLAGE))) {
            var place = new Place(vanillaKey(level, start.getChunkPos()), start.getBoundingBox());
            if (place.contains(pos, 0)) return place;
        }
        return null;
    }

    /** Clave de una aldea vanilla: su dimensión y el chunk donde empieza. */
    public static String vanillaKey(ServerLevel level, ChunkPos start) {
        return level.dimension().location() + "@" + start.x + "," + start.z;
    }
}
