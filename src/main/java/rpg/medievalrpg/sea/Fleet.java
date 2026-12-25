package rpg.medievalrpg.sea;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The ships of every player, wherever they are. What is kept here is the truth, cargo included: the ship in the world only
 * knows which one it is. Brought to a port from afar it gets a new body, and the old one is gone when its chunk loads.
 */
public final class Fleet extends SavedData {
    public static final int MOST = 5;
    private static final String NAME = "medievalrpg_ships";
    private static final Factory<Fleet> FACTORY = new Factory<>(Fleet::new, Fleet::load);
    private static final Map<UUID, Ship> LIVE = new HashMap<>();
    private final Map<UUID, Hull> all = new LinkedHashMap<>();

    public static Fleet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    static Fleet load(CompoundTag tag, HolderLookup.Provider registries) {
        var fleet = new Fleet();
        for (var one : tag.getList("ships", Tag.TAG_COMPOUND)) fleet.keep(Hull.load((CompoundTag) one, registries));
        return fleet;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var ships = new ListTag();
        for (var hull : all.values()) ships.add(hull.save(registries));
        tag.put("ships", ships);
        return tag;
    }

    private void keep(Hull hull) {
        hull.changed = this::setDirty;
        all.put(hull.id, hull);
    }

    public List<Hull> of(UUID owner) {
        return all.values().stream().filter(hull -> owner.equals(hull.owner)).toList();
    }

    @Nullable
    public Hull find(UUID id) {
        return all.get(id);
    }

    /** A new ship for {@code owner}, not in the water yet. */
    public Hull build(UUID owner, ShipKind kind, String name) {
        var hull = new Hull(UUID.randomUUID(), owner, kind);
        hull.name = name;
        keep(hull);
        setDirty();
        return hull;
    }

    /** As if {@code owner} had never had any. */
    public void forget(UUID owner) {
        for (var hull : of(owner)) {
            putAway(hull);
            all.remove(hull.id);
        }
        setDirty();
    }

    void drop(Hull hull) {
        putAway(hull);
        all.remove(hull.id);
        setDirty();
    }

    @Nullable
    public static Ship live(Hull hull) {
        var ship = LIVE.get(hull.id);
        return ship == null || ship.isRemoved() ? null : ship;
    }

    /** Out of the world with it; what it carries is safe. */
    void putAway(Hull hull) {
        hull.body++;
        hull.out = false;
        var ship = LIVE.remove(hull.id);
        if (ship != null && !ship.isRemoved()) {
            ship.ejectPassengers();
            ship.discard();
        }
        setDirty();
    }

    /** Floats {@code hull} at {@code at}, wherever it was before. */
    @Nullable
    public Ship launch(ServerLevel level, Hull hull, Vec3 at, float yaw) {
        putAway(hull);
        hull.body++;
        hull.out = true;
        // What has been brought up from the bottom has been mended.
        if (hull.sunk) hull.health = hull.most();
        hull.sunk = false;
        var ship = SeaThings.SHIP.get().create(level);
        if (ship == null) return null;
        ship.become(hull);
        ship.moveTo(at.x, at.y, at.z, yaw, 0);
        ship.turnTo(yaw);
        setDirty();
        return level.addFreshEntity(ship) ? ship : null;
    }

    static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Ship ship) || !(event.getLevel() instanceof ServerLevel level) || ship.pirate()) return;
        var hull = ship.known == null ? null : get(level.getServer()).find(ship.known);
        // It has another body now, or lies on the bottom.
        if (hull == null || hull.body != ship.body || !hull.out || hull.sunk) {
            event.setCanceled(true);
            return;
        }
        ship.become(hull);
        LIVE.put(hull.id, ship);
    }

    static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Ship ship && !event.getLevel().isClientSide() && ship.known != null) LIVE.remove(ship.known, ship);
    }

    static void onStopped() {
        LIVE.clear();
    }
}
