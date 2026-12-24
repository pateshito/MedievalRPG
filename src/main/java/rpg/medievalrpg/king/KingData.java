package rpg.medievalrpg.king;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import rpg.medievalrpg.npc.NpcIdentity;

import java.util.UUID;

/** Who the king of the world is, which villager he is, and whether his hall has been made. */
final class KingData extends SavedData {
    private static final Factory<KingData> FACTORY = new Factory<>(KingData::new, KingData::load);
    NpcIdentity identity;
    UUID entity;
    boolean hall;
    /** When an enemy killed the last king, or -1 if there is one. */
    long fallen = -1;

    static KingData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_king");
    }

    static KingData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new KingData();
        if (tag.contains("identity")) data.identity = NpcIdentity.CODEC.parse(NbtOps.INSTANCE, tag.get("identity")).result().orElse(null);
        if (tag.hasUUID("entity")) data.entity = tag.getUUID("entity");
        data.hall = tag.getBoolean("hall");
        if (tag.contains("fallen")) data.fallen = tag.getLong("fallen");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (identity != null) tag.put("identity", NpcIdentity.CODEC.encodeStart(NbtOps.INSTANCE, identity).getOrThrow());
        if (entity != null) tag.putUUID("entity", entity);
        tag.putBoolean("hall", hall);
        tag.putLong("fallen", fallen);
        return tag;
    }
}
