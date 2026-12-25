package rpg.medievalrpg.stronghold;

import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Biome;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The strongholds of the evil peoples: small forts, where the towers of the pillagers would be; bastions, instead of the
 * woodland mansions, each with the lord of its people; and the one dark capital of the world, where their king sits. They
 * want land that is dry and not too steep, and keep away from where the world begins. The halls of the guilds are built the
 * same way, though nobody evil lives there: {@link GuildHalls}.
 */
public final class StrongholdStructure extends Structure {
    /** All the strongholds. */
    public static final TagKey<Structure> TAG = tag("stronghold");
    /** What the strongholds take the place of. */
    private static final TagKey<Structure> REPLACED = tag("replaced_by_strongholds");
    public static final MapCodec<StrongholdStructure> CODEC = RecordCodecBuilder.mapCodec(fields -> fields.group(settingsCodec(fields),
            Codec.STRING.fieldOf("plan").forGetter(structure -> structure.plan),
            Codec.intRange(0, 100_000).fieldOf("from_origin").forGetter(structure -> structure.fromOrigin),
            Codec.intRange(1, 128).fieldOf("steepest").forGetter(structure -> structure.steepest)).apply(fields, StrongholdStructure::new));

    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, Medievalrpg.MODID);
    private static final DeferredHolder<StructureType<?>, StructureType<StrongholdStructure>> TYPE = TYPES.register("stronghold", () -> () -> CODEC);
    static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE = PIECES.register("stronghold",
            () -> (StructurePieceType.ContextlessType) StrongholdPiece::new);

    private final String plan;
    private final int fromOrigin, steepest;

    private StrongholdStructure(StructureSettings settings, String plan, int fromOrigin, int steepest) {
        super(settings);
        this.plan = plan;
        this.fromOrigin = fromOrigin;
        this.steepest = steepest;
    }

    private static TagKey<Structure> tag(String path) {
        return TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path));
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
    }

    public enum Kind {FORT, BASTION, CAPITAL, HALL, LAIR, HARBOUR, ISLE}

    /** The key of its name: that of the people of a fort or a bastion, or that of the dark capital. */
    public String plan() {
        return plan;
    }

    public Kind kind() {
        return plan.equals(StrongholdPlans.FORTRESS) ? Kind.CAPITAL : plan.startsWith(GuildHalls.PLAN) ? Kind.HALL : plan.startsWith(LairPlans.PREFIX) ? Kind.LAIR : plan.equals(HarbourPlans.HARBOUR) ? Kind.HARBOUR : plan.startsWith(IslePlans.PREFIX) ? Kind.ISLE : plan.endsWith(BastionPlan.SUFFIX) ? Kind.BASTION : Kind.FORT;
    }

    /** The guild of a hall, or null for a stronghold. */
    public GuildHalls.@Nullable Guild guild() {
        for (var guild : GuildHalls.Guild.values()) if (guild.plan().equals(plan)) return guild;
        return null;
    }

    private boolean great() {
        return kind() == Kind.CAPITAL;
    }

    /** How far from its middle a stronghold of this kind reaches, slope included. */
    int reach() {
        return switch (kind()) {
            case FORT -> FortPlans.PAD + FortPlans.SLOPE;
            case BASTION -> BastionPlan.PAD + BastionPlan.SLOPE;
            case CAPITAL -> FortressPlan.PAD + FortressPlan.SLOPE;
            case HALL -> HallPlans.PAD + HallPlans.SLOPE;
            case LAIR -> LairPlans.pad(LairPlans.stage(plan)) + LairPlans.SLOPE;
            case HARBOUR -> HarbourPlans.PAD + HarbourPlans.SLOPE;
            case ISLE -> IslePlans.REACH + 1;
        };
    }

    /** How far from the middle of its chunk a harbour looks for a coast. */
    private static final int COAST = 48;

    private int strays() {
        return kind() == Kind.HARBOUR ? COAST : 0;
    }

    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext context) {
        // A harbour has looked at the biome of the water before it, and not at that of its own ground.
        return kind() == Kind.HARBOUR ? findGenerationPoint(context) : super.findValidGenerationPoint(context);
    }

    /** The best coast near the middle of the chunk: low ground behind, and before it water deep enough for the largest ship. */
    private Optional<GenerationStub> coast(GenerationContext context) {
        int mx = context.chunkPos().getBlockX(8), mz = context.chunkPos().getBlockZ(8), sea = context.chunkGenerator().getSeaLevel();
        if (Math.hypot(mx, mz) < fromOrigin) return Optional.empty();
        boolean wet = false;
        for (int dx = -80; dx <= 80 && !wet; dx += 40) for (int dz = -80; dz <= 80 && !wet; dz += 40) wet = fits(context, context.validBiome(), mx + dx, sea, mz + dz);
        if (!wet) return Optional.empty();
        var known = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        java.util.function.IntBinaryOperator height = (x, z) -> known.computeIfAbsent(BlockPos.asLong(x, 0, z), key -> context.chunkGenerator().getFirstOccupiedHeight(mx + x, mz + z,
                Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()) - sea);
        int bestX = 0, bestZ = 0, bestWay = -1, least = Integer.MAX_VALUE;
        for (int x = -COAST; x <= COAST; x += 8) for (int z = -COAST; z <= COAST; z += 8) for (int way = 0; way < 4; way++) {
            int score = coast(height, x, z, Blueprint.gateX(way), Blueprint.gateZ(way));
            if (score >= least || !fits(context, context.validBiome(), mx + x + Blueprint.gateX(way) * 40, sea, mz + z + Blueprint.gateZ(way) * 40)) continue;
            least = score;
            bestX = x;
            bestZ = z;
            bestWay = way;
        }
        if (bestWay < 0) return Optional.empty();
        int x = mx + bestX, z = mz + bestZ, reach = reach();
        var capital = ordered(context) ? null : capital(context);
        if (capital != null && Math.hypot(capital.getBlockX(8) - x, capital.getBlockZ(8) - z) < FortressPlan.PAD + FortressPlan.SLOPE + reach + CAPITAL_GAP) return Optional.empty();
        var centre = new BlockPos(x, sea, z);
        long seed = Blueprint.facing(context.random().nextLong(), bestWay);
        return Optional.of(new GenerationStub(centre, pieces -> pieces.addPiece(new StrongholdPiece(new StrongholdPlans.Key(plan, seed), centre,
                new BoundingBox(x - reach, sea - 40, z - reach, x + reach, sea + 50, z + reach)))));
    }

    /** The open sea, deep all around and with room for a ship to go about, but not so deep that the island would hang over it. */
    private Optional<GenerationStub> deep(GenerationContext context) {
        int x = context.chunkPos().getBlockX(8), z = context.chunkPos().getBlockZ(8), sea = context.chunkGenerator().getSeaLevel(), reach = reach();
        if (Math.hypot(x, z) < fromOrigin || !fits(context, context.validBiome(), x, sea, z)) return Optional.empty();
        for (int far = 0; far <= 84; far += 42) for (int k = 0; k < (far == 0 ? 1 : 8); k++) {
            int h = context.chunkGenerator().getFirstOccupiedHeight(x + (int) (Math.cos(k * Math.PI / 4) * far), z + (int) (Math.sin(k * Math.PI / 4) * far),
                    Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()) - sea;
            if (h > (far > 60 ? -6 : -9) || h < -46) return Optional.empty();
        }
        var centre = new BlockPos(x, sea, z);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(centre, pieces -> pieces.addPiece(new StrongholdPiece(new StrongholdPlans.Key(plan, seed), centre,
                new BoundingBox(x - reach, sea - 50, z - reach, x + reach, sea + 40, z + reach)))));
    }

    /** How bad a coast is with the sea towards ({@code ax}, {@code az}), or the greatest number there is if it will not do. {@code height} is over the water. */
    static int coast(java.util.function.IntBinaryOperator height, int x, int z, int ax, int az) {
        int score = 0;
        // So far ahead and to the side, and the least and the most it may be.
        int[][] asked = {{-16, 0, -1, 9}, {24, 0, -200, -4}, {56, 0, -200, -7}, {40, 0, -200, -6}, {-16, 16, -1, 11}, {-16, -16, -1, 11}, {24, 16, -200, -3}, {24, -16, -200, -3},
                {56, 16, -200, -6}, {56, -16, -200, -6}, {-24, 0, -1, 12}, {0, 0, -9, 6}};
        for (var one : asked) {
            int h = height.applyAsInt(x + ax * one[0] - az * one[1], z + az * one[0] + ax * one[1]);
            if (h < one[2] || h > one[3]) return Integer.MAX_VALUE;
            if (one[0] < 0) score += Math.abs(h - 1);
            else if (one[0] == 0) score += 2 * Math.abs(h + 1);
        }
        return score;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (kind() == Kind.HARBOUR) return coast(context);
        if (kind() == Kind.ISLE) return deep(context);
        // In the middle of its chunk, so that it reaches as far as a structure may on every side.
        int x = context.chunkPos().getBlockX(8), z = context.chunkPos().getBlockZ(8);
        int y = suits(context, context.validBiome(), x, z);
        if (y == Integer.MIN_VALUE) return Optional.empty();
        var capital = ordered(context) ? null : capital(context);
        if (great() && !ordered(context)) {
            if (!context.chunkPos().equals(capital)) return Optional.empty();
        } else if (capital != null && Math.hypot(capital.getBlockX(8) - x, capital.getBlockZ(8) - z) < FortressPlan.PAD + FortressPlan.SLOPE + reach() + CAPITAL_GAP) return Optional.empty();
        var centre = new BlockPos(x, y, z);
        int reach = reach();
        long seed = Blueprint.facing(context.random().nextLong(), gate(context, x, y, z));
        return Optional.of(new GenerationStub(centre, pieces -> pieces.addPiece(new StrongholdPiece(new StrongholdPlans.Key(plan, seed), centre,
                new BoundingBox(x - reach, Math.max(y - 40, context.heightAccessor().getMinBuildHeight()), z - reach, x + reach, y + (great() ? 125 : kind() == Kind.BASTION ? 80 : kind() == Kind.LAIR ? 70 : 50), z + reach)))));
    }

    /** The height of the ground a stronghold in the middle of a chunk would have, or {@link Integer#MIN_VALUE} if it cannot stand there. */
    private int suits(GenerationContext context, Predicate<Holder<Biome>> biomes, int x, int z) {
        if (Math.hypot(x, z) < fromOrigin || !fits(context, biomes, x, context.chunkGenerator().getSeaLevel() + 8, z)) return Integer.MIN_VALUE;
        int y = level(context, x, z);
        return y == Integer.MIN_VALUE || fits(context, biomes, x, y, z) ? y : Integer.MIN_VALUE;
    }

    /** Whether somebody asks for it with a command, which takes any biome, and not the world as it is made. */
    private static boolean ordered(GenerationContext context) {
        return context.registryAccess().registryOrThrow(Registries.BIOME).getHolder(Biomes.THE_VOID).filter(context.validBiome()).isPresent();
    }

    private static boolean fits(GenerationContext context, Predicate<Holder<Biome>> biomes, int x, int y, int z) {
        return biomes.test(context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), context.randomState().sampler()));
    }

    /** The only dark capital of a world, worked out once for each: the first place of its map, from the middle outwards, whose land will do. */
    private static final Map<RandomState, Optional<ChunkPos>> CAPITALS = new ConcurrentHashMap<>();
    /** How many cells of the map are tried to every side, and how far from the capital other strongholds stay. */
    private static final int CAPITAL_CELLS = 12, CAPITAL_GAP = 60;

    private static @Nullable ChunkPos capital(GenerationContext context) {
        return CAPITALS.computeIfAbsent(context.randomState(), ignored -> {
            for (var set : context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) for (var entry : set.structures()) {
                if (!(entry.structure().value() instanceof StrongholdStructure structure) || !structure.great() || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) continue;
                for (int ring = 0; ring <= CAPITAL_CELLS; ring++) for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    var chunk = placement.getPotentialStructureChunk(context.seed(), dx * placement.spacing(), dz * placement.spacing());
                    if (structure.suits(context, structure.biomes()::contains, chunk.getBlockX(8), chunk.getBlockZ(8)) != Integer.MIN_VALUE) return Optional.of(chunk);
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    /** Where the dark capital of a world stands, whether or not anybody has seen it. It may take a moment the first time, in any thread. */
    public static Optional<BlockPos> capital(ServerLevel level) {
        return nearest(level, BlockPos.ZERO, Kind.CAPITAL, null, CAPITAL_CELLS);
    }

    /** The side with the easiest way in: dry, and neither a climb nor a drop. */
    private int gate(GenerationContext context, int x, int y, int z) {
        int best = 0, least = Integer.MAX_VALUE, sea = context.chunkGenerator().getSeaLevel(), first = context.random().nextInt(4);
        for (int k = 0; k < 4; k++) {
            int way = (first + k) % 4, bad = 0;
            for (int far = reach(); far <= reach() + 32; far += 16) {
                int h = context.chunkGenerator().getFirstOccupiedHeight(x + Blueprint.gateX(way) * far, z + Blueprint.gateZ(way) * far,
                        Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                bad += Math.abs(h - y) + (h < sea - 1 ? 60 : 0);
            }
            if (bad < least) {
                least = bad;
                best = way;
            }
        }
        return best;
    }

    /** The height of the ground a stronghold here would have, or {@link Integer#MIN_VALUE} if the land will not do. */
    private int level(GenerationContext context, int x, int z) {
        int sea = context.chunkGenerator().getSeaLevel(), rings = great() ? 4 : kind() == Kind.BASTION ? 3 : 2, wet = 0, count = 0;
        var heights = new int[1 + rings * 8];
        for (int ring = 0; ring <= rings; ring++) for (int k = 0; k < (ring == 0 ? 1 : 8); k++) {
            double angle = (k + ring * 0.5) * Math.PI / 4, far = (reach() - 6.0) * ring / rings;
            int h = context.chunkGenerator().getFirstOccupiedHeight(x + (int) (Math.cos(angle) * far), z + (int) (Math.sin(angle) * far),
                    Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            if (h < sea - 1 && ++wet > heights.length / 6) return Integer.MIN_VALUE;
            heights[count++] = Math.max(h, sea);
        }
        java.util.Arrays.sort(heights);
        int spare = count / 10;
        if (heights[count - 1 - spare] - heights[spare] > steepest || heights[count - 1] > sea + (kind() == Kind.LAIR ? 170 : 110)) return Integer.MIN_VALUE;
        return heights[count / 2];
    }

    @Override
    public StructureType<?> type() {
        return TYPE.get();
    }

    // ---- their place in the world

    /** Whether the world must not build {@code structure}, as a stronghold stands for it. */
    public static boolean replaced(Holder<Structure> structure) {
        return structure.is(REPLACED);
    }

    /** Whether {@code set} holds nothing but what strongholds stand for. */
    public static boolean replaced(StructureSet set) {
        return !set.structures().isEmpty() && set.structures().stream().allMatch(entry -> replaced(entry.structure()));
    }

    private record Spot(ServerLevel level, StructureSet set, long chunk) {}

    private record Found(StrongholdStructure structure, BlockPos at) {}

    /** Where strongholds will stand, worked out once. */
    private static final Map<Spot, Optional<Found>> SPOTS = new ConcurrentHashMap<>();

    public static void forget() {
        SPOTS.clear();
        CAPITALS.clear();
    }

    /**
     * Whether a stronghold stands, or will when its land is made, less than {@code clear} blocks from its edge to a place.
     * Works from the seed alone, in any thread, so that villages can keep away from those nobody has seen.
     */
    public static boolean near(ServerLevel level, int x, int z, int clear) {
        for (var set : level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) {
            if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)
                    || set.structures().stream().noneMatch(entry -> entry.structure().value() instanceof StrongholdStructure)) continue;
            int widest = set.structures().stream().map(entry -> entry.structure().value())
                    .mapToInt(structure -> structure instanceof StrongholdStructure stronghold ? stronghold.reach() + stronghold.strays() : 0).max().orElse(0);
            int cell = placement.spacing() * 16, far = clear + widest;
            for (int cx = Math.floorDiv(x - far, cell); cx <= Math.floorDiv(x + far, cell); cx++) for (int cz = Math.floorDiv(z - far, cell); cz <= Math.floorDiv(z + far, cell); cz++) {
                var chunk = placement.getPotentialStructureChunk(level.getSeed(), cx * placement.spacing(), cz * placement.spacing());
                if (Math.hypot(chunk.getBlockX(8) - x, chunk.getBlockZ(8) - z) > far) continue;
                var found = stands(level, set, placement, chunk).orElse(null);
                if (found != null && Math.hypot(found.at.getX() - x, found.at.getZ() - z) < clear + found.structure.reach()) return true;
            }
        }
        return false;
    }

    /** An island with a treasure: its plan and its middle. */
    public record Isle(String plan, BlockPos at) {}

    /** The nearest island that {@code wanted} lets through, like {@link #nearest}. */
    public static Optional<Isle> isle(ServerLevel level, BlockPos from, int cells, Predicate<BlockPos> wanted) {
        return search(level, from, Kind.ISLE, found -> wanted.test(found.at), cells).map(found -> new Isle(found.structure.plan, found.at));
    }

    /** The island that {@code pos} is on. */
    public static Optional<Isle> isleAt(ServerLevel level, BlockPos pos) {
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var start : level.structureManager().startsForStructure(new ChunkPos(pos), structure -> structures.wrapAsHolder(structure).is(TAG))) {
            if (!start.getBoundingBox().isInside(pos) || !(start.getStructure() instanceof StrongholdStructure stronghold) || stronghold.kind() != Kind.ISLE) continue;
            for (var piece : start.getPieces()) if (piece instanceof StrongholdPiece found) return Optional.of(new Isle(stronghold.plan, found.centre()));
        }
        return Optional.empty();
    }

    /**
     * The nearest stronghold of a kind, that of {@code plan} if it is not null, among those of the map cells up to
     * {@code cells} away. Like {@link #near}, it needs no chunk and may run in any thread.
     */
    public static Optional<BlockPos> nearest(ServerLevel level, BlockPos from, Kind kind, @Nullable String plan, int cells) {
        return search(level, from, kind, found -> plan == null || found.structure.plan.equals(plan), cells).map(found -> new BlockPos(found.at.getX(), from.getY(), found.at.getZ()));
    }

    private static Optional<Found> search(ServerLevel level, BlockPos from, Kind kind, Predicate<Found> wanted, int cells) {
        Found best = null;
        double least = Double.MAX_VALUE;
        for (var set : level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) {
            if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)
                    || set.structures().stream().noneMatch(entry -> entry.structure().value() instanceof StrongholdStructure stronghold && stronghold.kind() == kind)) continue;
            int cell = placement.spacing() * 16, cx = Math.floorDiv(from.getX(), cell), cz = Math.floorDiv(from.getZ(), cell);
            for (int ring = 0; ring <= cells; ring++) {
                // Nothing of this ring or the ones after it can be nearer than what has been found.
                if (least < (ring - 1.0) * cell) break;
                for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    var chunk = placement.getPotentialStructureChunk(level.getSeed(), (cx + dx) * placement.spacing(), (cz + dz) * placement.spacing());
                    if (Math.hypot(chunk.getBlockX(8) - from.getX(), chunk.getBlockZ(8) - from.getZ()) - (kind == Kind.HARBOUR ? COAST * 1.5 : 0) >= least) continue;
                    var found = stands(level, set, placement, chunk).filter(one -> one.structure.kind() == kind && wanted.test(one)).orElse(null);
                    double far = found == null ? least : Math.hypot(found.at.getX() - from.getX(), found.at.getZ() - from.getZ());
                    if (far >= least) continue;
                    least = far;
                    best = found;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Optional<Found> stands(ServerLevel level, StructureSet set, RandomSpreadStructurePlacement placement, ChunkPos chunk) {
        return SPOTS.computeIfAbsent(new Spot(level, set, chunk.toLong()), ignored -> work(level, set, placement, chunk));
    }

    /** Chooses among the strongholds of a set exactly as the game does when it makes the chunk. */
    private static Optional<Found> work(ServerLevel level, StructureSet set, RandomSpreadStructurePlacement placement, ChunkPos chunk) {
        var chunks = level.getChunkSource();
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()
                || !placement.isStructureChunk(chunks.getGeneratorState(), chunk.x, chunk.z)) return Optional.empty();
        var left = new ArrayList<>(set.structures());
        var random = new WorldgenRandom(new LegacyRandomSource(0));
        random.setLargeFeatureSeed(level.getSeed(), chunk.x, chunk.z);
        int total = left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        while (!left.isEmpty()) {
            int at = 0;
            if (left.size() > 1) for (int pick = random.nextInt(total); (pick -= left.get(at).weight()) >= 0; at++);
            var entry = left.remove(at);
            total -= entry.weight();
            var structure = entry.structure().value();
            var context = new GenerationContext(level.registryAccess(), chunks.getGenerator(), chunks.getGenerator().getBiomeSource(), chunks.randomState(),
                    level.getStructureManager(), level.getSeed(), chunk, level, structure.biomes()::contains);
            var point = structure instanceof StrongholdStructure ? structure.findValidGenerationPoint(context) : Optional.<GenerationStub>empty();
            if (point.isPresent()) return Optional.of(new Found((StrongholdStructure) structure, point.get().position()));
        }
        return Optional.empty();
    }
}
