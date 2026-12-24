package rpg.medievalrpg.npc;

import com.mojang.serialization.Dynamic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class NpcPopulation extends SavedData {
    private static final Factory<NpcPopulation> FACTORY = new Factory<>(NpcPopulation::new, NpcPopulation::load);
    final Map<UUID, Resident> residents = new LinkedHashMap<>();
    final List<Resident> living = new ArrayList<>();
    int cursor;
    /** When each barracks may take on its next guard, by its post ({@link NpcGuards#recruit}). */
    final Map<Long, Long> recruits = new LinkedHashMap<>();

    void recruit(BlockPos post, long next) {
        recruits.put(post.asLong(), next);
        setDirty();
    }

    static NpcPopulation get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_npc_population");
    }

    void add(Resident resident) {
        if (residents.putIfAbsent(resident.id, resident) == null) {
            if (resident.present()) {
                living.add(resident);
            }
            setDirty();
        }
    }

    /** Somebody leaves the village to live with a player ({@link Families}): their relatives still have them, their post has not. */
    void leave(Resident resident) {
        resident.away = true;
        living.remove(resident);
        var spouse = residents.get(resident.partner);
        if (spouse != null) spouse.partner = null;
        resident.partner = null;
        setDirty();
    }

    void died(Resident resident) {
        resident.alive = false;
        living.remove(resident);
        var spouse = residents.get(resident.partner);
        if (spouse != null && spouse.alive) {
            spouse.partner = null;
        }
        setDirty();
    }

    static NpcPopulation load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new NpcPopulation();
        for (var element : tag.getList("residents", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) element;
            if (!row.hasUUID("id")) {
                continue;
            }
            NpcIdentity.CODEC.parse(new Dynamic<>(NbtOps.INSTANCE, row.getCompound("identity"))).result().ifPresent(identity -> {
                var member = new Resident(row.getUUID("id"), identity, row.getString("surname"), row.getBoolean("alive"),
                        row.getLong("next_birthday"));
                member.home = row.contains("home", Tag.TAG_LONG) ? BlockPos.of(row.getLong("home")) : null;
                member.household = row.contains("household", Tag.TAG_LONG) ? BlockPos.of(row.getLong("household")) : null;
                member.village = BlockPos.of(row.getLong("village"));
                member.partner = row.hasUUID("partner") ? row.getUUID("partner") : null;
                member.parentA = row.hasUUID("parent_a") ? row.getUUID("parent_a") : null;
                member.parentB = row.hasUUID("parent_b") ? row.getUUID("parent_b") : null;
                member.nextBirth = row.getLong("next_birth");
                member.work = row.contains("work", Tag.TAG_LONG) ? BlockPos.of(row.getLong("work")) : null;
                member.role = row.getString("role");
                member.away = row.getBoolean("away");
                member.trade = row.contains("trade", Tag.TAG_STRING) ? row.getString("trade")
                        : NpcRoles.worker(member.role) ? member.role : "";
                member.capital = row.contains("capital", Tag.TAG_LONG) ? Math.max(0, row.getLong("capital")) : -1;
                member.schooling = Math.clamp(row.getInt("schooling"), 0, 100);
                var area = row.getIntArray("work_area");
                member.workArea = area.length == 4 ? area : null;
                var relationships = row.getList("relationships", Tag.TAG_COMPOUND);
                for (int i = 0; i < Math.min(32, relationships.size()); i++) {
                    var relation = relationships.getCompound(i);
                    if (relation.hasUUID("player")) {
                        member.relationships.put(relation.getUUID("player"),
                                new Relation(Math.clamp(relation.getInt("score"), -100, 100), relation.getLong("tick")));
                    }
                }
                data.add(member);
            });
        }
        var recruits = tag.getList("recruits", Tag.TAG_COMPOUND);
        for (int i = 0; i < recruits.size(); i++) data.recruits.put(recruits.getCompound(i).getLong("post"), recruits.getCompound(i).getLong("next"));
        data.setDirty(false);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var rows = new ListTag();
        for (var resident : residents.values()) {
            var row = new CompoundTag();
            row.putUUID("id", resident.id);
            row.put("identity", NpcIdentity.CODEC.encodeStart(NbtOps.INSTANCE, resident.identity).getOrThrow());
            row.putString("surname", resident.surname);
            row.putBoolean("alive", resident.alive);
            row.putLong("next_birthday", resident.nextBirthday);
            row.putLong("next_birth", resident.nextBirth);
            row.putLong("village", resident.village.asLong());
            row.putString("role", resident.role);
            if (resident.away) row.putBoolean("away", true);
            row.putString("trade", resident.trade);
            if (resident.capital >= 0) row.putLong("capital", resident.capital);
            if (resident.schooling > 0) row.putInt("schooling", resident.schooling);
            if (resident.workArea != null) row.putIntArray("work_area", resident.workArea);
            if (resident.home != null) row.putLong("home", resident.home.asLong());
            if (resident.household != null) row.putLong("household", resident.household.asLong());
            if (resident.work != null) row.putLong("work", resident.work.asLong());
            if (resident.partner != null) row.putUUID("partner", resident.partner);
            if (resident.parentA != null) row.putUUID("parent_a", resident.parentA);
            if (resident.parentB != null) row.putUUID("parent_b", resident.parentB);
            var relationships = new ListTag();
            resident.relationships.forEach((player, relation) -> {
                var entry = new CompoundTag();
                entry.putUUID("player", player);
                entry.putInt("score", relation.score());
                entry.putLong("tick", relation.tick());
                relationships.add(entry);
            });
            row.put("relationships", relationships);
            rows.add(row);
        }
        var recruiting = new ListTag();
        recruits.forEach((post, next) -> {
            var row = new CompoundTag();
            row.putLong("post", post);
            row.putLong("next", next);
            recruiting.add(row);
        });
        tag.put("recruits", recruiting);
        tag.putInt("version", 1);
        tag.put("residents", rows);
        return tag;
    }

    record Relation(int score, long tick) {}

    static final class Resident {
        final UUID id;
        /** Apellido de la familia; cambia al casarse si el habitante se une a la casa de su cónyuge. */
        String surname;
        NpcIdentity identity;
        boolean alive;
        /** Alive, but no longer of the village. */
        boolean away;
        long nextBirthday;
        long nextBirth;
        BlockPos village = BlockPos.ZERO;
        BlockPos home;
        BlockPos household;
        BlockPos work;
        List<BlockPos> cropPositions;
        String role = "";
        /** The trade the resident practises or, for an apprentice, is destined to; empty for a neighbour without one. */
        String trade = "";
        /** Copper owned by the resident's shop; -1 until the shop opens for the first time. */
        long capital = -1;
        /** Ground the worker keeps to: {minX, minZ, maxX, maxZ}, the plot of its building. */
        int[] workArea;
        /** Cells inside the worker's building, not saved: worked out again from the world now and then. */
        java.util.Set<BlockPos> interior;
        long interiorUntil;
        /** Whether the last look at it left it free of any duty that lets it leave its building or its home; not saved. */
        boolean leashed;
        /** Lessons attended as a child (NpcDaily). */
        int schooling;
        UUID partner;
        UUID parentA;
        UUID parentB;
        final LinkedHashMap<UUID, Relation> relationships = new LinkedHashMap<>();

        Resident(UUID id, NpcIdentity identity, String surname, boolean alive, long nextBirthday) {
            this.id = id;
            this.identity = identity;
            this.surname = surname;
            this.alive = alive;
            this.nextBirthday = nextBirthday;
        }

        /** Alive and of the village. */
        boolean present() {
            return alive && !away;
        }

        boolean adult() {
            return identity.years() >= 18;
        }
    }
}
