package rpg.medievalrpg.hold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.common.Tags;
import rpg.medievalrpg.village.Settlement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A look around the village of a player, a little at every turn: first its land chunk by chunk, for whatever tells a
 * building from another, and then the room around each. What it finds takes the place of what was known before; what is
 * in a part of the world that is not loaded stays as it was.
 */
final class Survey {
    private static final int BEAUTIES = 14;
    private final Hold hold;
    private final Settlement village;
    private final List<ChunkPos> land = new ArrayList<>();
    private final Set<Long> unseen = new HashSet<>();
    private final Map<BlockPos, Kind> stations = new LinkedHashMap<>();
    private final List<BlockPos> beds = new ArrayList<>(), barrels = new ArrayList<>(), fields = new ArrayList<>();
    private final Map<Block, Integer> pretty = new HashMap<>();
    private final List<Rooms.Room> rooms = new ArrayList<>();
    private final List<Building> found = new ArrayList<>();
    private List<BlockPos> asked;
    private int next;

    Survey(Hold hold, Settlement village) {
        this.hold = hold;
        this.village = village;
        int radius = village.radius();
        for (int x = SectionPos.blockToSectionCoord(village.center.getX() - radius); x <= SectionPos.blockToSectionCoord(village.center.getX() + radius - 1); x++) {
            for (int z = SectionPos.blockToSectionCoord(village.center.getZ() - radius); z <= SectionPos.blockToSectionCoord(village.center.getZ() + radius - 1); z++) land.add(new ChunkPos(x, z));
        }
    }

    /** Whether {@code state} says something of the place it is in. */
    static boolean counts(BlockState state) {
        if (state.isAir()) return false;
        if (Kind.of(state) != null || pretty(state)) return true;
        for (var kind : Kind.values()) for (var need : kind.needs) if (need.what().test(state)) return true;
        return false;
    }

    /** What is there only to be looked at. */
    static boolean pretty(BlockState state) {
        return state.is(BlockTags.FLOWERS) || state.is(BlockTags.FLOWER_POTS) || state.is(BlockTags.WOOL_CARPETS) || state.is(BlockTags.CANDLES) || state.getBlock() instanceof LanternBlock
                || state.getBlock() instanceof BannerBlock || state.getBlock() instanceof WallBannerBlock || state.is(Tags.Blocks.BOOKSHELVES) || state.is(Blocks.DECORATED_POT) || state.is(Blocks.CHERRY_LEAVES)
                || state.is(Blocks.JACK_O_LANTERN) || state.is(BlockTags.CAMPFIRES) || state.is(Tags.Blocks.GLAZED_TERRACOTTAS) || state.is(Blocks.AMETHYST_CLUSTER) || state.is(Blocks.SEA_LANTERN) || state.is(BlockTags.CORALS);
    }

    /** One piece of the work; true when all of it is done. */
    boolean step(ServerLevel level) {
        if (next < land.size()) {
            scan(level, land.get(next++));
            return false;
        }
        if (asked == null) {
            asked = new ArrayList<>(stations.keySet());
            // The halls first; then the others in the order they stand in, so that nothing changes from one time to another.
            asked.sort(Comparator.comparing((BlockPos pos) -> stations.get(pos)).thenComparing(Comparator.naturalOrder()));
            next = land.size();
        }
        int at = next++ - land.size();
        if (at < asked.size()) {
            judge(level, asked.get(at), stations.get(asked.get(at)));
            return false;
        }
        at -= asked.size();
        if (at < barrels.size()) {
            if (seen(barrels.get(at)) == null) store(level, barrels.get(at));
            return false;
        }
        at -= barrels.size();
        if (at < beds.size()) {
            house(level, beds.get(at));
            return false;
        }
        finish(level);
        return true;
    }

    private void scan(ServerLevel level, ChunkPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) {
            unseen.add(pos.toLong());
            return;
        }
        int low = village.center.getY() - 40, high = village.center.getY() + 72;
        for (int index = 0; index < chunk.getSectionsCount(); index++) {
            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
            var section = chunk.getSection(index);
            if (bottom + 15 < low || bottom >= high || section.hasOnlyAir() || !section.maybeHas(state -> Kind.of(state) != null || state.is(BlockTags.BEDS) || state.is(Tags.Blocks.BARRELS) || state.is(Blocks.FARMLAND) || pretty(state))) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var state = section.getBlockState(x, y, z);
                if (state.isAir()) continue;
                var kind = Kind.of(state);
                boolean bed = kind == null && state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD, barrel = kind == null && state.is(Tags.Blocks.BARRELS), field = kind == null && state.is(Blocks.FARMLAND);
                if (kind != null || bed || barrel || field) {
                    var at = new BlockPos(pos.getBlockX(x), bottom + y, pos.getBlockZ(z));
                    if (!village.contains(at)) continue;
                    if (kind != null) stations.put(at, kind);
                    else (bed ? beds : barrel ? barrels : fields).add(at);
                }
                if (pretty(state)) pretty.merge(state.getBlock(), 1, Integer::sum);
            }
        }
    }

    private Rooms.Room room(ServerLevel level, BlockPos station) {
        var known = seen(station);
        if (known != null) return known;
        var room = Rooms.around(level, station);
        rooms.add(room);
        return room;
    }

    @org.jetbrains.annotations.Nullable
    private Rooms.Room seen(BlockPos station) {
        for (var room : rooms) if (room.things().containsKey(station) && room.lacks().isEmpty()) return room;
        return null;
    }

    private void judge(ServerLevel level, BlockPos station, Kind kind) {
        if (kind.open) {
            outside(level, station, kind);
            return;
        }
        // The table is where it is: another one in the village is only a table.
        if (kind == Kind.HALL && !station.equals(hold.table)) return;
        var room = room(level, station);
        // One building for all the stations of a kind under one roof.
        for (int k = 0; k < found.size(); k++) {
            var other = found.get(k);
            if (other.kind() != kind || !room.lacks().isEmpty() || !room.things().containsKey(other.station())) continue;
            int jobs = Math.min(Math.max(1, room.cells().size() / 8), 3) * kind.hands;
            found.set(k, new Building(kind, other.station(), other.work(), other.door(), Math.min(jobs, other.jobs() + kind.hands), other.beds(), other.area(), other.size(), other.height(), other.comfort(), other.lacks(), other.has(), other.wants()));
            return;
        }
        var work = station;
        // Whoever keeps the shop stands by the barrel, where the goods are.
        if (kind == Kind.MARKET) for (var thing : room.things().entrySet()) if (thing.getValue().is(Blocks.BARREL)) work = thing.getKey();
        add(kind, station, work, room, kind.hands, kind == Kind.BARRACKS ? bedsIn(room) : List.of());
    }

    private void add(Kind kind, BlockPos station, BlockPos work, Rooms.Room room, int jobs, List<BlockPos> beds) {
        String lacks = room.lacks();
        int has = 0, wants = 0;
        if (lacks.isEmpty()) for (var need : kind.needs) {
            int there = (int) room.things().entrySet().stream().filter(thing -> need.what().test(thing.getValue()) && (!(thing.getValue().getBlock() instanceof BedBlock) || thing.getValue().getValue(BedBlock.PART) == BedPart.HEAD)).count();
            if (there >= need.count()) continue;
            lacks = need.key();
            has = there;
            wants = need.count();
            break;
        }
        if (!lacks.isEmpty() && kind.shy()) return;
        found.add(new Building(kind, station, work.immutable(), room.door() == null ? station : room.door().immutable(), jobs, beds, room.cells().isEmpty() ? around(station, 2) : room.area(), room.cells().size(), room.height(), comfort(room, Math.max(1, beds.size())), lacks, has, wants));
    }

    private void outside(ServerLevel level, BlockPos station, Kind kind) {
        for (var other : found) if (other.kind() == kind && other.station().closerThan(station, kind == Kind.FARM ? 6 : Kind.REACH)) return;
        String lacks = "";
        int has = 0, wants = 0;
        var counted = new int[kind.needs.size()];
        for (var pos : BlockPos.betweenClosed(station.offset(-Kind.REACH, -Kind.HIGH, -Kind.REACH), station.offset(Kind.REACH, Kind.HIGH, Kind.REACH))) {
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            for (int k = 0; k < counted.length; k++) if (kind.needs.get(k).what().test(state)) counted[k]++;
        }
        for (int k = 0; k < counted.length && lacks.isEmpty(); k++) if (counted[k] < kind.needs.get(k).count()) {
            lacks = kind.needs.get(k).key();
            has = counted[k];
            wants = kind.needs.get(k).count();
        }
        if (!lacks.isEmpty() && kind.shy()) return;
        int jobs = kind == Kind.FARM ? Math.clamp(1 + counted[0] / 45, 1, 4) : kind.hands;
        found.add(new Building(kind, station, station, station, jobs, List.of(), around(station, kind == Kind.FARM ? Kind.REACH : 4), counted.length == 0 ? 0 : counted[0], 0, 0, lacks, has, wants));
    }

    private static int[] around(BlockPos at, int reach) {
        return new int[]{at.getX() - reach, at.getZ() - reach, at.getX() + reach, at.getZ() + reach};
    }

    /** The barrels of a room where nobody sleeps nor works at anything else are the store. */
    private void store(ServerLevel level, BlockPos barrel) {
        var room = room(level, barrel);
        if (!room.lacks().isEmpty()) return;
        for (var thing : room.things().entrySet()) if (thing.getValue().getBlock() instanceof BedBlock || stations.containsKey(thing.getKey())) return;
        add(Kind.STORE, barrel, barrel, room, 1, List.of());
    }

    private static List<BlockPos> bedsIn(Rooms.Room room) {
        return room.things().entrySet().stream().filter(thing -> thing.getValue().getBlock() instanceof BedBlock && thing.getValue().getValue(BedBlock.PART) == BedPart.HEAD).map(thing -> thing.getKey().immutable()).sorted().toList();
    }

    private void house(ServerLevel level, BlockPos bed) {
        for (var known : found) if (known.beds().contains(bed)) return;
        var room = room(level, bed);
        var inside = room.lacks().isEmpty() ? bedsIn(room) : List.of(bed);
        // Those of an inn are for whoever is passing by.
        for (var known : found) if (known.kind() == Kind.INN && known.whole() && room.things().containsKey(known.station())) return;
        var first = inside.isEmpty() ? bed : inside.getFirst();
        add(Kind.HOUSE, first, first, room, 0, inside.isEmpty() ? List.of(bed) : inside);
    }

    /** How good a room is to live in: space for each, a high ceiling, light and things to look at. */
    private static int comfort(Rooms.Room room, int people) {
        if (room.cells().isEmpty()) return 0;
        int space = Math.min(40, room.cells().size() * 5 / people), high = Math.min(10, room.height() * 3);
        long looks = room.things().values().stream().filter(Survey::pretty).map(BlockState::getBlock).distinct().count();
        return (int) Math.min(100, space + high + looks * 10);
    }

    private void finish(ServerLevel level) {
        // What could not be looked at is as it was.
        for (var before : hold.buildings) {
            if (!unseen.contains(ChunkPos.asLong(before.station())) || found.stream().anyMatch(one -> one.station().equals(before.station()))) continue;
            found.add(before);
        }
        // What was burnt is being mended: until then it is what it was.
        if (rpg.medievalrpg.dragon.Scorch.left(level, hold.center) > 0) for (var before : hold.buildings) {
            // Unless somebody has taken away what it is known by.
            var mark = level.isLoaded(before.station()) ? level.getBlockState(before.station()) : null;
            if (!before.whole() || mark == null || before.kind().station() != null && !mark.is(before.kind().station()) && Kind.of(mark) != before.kind()) continue;
            var same = found.stream().filter(one -> one.kind() == before.kind() && (one.station().equals(before.station()) || one.beds().stream().anyMatch(before.beds()::contains))).toList();
            // One that has grown meanwhile is what it is now.
            if (same.size() == 1 && same.getFirst().whole() && same.getFirst().size() >= before.size()) continue;
            found.removeAll(same);
            found.add(before);
        }
        hold.buildings = List.copyOf(found);
        if (unseen.isEmpty()) hold.beauty = (int) Math.min(100, pretty.values().stream().filter(count -> count >= 2).count() * 100 / BEAUTIES);
        var crops = new HashMap<BlockPos, List<BlockPos>>();
        for (var farm : hold.whole(Kind.FARM)) {
            crops.put(farm.work(), fields.stream().filter(field -> Math.abs(field.getX() - farm.station().getX()) <= Kind.REACH && Math.abs(field.getZ() - farm.station().getZ()) <= Kind.REACH
                    && Math.abs(field.getY() - farm.station().getY()) <= Kind.HIGH).map(BlockPos::above).limit(512).toList());
        }
        Holds.furnish(level, hold, village, crops);
    }
}
