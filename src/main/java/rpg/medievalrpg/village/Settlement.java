package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import rpg.medievalrpg.player.character.Side;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A village built by the mod: its race, its district (a box around the centre that reaches {@link #below} blocks down
 * and {@link #above} up), where players appear in it and what the map and the workers need from it.
 */
public final class Settlement {
    /** Plaza or main hall: the key of the village for its residents, guild and errands. */
    public final BlockPos center;
    public final ResourceLocation race;
    public final Culture.Habitat habitat;
    /** The starting village of its race: new characters of that race appear here. */
    public final boolean starter;
    /** The village built before villages had a race: its residents are of every race. */
    final boolean legacy;
    int radius;
    int below;
    int above;
    BlockPos spawn;
    BlockPos gate;
    int inhabitants;
    List<VillageLandmark> landmarks = List.of();
    List<BlockPos> patrol = List.of();
    /** The capital of the world: residents of every race, and a tower only those with the king's pass may enter. */
    boolean capital;
    /** The capital of the Legion, inside the dark fortress: its garrison is of soldiers and not of villagers. */
    boolean dark;
    /** The player who founded it, if one did, and whom that player fights for. */
    @org.jetbrains.annotations.Nullable java.util.UUID owner;
    private boolean evil;
    /** Where the bell of a player's village is; found again each time, so it is not saved. */
    @org.jetbrains.annotations.Nullable private BlockPos square;
    /** Posts whose guards stand there day and night. */
    java.util.Set<BlockPos> sentries = java.util.Set.of();
    final Map<BlockPos, List<BlockPos>> farms = new HashMap<>();

    Settlement(BlockPos center, ResourceLocation race, Culture.Habitat habitat, boolean starter, boolean legacy) {
        this.center = center.immutable();
        this.race = race;
        this.habitat = habitat;
        this.starter = starter;
        this.legacy = legacy;
    }

    public int radius() {
        return radius;
    }

    public BlockPos spawn() {
        return spawn == null ? center : spawn;
    }

    public List<VillageLandmark> landmarks() {
        return landmarks;
    }

    public List<BlockPos> patrol() {
        return patrol;
    }

    public boolean legacy() {
        return legacy;
    }

    public boolean capital() {
        return capital;
    }

    public boolean dark() {
        return dark;
    }

    /** Whether it is one of the two capitals, with people of many races and far larger than any village. */
    public boolean great() {
        return capital || dark;
    }

    public Side side() {
        return dark || evil ? Side.EVIL : Side.GOOD;
    }

    /** Whether it was founded by a player ({@link rpg.medievalrpg.hold.Holds}). Those are not among {@link Settlements#all()}. */
    public boolean owned() {
        return owner != null;
    }

    /** A village a player founds at {@code center}. */
    public static Settlement own(BlockPos center, ResourceLocation race, Side side, java.util.UUID owner, int radius) {
        var village = new Settlement(center, race, Culture.of(race).habitat(), false, false);
        village.owner = owner;
        village.evil = side == Side.EVIL;
        village.reach(radius);
        return village;
    }

    /** The middle of what goes on in it: that of a player gathers around its bell. */
    public BlockPos square() {
        return square == null ? center : square;
    }

    public void square(@org.jetbrains.annotations.Nullable BlockPos square) {
        this.square = square;
    }

    /** How far the village of a player reaches now, and whom it fights for. */
    public void reach(int radius) {
        this.radius = radius;
        below = 40;
        above = 72;
    }

    public void side(Side side) {
        evil = side == Side.EVIL;
    }

    /** What there is in the village of a player: its buildings for the map, the round of its guards, its fields and where one arrives. */
    public void furnish(List<VillageLandmark> landmarks, List<BlockPos> patrol, Map<BlockPos, List<BlockPos>> farms, BlockPos spawn) {
        this.landmarks = List.copyOf(landmarks);
        this.patrol = List.copyOf(patrol);
        this.farms.clear();
        this.farms.putAll(farms);
        this.spawn = spawn;
    }

    public boolean sentry(BlockPos post) {
        return sentries.contains(post);
    }

    /** Whether {@code pos} lies in the district. */
    public boolean contains(BlockPos pos) {
        int dx = pos.getX() - center.getX(), dy = pos.getY() - center.getY(), dz = pos.getZ() - center.getZ();
        return dx >= -radius && dx < radius && dz >= -radius && dz < radius && dy >= -below && dy < above;
    }

    /** The key under which the village keeps its name. The legacy village kept the starter's. */
    public String nameKey() {
        return legacy ? VillageWelcome.STARTER_KEY : "settlement@" + center.getX() + "," + center.getY() + "," + center.getZ();
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putLong("center", center.asLong());
        tag.putString("race", race.toString());
        tag.putString("habitat", habitat.getSerializedName());
        tag.putBoolean("starter", starter);
        if (legacy) tag.putBoolean("legacy", true);
        if (capital) tag.putBoolean("capital", true);
        if (dark) tag.putBoolean("dark", true);
        if (owner != null) tag.putUUID("owner", owner);
        if (evil) tag.putBoolean("evil", true);
        if (!sentries.isEmpty()) tag.putLongArray("sentries", sentries.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putInt("radius", radius);
        tag.putInt("below", below);
        tag.putInt("above", above);
        if (spawn != null) tag.putLong("spawn", spawn.asLong());
        if (gate != null) tag.putLong("gate", gate.asLong());
        tag.putInt("inhabitants", inhabitants);
        var marks = new ListTag();
        for (var landmark : landmarks) {
            var entry = new CompoundTag();
            entry.putString("role", landmark.role());
            entry.putLong("pos", landmark.pos().asLong());
            marks.add(entry);
        }
        tag.put("landmarks", marks);
        tag.putLongArray("patrol", patrol.stream().mapToLong(BlockPos::asLong).toArray());
        var fields = new ListTag();
        farms.forEach((station, crops) -> {
            var entry = new CompoundTag();
            entry.putLong("station", station.asLong());
            entry.putLongArray("crops", crops.stream().mapToLong(BlockPos::asLong).toArray());
            fields.add(entry);
        });
        tag.put("farms", fields);
        return tag;
    }

    static Settlement load(CompoundTag tag) {
        var race = ResourceLocation.tryParse(tag.getString("race"));
        if (race == null || !tag.contains("center", Tag.TAG_LONG)) return null;
        var habitat = Arrays.stream(Culture.Habitat.values())
                .filter(value -> value.getSerializedName().equals(tag.getString("habitat")))
                .findFirst().orElse(Culture.of(race).habitat());
        var settlement = new Settlement(BlockPos.of(tag.getLong("center")), race, habitat, tag.getBoolean("starter"),
                tag.getBoolean("legacy"));
        settlement.radius = Math.max(8, tag.getInt("radius"));
        settlement.capital = tag.getBoolean("capital");
        settlement.dark = tag.getBoolean("dark");
        settlement.owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        settlement.evil = tag.getBoolean("evil");
        settlement.sentries = Arrays.stream(tag.getLongArray("sentries")).limit(64).mapToObj(BlockPos::of)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        settlement.below = tag.getInt("below");
        settlement.above = tag.getInt("above");
        if (tag.contains("spawn", Tag.TAG_LONG)) settlement.spawn = BlockPos.of(tag.getLong("spawn"));
        if (tag.contains("gate", Tag.TAG_LONG)) settlement.gate = BlockPos.of(tag.getLong("gate"));
        settlement.inhabitants = tag.getInt("inhabitants");
        var marks = new ArrayList<VillageLandmark>();
        var list = tag.getList("landmarks", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(VillageLandmark.LIMIT, list.size()); i++) {
            var entry = list.getCompound(i);
            if (!entry.getString("role").isEmpty()) {
                marks.add(new VillageLandmark(entry.getString("role"), BlockPos.of(entry.getLong("pos"))));
            }
        }
        settlement.landmarks = List.copyOf(marks);
        settlement.patrol = Arrays.stream(tag.getLongArray("patrol")).limit(16).mapToObj(BlockPos::of).toList();
        var fields = tag.getList("farms", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(16, fields.size()); i++) {
            var entry = fields.getCompound(i);
            settlement.farms.put(BlockPos.of(entry.getLong("station")), Arrays.stream(entry.getLongArray("crops"))
                    .limit(512).mapToObj(BlockPos::of).toList());
        }
        return settlement;
    }
}
