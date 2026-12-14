package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Optional;

public final class StarterPlaza {
    private StarterPlaza() {}

    public static Optional<BlockPos> build(ServerLevel level, BlockPos origin) {
        if (level.dimension() != Level.OVERWORLD) {
            return Optional.empty();
        }
        var village = StarterVillageData.get(level);
        if (village.plaza().isPresent()) {
            return Optional.empty();
        }
        var site = StarterSiteSurvey.find(level, origin).orElse(null);
        if (site == null) {
            return Optional.empty();
        }
        var plan = StarterVillagePlan.at(site.center());
        if (!plan.fits((x, z) -> StarterSiteSurvey.sample(level, x, z))) {
            return Optional.empty();
        }

        var paving = new LinkedHashMap<BlockPos, BlockState>();
        for (var square : footprint(plan)) {
            if (!canPave(level, square)) {
                return Optional.empty();
            }
            paving.put(square, material(plan, square));
        }
        for (var entry : paving.entrySet()) {
            level.setBlock(entry.getKey(), entry.getValue(), Block.UPDATE_CLIENTS);
        }
        village.setPlaza(plan.center());
        return Optional.of(plan.center());
    }

    static java.util.List<BlockPos> footprint(StarterVillagePlan plan) {
        var result = new java.util.ArrayList<BlockPos>();
        int y = plan.center().getY() - 1;
        var plaza = plan.plots().stream().filter(plot -> plot.role() == StarterVillagePlan.Role.PLAZA)
                .findFirst().orElseThrow();
        int minX = plaza.west() - 4;
        int maxX = plaza.west() + plaza.width() + 3;
        int minZ = plaza.north() - 4;
        int maxZ = plaza.north() + plaza.depth() + 3;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean plazaFloor = x >= plaza.west() && x < plaza.west() + plaza.width()
                        && z >= plaza.north() && z < plaza.north() + plaza.depth();
                if (plazaFloor || plan.roadAt(x, z)) {
                    result.add(new BlockPos(x, y, z));
                }
            }
        }
        return java.util.List.copyOf(result);
    }

    private static BlockState material(StarterVillagePlan plan, BlockPos block) {
        if (plan.roadAt(block.getX(), block.getZ())) {
            return Blocks.COBBLESTONE.defaultBlockState();
        }
        int distance = Math.max(Math.abs(block.getX() - plan.center().getX()),
                Math.abs(block.getZ() - plan.center().getZ()));
        return distance % 3 == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
    }

    private static boolean canPave(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
        if (chunk == null || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        var existing = chunk.getBlockState(pos);
        return (existing.is(Blocks.GRASS_BLOCK) || existing.is(Blocks.DIRT) || existing.is(Blocks.COARSE_DIRT))
                && chunk.getBlockState(pos.above()).isAir()
                && chunk.getBlockState(pos.above(2)).isAir()
                && chunk.getBlockState(pos.above(3)).isAir();
    }
}
