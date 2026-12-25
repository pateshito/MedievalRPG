package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.stronghold.StrongholdStructure;

/**
 * Villages met while exploring. The overworld is split into square cells of {@value #CELL} blocks; each cell has one
 * spot, fixed by the world seed, and the first time a player comes within {@value #TRIGGER} blocks of it the culture
 * that suits its biome is drawn by weight and a medium village of that culture is looked for nearby. A cell is tried
 * once, whether a village fits or not, and no village rises within {@value #GAP} blocks of another.
 */
public final class WorldVillages {
    static final int CELL = 640;
    static final int TRIGGER = 320;
    static final int GAP = 360;
    static final int SPAWN_CLEAR = 640;
    private static final int SEARCH_RANGE = 192;
    private final MedievalVillagers villagers;
    private ProceduralSettlement.Search search;
    private long cell;

    public WorldVillages(MedievalVillagers villagers) {
        this.villagers = villagers;
    }

    public void onTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (search != null) {
            if (search.advance(level, villagers)) {
                if (search.result() == null) {
                    LogUtils.getLogger().debug("No {} village fits in world cell {}", search.culture().race(), new ChunkPos(cell));
                }
                // Only a finished search uses up the cell: one cut short by a stop is tried again after the restart.
                Settlements.get(level).visit(cell);
                search = null;
            }
            return;
        }
        if (level.getGameTime() % 100 != 0 || level.getChunkSource().getGenerator() instanceof FlatLevelSource) return;
        // The starting villages come first: no world village is planned while one is being prepared.
        var settlements = Settlements.get(level);
        for (var race : Culture.all().keySet()) {
            if (settlements.starterState(race).orElse(null) == Settlements.StarterState.PREPARING) return;
        }
        for (var player : level.players()) {
            int cx = Math.floorDiv(player.getBlockX(), CELL), cz = Math.floorDiv(player.getBlockZ(), CELL);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long key = ChunkPos.asLong(cx + dx, cz + dz);
                    if (settlements.visited(key)) continue;
                    var spot = spot(level.getSeed(), cx + dx, cz + dz);
                    if (spot.distSqr(player.blockPosition().atY(0)) > (long) TRIGGER * TRIGGER) continue;
                    if (settlements.nearCapital(spot.getX(), spot.getZ()) || StrongholdStructure.near(level, spot.getX(), spot.getZ(), ProceduralSettlement.STRONGHOLD_GAP) || settlements.everywhere().stream().anyMatch(other -> other.center.atY(0).distSqr(spot) < (long) GAP * GAP)) {
                        settlements.visit(key);
                        continue;
                    }
                    var culture = culture(level, spot, RandomSource.create(level.getSeed() ^ key));
                    // No human village by the world spawn, unless a human chose to start there.
                    boolean atSpawn = spot.distSqr(level.getSharedSpawnPos().atY(0)) < (long) SPAWN_CLEAR * SPAWN_CLEAR;
                    if (culture == null || atSpawn && culture.habitat() == Culture.Habitat.TOWNS) {
                        settlements.visit(key);
                        continue;
                    }
                    cell = key;
                    search = new ProceduralSettlement.Search(spot, culture, ProceduralSettlement.Size.WORLD, SEARCH_RANGE, false);
                    return;
                }
            }
        }
    }

    public void onStopping(ServerStoppingEvent event) {
        if (search != null) {
            search.release(event.getServer().overworld());
            if (search.result() != null) Settlements.get(event.getServer().overworld()).visit(cell);
            search = null;
        }
    }

    /** The cell's spot: somewhere in its middle part, so that neighbouring villages stay apart. */
    static BlockPos spot(long seed, int cellX, int cellZ) {
        var random = RandomSource.create(seed ^ Mth.getSeed(cellX, 17, cellZ));
        int margin = CELL / 5;
        return new BlockPos(cellX * CELL + margin + random.nextInt(CELL - 2 * margin), 0,
                cellZ * CELL + margin + random.nextInt(CELL - 2 * margin));
    }

    /**
     * The culture of the village at {@code spot}: drawn by weight among those whose biomes include the spot's. Oceans,
     * rivers and beaches get none; other land no culture likes gets humans.
     */
    static Culture culture(ServerLevel level, BlockPos spot, RandomSource random) {
        var chunks = level.getChunkSource();
        int y = chunks.getGenerator().getBaseHeight(spot.getX(), spot.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level,
                chunks.randomState());
        var biome = level.getUncachedNoiseBiome(QuartPos.fromBlock(spot.getX()), QuartPos.fromBlock(y),
                QuartPos.fromBlock(spot.getZ()));
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER)
                || biome.is(BiomeTags.IS_BEACH)) {
            return null;
        }
        var suited = Culture.all().values().stream().filter(culture -> culture.worldWeight() > 0 && culture.suits(biome)).toList();
        if (suited.isEmpty()) return Culture.all().get(Culture.HUMAN);
        int total = suited.stream().mapToInt(Culture::worldWeight).sum();
        int draw = random.nextInt(total);
        for (var culture : suited) {
            draw -= culture.worldWeight();
            if (draw < 0) return culture;
        }
        return suited.getLast();
    }
}
