package rpg.medievalrpg.stronghold;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Development aid: with MEDIEVALRPG_DEVSTRONGHOLDS set to plans ("orc,fortress"), the client goes to the nearest one of
 * each in the world it has open, saves a picture from several places and closes. "troops" lines up everybody.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class StrongholdShots {
    private static final int[][] FORT = {{0, 16, 66, 0, 8, 0}, {46, 38, 46, 0, 6, 0}, {-46, 30, -46, 0, 6, 0}, {0, 4, 22, 0, 6, -8}, {12, 12, 12, -4, 4, -8}};
    private static final int[][] FORTRESS = {{0, 50, 185, 0, 30, 0}, {120, 100, 120, 0, 20, 0}, {-130, 90, -110, 0, 20, 0}, {0, 4, 128, 0, 12, 100}, {20, 30, 85, 55, 5, 45},
            {-15, 32, 88, -50, 8, 45}, {-14, 36, -88, -50, 12, -45}, {14, 34, -88, 52, 4, -45}, {0, 6, 36, 0, 40, 0}, {0, 7, 13, 0, 5, -16}, {6, 6, -4, 0, 5, -15},
            {12, 21, 12, -8, 18, -8}, {12, 31, 12, -8, 28, -8}, {12, 42, 12, -4, 39, -14}, {0, -9, 12, 0, -12, 17}, {12, -9, 0, -8, -11, 0}, {0, 100, 70, 0, 88, 0}};
    private static final List<String> QUEUE = new ArrayList<>();
    private static CompletableFuture<StrongholdPiece> search;
    private static StrongholdPiece piece;
    private static String plan;
    private static int ticks, since;

    private StrongholdShots() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        String asked = System.getenv("MEDIEVALRPG_DEVSTRONGHOLDS");
        var minecraft = Minecraft.getInstance();
        if (asked == null || minecraft.player == null || minecraft.getSingleplayerServer() == null) return;
        if (minecraft.screen instanceof PauseScreen) minecraft.setScreen(null);
        if (minecraft.screen != null) return;
        var connection = minecraft.player.connection;
        if (++ticks == 40) {
            minecraft.options.hideGui = true;
            minecraft.options.pauseOnLostFocus = false;
            minecraft.options.renderDistance().set(20);
            for (var command : new String[] {"gamemode spectator", "time set noon", "weather clear", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                    "gamerule doMobSpawning false"}) connection.sendCommand(command);
            QUEUE.addAll(List.of(asked.split(",")));
        }
        if (ticks < 60) return;
        if (plan == null) {
            if (QUEUE.isEmpty()) {
                minecraft.stop();
                return;
            }
            plan = QUEUE.removeFirst();
            since = 0;
            piece = null;
            var level = minecraft.getSingleplayerServer().overworld();
            if (!plan.equals("troops")) search = CompletableFuture.supplyAsync(() -> find(level, plan));
        }
        since++;
        if (plan.equals("troops")) {
            troops(minecraft);
            return;
        }
        if (piece == null) {
            if (!search.isDone()) return;
            piece = search.join();
            LogUtils.getLogger().info("Shots of {} at {}", plan, piece.centre());
            since = 0;
        }
        int[][] views = plan.equals("fortress") ? FORTRESS : FORT;
        int first = plan.equals("fortress") ? 500 : 160, each = 40, step = (since - first) / each;
        if (since == 1) view(minecraft, views[0]);
        if (since < first) return;
        if (step >= views.length) {
            plan = null;
            return;
        }
        if ((since - first) % each == 0) view(minecraft, views[step]);
        if ((since - first) % each == each - 2) Screenshot.grab(minecraft.gameDirectory, "hold_" + plan + "_" + step + ".png", minecraft.getMainRenderTarget(), said -> {});
    }

    private static void view(Minecraft minecraft, int[] view) {
        var b = StrongholdPlans.get(piece.key());
        var eye = piece.centre().offset(b.at(view[0], view[1], view[2]));
        var to = piece.centre().offset(b.at(view[3], view[4], view[5]));
        double dx = to.getX() - eye.getX(), dy = to.getY() - eye.getY(), dz = to.getZ() - eye.getZ();
        minecraft.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f %.1f %.1f %.1f %.1f", eye.getX() + 0.5, (double) eye.getY(), eye.getZ() + 0.5,
                Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
    }

    private static StrongholdPiece find(ServerLevel level, String plan) {
        for (var set : level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) {
            if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)
                    || set.structures().stream().noneMatch(entry -> entry.structure().value() instanceof StrongholdStructure one && one.plan().equals(plan))) continue;
            for (int ring = 0; ring < 40; ring++) for (int cx = -ring; cx <= ring; cx++) for (int cz = -ring; cz <= ring; cz++) {
                if (Math.max(Math.abs(cx), Math.abs(cz)) != ring) continue;
                var at = placement.getPotentialStructureChunk(level.getSeed(), cx * placement.spacing(), cz * placement.spacing());
                if (!placement.isStructureChunk(level.getChunkSource().getGeneratorState(), at.x, at.z)) continue;
                for (var entry : set.structures()) {
                    var structure = entry.structure().value();
                    var context = new Structure.GenerationContext(level.registryAccess(), level.getChunkSource().getGenerator(), level.getChunkSource().getGenerator().getBiomeSource(),
                            level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), at, level, structure.biomes()::contains);
                    if (((StrongholdStructure) structure).plan().equals(plan) && structure.findValidGenerationPoint(context).isPresent()) {
                        // Another of the set may have been drawn for this place.
                        var piece = piece(level, at, plan);
                        if (piece != null) return piece;
                    }
                }
            }
        }
        throw new IllegalStateException("No " + plan);
    }

    static StrongholdPiece piece(ServerLevel level, ChunkPos at, String plan) {
        return level.getServer().submit(() -> level.getChunk(at.x, at.z, ChunkStatus.STRUCTURE_STARTS).getAllStarts().values().stream()
                .flatMap(start -> start.getPieces().stream()).filter(piece -> piece instanceof StrongholdPiece hold && hold.key().plan().equals(plan))
                .map(StrongholdPiece.class::cast).findFirst().orElse(null)).join();
    }

    private static void troops(Minecraft minecraft) {
        var connection = minecraft.player.connection;
        int y = 200;
        if (since == 1) connection.sendCommand("tp @s 0 " + (y + 2) + " 12 180 8");
        if (since == 60) {
            connection.sendCommand("fill -16 " + (y - 1) + " -10 16 " + (y - 1) + " 8 minecraft:polished_blackstone");
            connection.sendCommand("fill -16 " + y + " -10 16 " + (y + 9) + " -10 minecraft:light_gray_concrete");
        }
        if (since == 80) {
            String[] roles = {"SOLDIER", "ARCHER", "SHAMAN", "GUARD", "CAPTAIN"}, types = {"rebel_orc", "goblin_raider", "fallen_dark_elf", "war_troll"};
            for (int t = 0; t < types.length; t++) for (int r = 0; r < roles.length; r++) {
                connection.sendCommand(String.format("summon medievalrpg:%s %d %d %d {NoAI:1b,Role:\"%s\",Rotation:[0f,0f],PersistenceRequired:1b}", types[t], -12 + (t % 2) * 13 + r * 2, y, t < 2 ? 2 : -4, roles[r]));
            }
            connection.sendCommand("summon medievalrpg:warlord 14 " + y + " -2 {NoAI:1b,Rotation:[0f,0f]}");
        }
        String[] eyes = {"0 " + (y + 2) + " 12 180 10", "-8 " + (y + 1) + " 7 180 8", "5 " + (y + 1) + " 7 180 8", "-8 " + (y + 2) + " 1 180 8", "5 " + (y + 2) + " 1 180 8", "13 " + (y + 1) + " 3 190 -2"};
        int step = (since - 120) / 40;
        if (since < 120) return;
        if (step >= eyes.length) {
            plan = null;
            return;
        }
        if ((since - 120) % 40 == 0) connection.sendCommand("tp @s " + eyes[step]);
        if ((since - 120) % 40 == 38) Screenshot.grab(minecraft.gameDirectory, "hold_troops_" + step + ".png", minecraft.getMainRenderTarget(), said -> {});
    }
}
