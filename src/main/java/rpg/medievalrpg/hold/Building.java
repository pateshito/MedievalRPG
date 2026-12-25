package rpg.medievalrpg.hold;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Arrays;
import java.util.List;

/**
 * A building the village has recognised. {@code work} is where whoever works there stands by, {@code beds} those that may
 * be lived in, {@code area} its ground ({minX, minZ, maxX, maxZ}), {@code comfort} from 0 to 100 how good it is to live
 * in, and {@code lacks} the key of what it is short of, with how many there are of how many; empty when it is whole.
 */
public record Building(Kind kind, BlockPos station, BlockPos work, BlockPos door, int jobs, List<BlockPos> beds, int[] area, int size, int height, int comfort, String lacks, int has, int wants) {
    public boolean whole() {
        return lacks.isEmpty();
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("kind", kind.getSerializedName());
        tag.putLong("station", station.asLong());
        tag.putLong("work", work.asLong());
        tag.putLong("door", door.asLong());
        tag.putInt("jobs", jobs);
        tag.putLongArray("beds", beds.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putIntArray("area", area);
        tag.putInt("size", size);
        tag.putInt("height", height);
        tag.putInt("comfort", comfort);
        tag.putString("lacks", lacks);
        tag.putInt("has", has);
        tag.putInt("wants", wants);
        return tag;
    }

    static Building load(CompoundTag tag) {
        var kind = Arrays.stream(Kind.values()).filter(one -> one.getSerializedName().equals(tag.getString("kind"))).findFirst().orElse(null);
        var area = tag.getIntArray("area");
        if (kind == null || area.length != 4) return null;
        return new Building(kind, BlockPos.of(tag.getLong("station")), BlockPos.of(tag.getLong("work")), BlockPos.of(tag.getLong("door")), tag.getInt("jobs"),
                Arrays.stream(tag.getLongArray("beds")).mapToObj(BlockPos::of).toList(), area, tag.getInt("size"), tag.getInt("height"), tag.getInt("comfort"), tag.getString("lacks"), tag.getInt("has"), tag.getInt("wants"));
    }
}
