package rpg.medievalrpg.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Which robot each gnome has and where it was last seen, even while nobody is near it. One robot per gnome. */
public final class RobotLedger extends SavedData {
    private static final Factory<RobotLedger> FACTORY = new Factory<>(RobotLedger::new, RobotLedger::load);

    public record Entry(UUID robot, ResourceKey<Level> dimension, BlockPos pos, boolean wreck) {}

    private final Map<UUID, Entry> robots = new HashMap<>();

    public static RobotLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_robots");
    }

    public Optional<Entry> of(UUID owner) {
        return Optional.ofNullable(robots.get(owner));
    }

    void seen(UUID owner, Entry entry) {
        if (!entry.equals(robots.put(owner, entry))) setDirty();
    }

    void forget(UUID owner, UUID robot) {
        var entry = robots.get(owner);
        if (entry != null && entry.robot().equals(robot)) {
            robots.remove(owner);
            setDirty();
        }
    }

    /** Tells {@code player} where their robot is. */
    Component whereabouts(ServerPlayer player) {
        var entry = robots.get(player.getUUID());
        if (entry == null) return Component.translatable("robot.medievalrpg.none");
        var pos = entry.pos();
        String key = "robot.medievalrpg." + (entry.wreck() ? "wreck_at" : "at");
        if (player.level().dimension() != entry.dimension()) {
            return Component.translatable(key + ".far", pos.getX(), pos.getY(), pos.getZ(), entry.dimension().location().getPath());
        }
        return Component.translatable(key, pos.getX(), pos.getY(), pos.getZ(), (int) Math.sqrt(pos.distSqr(player.blockPosition())));
    }

    static RobotLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        var ledger = new RobotLedger();
        for (var each : tag.getList("robots", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) each;
            var dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            if (dimension == null || !entry.hasUUID("owner") || !entry.hasUUID("robot")) continue;
            ledger.robots.put(entry.getUUID("owner"), new Entry(entry.getUUID("robot"), ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(entry.getLong("pos")), entry.getBoolean("wreck")));
        }
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        robots.forEach((owner, entry) -> {
            var saved = new CompoundTag();
            saved.putUUID("owner", owner);
            saved.putUUID("robot", entry.robot());
            saved.putString("dimension", entry.dimension().location().toString());
            saved.putLong("pos", entry.pos().asLong());
            saved.putBoolean("wreck", entry.wreck());
            list.add(saved);
        });
        tag.put("robots", list);
        return tag;
    }
}
