package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;

/** A stronghold as a single piece: every chunk copies its slice of the {@link Blueprint} and joins it to the land. */
public final class StrongholdPiece extends StructurePiece {
    /** How deep a hole in the land is filled under the walls. */
    private static final int FOUNDATIONS = 48;
    private static final int UPDATE = 2 | 16;
    private final StrongholdPlans.Key key;
    private final BlockPos centre;

    StrongholdPiece(StrongholdPlans.Key key, BlockPos centre, BoundingBox box) {
        super(StrongholdStructure.PIECE.get(), 0, box);
        this.key = key;
        this.centre = centre;
    }

    public StrongholdPiece(CompoundTag tag) {
        super(StrongholdStructure.PIECE.get(), tag);
        key = new StrongholdPlans.Key(tag.getString("Plan"), tag.getLong("Seed"));
        centre = BlockPos.of(tag.getLong("Centre"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Plan", key.plan());
        tag.putLong("Seed", key.seed());
        tag.putLong("Centre", centre.asLong());
    }

    StrongholdPlans.Key key() {
        return key;
    }

    public BlockPos centre() {
        return centre;
    }

    /** Where the king of the dark capital waits, and the houses of its people, as they stand in the world. */
    public List<House> houses() {
        return StrongholdPlans.get(key).houses.stream().map(house -> new House(house.role(), house.faction(), centre.offset(house.door()), house.front(),
                centre.offset(house.station()), house.beds().stream().map(centre::offset).toList(), centre.offset(house.from()), centre.offset(house.to()))).toList();
    }

    /** A place drawn at these distances from the middle, before the stronghold was turned towards its gate. */
    public BlockPos place(int x, int y, int z) {
        return centre.offset(StrongholdPlans.get(key).at(x, y, z));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        var plan = StrongholdPlans.get(key);
        var pos = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            if (plan.land != null) {
                shore(level, plan, centre, pos, x, z);
                continue;
            }
            int dx = x - centre.getX(), dz = z - centre.getZ();
            double edge = Blueprint.octagon(dx, dz) - plan.pad;
            if (edge <= 0) column(level, plan, centre, pos, x, z, dx, dz);
            else if (edge <= plan.slope) slope(level, plan, centre, pos, x, z, dx, dz, edge);
        }
        for (var chest : plan.chests) {
            var at = centre.offset(chest.at());
            if (box.isInside(at)) RandomizableContainer.setBlockEntityLootTable(level, random, at, chest.loot());
        }
        for (var trap : plan.traps) {
            var at = centre.offset(trap.at());
            if (box.isInside(at)) RandomizableContainer.setBlockEntityLootTable(level, random, at, trap.loot());
        }
        for (var one : plan.filled) {
            var at = centre.offset(one.at());
            if (box.isInside(at) && level.getBlockEntity(at) instanceof BlockEntity block) block.loadWithComponents(one.tag().copy(), level.registryAccess());
        }
        for (var flag : plan.flags) {
            var at = centre.offset(flag.at());
            if (box.isInside(at) && level.getBlockEntity(at) instanceof BannerBlockEntity banner) emblazon(level, banner, flag.faction());
        }
        for (var nest : plan.nests) {
            var at = centre.offset(nest.at());
            var dragon = box.isInside(at) ? rpg.medievalrpg.dragon.Dragons.wild(nest.kind()).create(level.getLevel()) : null;
            if (dragon == null) continue;
            dragon.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
            dragon.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null);
            dragon.stage(nest.stage());
            level.addFreshEntityWithPassengers(dragon);
        }
        for (var post : plan.posts) {
            var at = centre.offset(post.at());
            if (box.isInside(at)) garrison(level, post, at);
        }
        for (var sailor : plan.sailors) {
            var at = centre.offset(sailor.at());
            if (box.isInside(at)) rpg.medievalrpg.sea.SeaFolk.settle(level, at, sailor.builds(), sailor.sea());
        }
        for (var corsair : plan.corsairs) {
            var at = centre.offset(corsair.at());
            if (box.isInside(at)) rpg.medievalrpg.sea.Pirate.settle(level, at, corsair.captain(), corsair.cursed());
        }
    }

    /** The height of what is on top, which a world that is already made keeps by another name. */
    private static int surface(WorldGenLevel level, int x, int z) {
        return level.getHeight(level instanceof ServerLevel ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG, x, z);
    }

    /** A column of what stands half on land and half in the water. */
    static void shore(WorldGenLevel level, Blueprint plan, BlockPos centre, BlockPos.MutableBlockPos pos, int x, int z) {
        int dx = x - centre.getX(), dz = z - centre.getZ(), across = Math.abs(plan.drawnX(dx, dz)) - plan.land.half(), ahead = plan.drawnZ(dx, dz);
        if (across <= 0 && ahead >= -plan.land.back() && ahead <= plan.land.front()) {
            column(level, plan, centre, pos, x, z, dx, dz);
            return;
        }
        if (water(level, plan, centre, pos, x, z, dx, dz)) return;
        double edge = Math.hypot(Math.max(0, across), Math.max(0, -ahead - plan.land.back()));
        if (ahead <= plan.land.front() && edge <= plan.slope) slope(level, plan, centre, pos, x, z, dx, dz, edge);
    }

    /** A column of what goes out over the water: only what is drawn, with its piles and its rocks down to the bottom. Returns whether there was anything. */
    private static boolean water(WorldGenLevel level, Blueprint plan, BlockPos centre, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz) {
        int lowest = plan.bottom;
        while (lowest <= plan.top && plan.turned(dx, lowest, dz) == null) lowest++;
        if (lowest > plan.top) return false;
        for (int y = Math.max(plan.top, surface(level, x, z) - centre.getY()); y >= lowest; y--) {
            pos.set(x, centre.getY() + y, z);
            var state = plan.turned(dx, y, dz);
            if (state != null) set(level, pos, state);
            else if (y >= 0) set(level, pos, Blocks.AIR.defaultBlockState());
        }
        var foot = plan.turned(dx, lowest, dz);
        if (lowest >= 0 || !foot.getFluidState().isEmpty() || foot.is(Blocks.LADDER)) return true;
        for (int y = lowest - 1; y > -FOUNDATIONS && centre.getY() + y > level.getMinBuildHeight() + 5; y--) {
            if (!hollow(level.getBlockState(pos.set(x, centre.getY() + y, z)))) break;
            set(level, pos, foot);
        }
        return true;
    }

    /** A column of the levelled ground: what is drawn, air over it and foundations under it. */
    private static void column(WorldGenLevel level, Blueprint plan, BlockPos centre, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz) {
        int high = Math.max(plan.top, surface(level, x, z) - centre.getY());
        for (int y = Math.min(high, level.getMaxBuildHeight() - 1 - centre.getY()); y >= 0; y--) {
            pos.set(x, centre.getY() + y, z);
            var state = y <= plan.top ? plan.turned(dx, y, dz) : null;
            if (state == null) state = Blocks.AIR.defaultBlockState();
            set(level, pos, state);
        }
        int lowest = 0;
        for (int y = plan.bottom; y < 0; y++) if (plan.turned(dx, y, dz) != null) {
            lowest = y;
            break;
        }
        for (int y = -1; y > -FOUNDATIONS && centre.getY() + y > level.getMinBuildHeight() + 5; y--) {
            pos.set(x, centre.getY() + y, z);
            var state = y >= plan.bottom ? plan.turned(dx, y, dz) : null;
            if (state != null) set(level, pos, state);
            else if (hollow(level.getBlockState(pos))) set(level, pos, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
            else if (y < lowest) return;
        }
    }

    /** A column between the walls and the land, no steeper than one can climb. */
    private static void slope(WorldGenLevel level, Blueprint plan, BlockPos centre, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz, double edge) {
        int y = surface(level, x, z);
        pos.set(x, y, z);
        while (hollow(level.getBlockState(pos)) && pos.getY() > level.getMinBuildHeight() + 5) pos.move(0, -1, 0);
        int land = pos.getY(), allowed = (int) edge;
        int height = Math.clamp(land, centre.getY() - allowed, centre.getY() + allowed);
        var skin = level.getBlockState(pos);
        var under = level.getBlockState(pos.below(2));
        if (hollow(under) || under.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) under = Blocks.DIRT.defaultBlockState();
        if (height > land && skin.is(Blocks.DIRT)) skin = Blocks.GRASS_BLOCK.defaultBlockState();
        if (height != land) {
            // What lies under the water by a quay is raised without drying it.
            for (int high = Math.max(y, land); high > height && (plan.land == null || high >= centre.getY()); high--) set(level, pos.set(x, high, z), Blocks.AIR.defaultBlockState());
            for (int fill = Math.min(land, height - 3); fill < height; fill++) set(level, pos.set(x, fill, z), under);
            set(level, pos.set(x, height, z), skin);
        }
        var ground = plan.grounds.get(BlockPos.asLong(dx, 0, dz));
        if (ground == null || hollow(level.getBlockState(pos.set(x, height, z))) || !level.getFluidState(pos.set(x, height + 1, z)).isEmpty()) return;
        if (ground.skin() != null) set(level, pos.set(x, height, z), ground.skin());
        for (int k = 0; k < ground.above().size(); k++) set(level, pos.set(x, height + 1 + k, z), ground.above().get(k));
    }

    private static boolean hollow(BlockState state) {
        return state.isAir() || state.canBeReplaced() || !state.getFluidState().isEmpty();
    }

    private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos) == state) return;
        level.setBlock(pos, state, UPDATE);
        var block = state.getBlock();
        // These join with their neighbours once the whole land around is there.
        if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof IronBarsBlock || block instanceof StairBlock) {
            level.getChunk(pos).markPosForPostprocessing(pos);
        }
    }

    /** Sews the emblem of a faction on its banner. */
    public static void emblazon(WorldGenLevel level, BannerBlockEntity banner, Faction faction) {
        var patterns = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        var layers = new BannerPatternLayers.Builder();
        switch (faction) {
            case ORC -> sew(layers, patterns, BannerPatterns.GRADIENT_UP, DyeColor.BLACK, BannerPatterns.CROSS, DyeColor.BLACK, BannerPatterns.SKULL, DyeColor.WHITE);
            case GOBLIN -> sew(layers, patterns, BannerPatterns.TRIANGLES_BOTTOM, DyeColor.BROWN, BannerPatterns.STRIPE_DOWNLEFT, DyeColor.GREEN, BannerPatterns.CREEPER, DyeColor.BLACK);
            case DARK_ELF -> sew(layers, patterns, BannerPatterns.GRADIENT, DyeColor.BLACK, BannerPatterns.RHOMBUS_MIDDLE, DyeColor.MAGENTA, BannerPatterns.CIRCLE_MIDDLE, DyeColor.BLACK);
            case UNDEAD -> sew(layers, patterns, BannerPatterns.GRADIENT_UP, DyeColor.GRAY, BannerPatterns.STRIPE_CENTER, DyeColor.CYAN, BannerPatterns.SKULL, DyeColor.WHITE);
            case RATMAN -> sew(layers, patterns, BannerPatterns.TRIANGLES_TOP, DyeColor.BROWN, BannerPatterns.STRAIGHT_CROSS, DyeColor.LIME, BannerPatterns.CREEPER, DyeColor.BROWN);
            case LIZARDMAN -> sew(layers, patterns, BannerPatterns.GRADIENT_UP, DyeColor.CYAN, BannerPatterns.STRIPE_SMALL, DyeColor.GREEN, BannerPatterns.RHOMBUS_MIDDLE, DyeColor.YELLOW);
            case DEMON -> sew(layers, patterns, BannerPatterns.GRADIENT_UP, DyeColor.RED, BannerPatterns.TRIANGLES_BOTTOM, DyeColor.ORANGE, BannerPatterns.CROSS, DyeColor.BLACK);
            case TROLL -> sew(layers, patterns, BannerPatterns.STRIPE_BOTTOM, DyeColor.BROWN, BannerPatterns.TRIANGLE_BOTTOM, DyeColor.GRAY, BannerPatterns.SKULL, DyeColor.LIGHT_GRAY);
        }
        var cloth = new ItemStack(Items.WHITE_BANNER);
        cloth.set(DataComponents.BANNER_PATTERNS, layers.build());
        banner.applyComponentsFromItemStack(cloth);
    }

    private static void sew(BannerPatternLayers.Builder layers, HolderGetter<BannerPattern> patterns, Object... parts) {
        for (int k = 0; k < parts.length; k += 2) {
            @SuppressWarnings("unchecked") var pattern = (ResourceKey<BannerPattern>) parts[k];
            patterns.get(pattern).ifPresent(found -> layers.add(found, colour(parts, pattern)));
        }
    }

    private static DyeColor colour(Object[] parts, Object pattern) {
        for (int k = 0; k < parts.length; k += 2) if (parts[k] == pattern) return (DyeColor) parts[k + 1];
        return DyeColor.BLACK;
    }

    private void garrison(WorldGenLevel level, Blueprint.Post post, BlockPos at) {
        boolean lord = post.role() == Faction.Role.WARLORD;
        Renegade guard = lord ? Strongholds.lord(key.plan().equals(StrongholdPlans.FORTRESS) ? LordKind.DARK_KING : LordKind.of(post.faction())).create(level.getLevel()) : Strongholds.type(post.faction()).create(level.getLevel());
        if (guard == null) return;
        guard.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        guard.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null);
        if (!lord) guard.takeUp(post.role());
        if (post.role().leads()) guard.nameAfter(level.getRandom());
        guard.station(at, post.reach());
        level.addFreshEntityWithPassengers(guard);
    }
}
