package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class StarterVillageData extends SavedData {
    StarterVillageData() {}

    private static final Factory<StarterVillageData> FACTORY =
            new Factory<>(StarterVillageData::new, StarterVillageData::load);
    private BlockPos plaza;
    private boolean complete;
    private boolean failed;
    private boolean preparing;
    private BlockPos entrance;
    private int inhabitants;
    private int radius = 56;
    private final Map<BlockPos, List<BlockPos>> farms = new HashMap<>();
    private List<BlockPos> patrol = List.of();
    private List<VillageLandmark> landmarks = List.of();

    static StarterVillageData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_starter_village");
    }

    Optional<BlockPos> plaza() {
        return Optional.ofNullable(plaza);
    }

    void setPlaza(BlockPos center) {
        plaza = center.immutable();
        setDirty();
    }

    boolean failed() {
        return failed;
    }

    boolean preparing() {
        return preparing;
    }

    void beginPreparation() {
        preparing = true;
        failed = false;
        setDirty();
    }

    void recordFailure() {
        preparing = false;
        failed = true;
        setDirty();
    }

    Optional<BlockPos> settlementSpawn() {
        return complete ? plaza() : Optional.empty();
    }

    int radius() {
        return radius;
    }

    List<BlockPos> cropsAt(BlockPos station) {
        return farms.getOrDefault(station, List.of());
    }

    List<BlockPos> patrol() {
        return patrol;
    }

    /** Buildings of a finished village; empty for villages built before landmarks were recorded. */
    List<VillageLandmark> landmarks() {
        return complete ? landmarks : List.of();
    }

    void complete(BlockPos center, BlockPos entrance, int inhabitants, int radius,
                  Map<BlockPos, List<BlockPos>> farms, List<BlockPos> patrol, List<VillageLandmark> landmarks) {
        setPlaza(center);
        this.entrance = entrance.immutable();
        this.inhabitants = inhabitants;
        this.radius = radius;
        this.farms.clear();
        this.farms.putAll(farms);
        this.patrol = List.copyOf(patrol);
        this.landmarks = landmarks.stream().limit(VillageLandmark.LIMIT).toList();
        preparing = false;
        complete = true;
        failed = false;
    }

    static StarterVillageData load(CompoundTag data, HolderLookup.Provider registries) {
        var state = new StarterVillageData();
        if (data.contains("plaza", Tag.TAG_LONG)) {
            state.plaza = BlockPos.of(data.getLong("plaza"));
        }
        state.complete = data.getBoolean("complete");
        state.preparing = data.getBoolean("preparing");
        state.failed = data.getBoolean("failed");
        if (data.contains("entrance", Tag.TAG_LONG)) {
            state.entrance = BlockPos.of(data.getLong("entrance"));
        }
        state.inhabitants = data.getInt("inhabitants");
        if (data.contains("radius", Tag.TAG_INT)) {
            state.radius = data.getInt("radius");
        }
        var farms = data.getList("farms", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(8, farms.size()); i++) {
            var farm = farms.getCompound(i);
            if (farm.contains("station", Tag.TAG_LONG)) {
                state.farms.put(BlockPos.of(farm.getLong("station")), Arrays.stream(farm.getLongArray("crops"))
                        .limit(256).mapToObj(BlockPos::of).toList());
            }
        }
        state.patrol = Arrays.stream(data.getLongArray("patrol")).limit(8).mapToObj(BlockPos::of).toList();
        var landmarks = data.getList("landmarks", Tag.TAG_COMPOUND);
        var loaded = new java.util.ArrayList<VillageLandmark>();
        for (int i = 0; i < Math.min(VillageLandmark.LIMIT, landmarks.size()); i++) {
            var landmark = landmarks.getCompound(i);
            var role = landmark.getString("role");
            if (!role.isEmpty() && landmark.contains("pos", Tag.TAG_LONG)) {
                loaded.add(new VillageLandmark(role, BlockPos.of(landmark.getLong("pos"))));
            }
        }
        state.landmarks = List.copyOf(loaded);
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag data, HolderLookup.Provider registries) {
        if (plaza != null) {
            data.putLong("plaza", plaza.asLong());
            data.putBoolean("complete", complete);
            if (entrance != null) {
                int version = radius == OrganicVillagePlan.DISTRICT_RADIUS ? 3 : radius == 56 ? 1 : 2;
                data.putInt("plan_version", version);
                data.putInt("radius", radius);
                data.putLong("entrance", entrance.asLong());
            }
            data.putInt("inhabitants", inhabitants);
        }
        if (!farms.isEmpty()) {
            var entries = new ListTag();
            farms.forEach((station, crops) -> {
                var entry = new CompoundTag();
                entry.putLong("station", station.asLong());
                entry.putLongArray("crops", crops.stream().mapToLong(BlockPos::asLong).toArray());
                entries.add(entry);
            });
            data.put("farms", entries);
        }
        if (!patrol.isEmpty()) data.putLongArray("patrol", patrol.stream().mapToLong(BlockPos::asLong).toArray());
        if (!landmarks.isEmpty()) {
            var entries = new ListTag();
            for (var landmark : landmarks) {
                var entry = new CompoundTag();
                entry.putString("role", landmark.role());
                entry.putLong("pos", landmark.pos().asLong());
                entries.add(entry);
            }
            data.put("landmarks", entries);
        }
        if (preparing) {
            data.putBoolean("preparing", true);
        }
        if (failed) {
            data.putBoolean("failed", true);
        }
        return data;
    }
}
