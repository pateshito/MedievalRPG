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
    private static final int[][] LAIR = {{0, 14, 58, 0, 6, 0}, {40, 38, 40, 0, 2, 0}, {0, 3, 16, 0, 3, -6}, {-12, 7, 4, 2, 1, -8}};
    private static final int[][] BASTION = {{0, 26, 92, 0, 6, 0}, {62, 44, 62, 0, 4, 0}, {0, 7, 19, 0, 5, -20}};
    private static final int[][] HALL = {{0, 18, 50, 0, 7, 0}, {34, 24, 34, 0, 4, 0}, {0, 3, 9, 0, 4, -10}, {8, 8, 9, -6, 5, -8}, {0, -4, -8, 0, -8, -16}, {-12, -7, -10, -12, -8, 0}, {-9, -5, 3, -14, -8, -3}, {-3, -5, 9, 3, -8, 15}, {8, -16, 8, -12, -23, 0}, {-6, -21, 0, -13, -23, 0}};
    private static final int[][] FORTRESS = {{0, 40, 175, 0, 25, 0}, {120, 100, 120, 0, 20, 0}, {-110, 90, -120, 0, 20, 0}, {0, 4, 128, 0, 12, 100}, {10, 34, 88, 60, 3, 45},
            {-10, 34, 88, -60, 3, 45}, {-10, 34, -88, -60, 3, -45}, {10, 34, -88, 60, 3, -45}, {0, 3, 88, 0, 14, 40}, {86, 3, 0, 40, 10, 0}, {-86, 3, 0, -40, 10, 0},
            {30, 3, 62, 70, 6, 40}, {-30, 3, 62, -70, 6, 40}, {-62, 3, -30, -40, 6, -70}, {62, 3, -30, 40, 6, -70}, {0, 6, 36, 0, 40, 0}, {0, 100, 70, 0, 88, 0}};
    private static final List<String> QUEUE = new ArrayList<>();
    private static CompletableFuture<StrongholdPiece> search;
    private static StrongholdPiece piece;
    private static String plan;
    private static net.minecraft.core.BlockPos target;
    private static int ticks, since;

    private StrongholdShots() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        String asked = System.getenv("MEDIEVALRPG_DEVSTRONGHOLDS");
        var minecraft = Minecraft.getInstance();
        if (asked == null || minecraft.player == null || minecraft.getSingleplayerServer() == null) return;
        if (minecraft.screen instanceof PauseScreen) minecraft.setScreen(null);
        if (minecraft.screen != null && !(search != null && piece != null && since > 500)) return;
        var connection = minecraft.player.connection;
        ticks++;
        if (ticks == 38) {
            var profile = minecraft.player.getData(rpg.medievalrpg.registry.ModAttachments.PLAYER_PROFILE);
            LogUtils.getLogger().info("Shots begin at {} with {}", minecraft.player.blockPosition(), profile.character());
            Screenshot.grab(minecraft.gameDirectory, "hold_begin.png", minecraft.getMainRenderTarget(), said -> {});
        }
        if (ticks == 40) {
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
            // "fortress:1" is the second nearest one.
            int skip = plan.contains(":") ? Integer.parseInt(plan.split(":")[1]) : 0;
            String kind = plan.split(":")[0].replace("court", "fortress");
            if (!plan.equals("troops") && !plan.equals("siege")) search = CompletableFuture.supplyAsync(() -> find(level, kind, skip));
        }
        since++;
        if (plan.equals("troops")) {
            troops(minecraft);
            return;
        }
        if (plan.equals("siege")) {
            siege(minecraft);
            return;
        }
        if (piece == null) {
            if (!search.isDone()) return;
            piece = search.join();
            if (piece == null) {
                plan = null;
                return;
            }
            LogUtils.getLogger().info("Shots of {} at {}", plan, piece.centre());
            since = 0;
        }
        if (plan.equals("court")) {
            court(minecraft);
            return;
        }
        int[][] views = plan.startsWith("fortress") ? FORTRESS : plan.contains("_bastion") ? BASTION : plan.startsWith(GuildHalls.PLAN) ? HALL : plan.startsWith(LairPlans.PREFIX) ? LAIR : FORT;
        int first = plan.startsWith("fortress") ? 500 : 200, each = 30, step = (since - first) / each;
        if (since == 1) view(minecraft, views[0]);
        if (since < first) return;
        if (step >= views.length) {
            plan = null;
            return;
        }
        if ((since - first) % each == 0) view(minecraft, views[step]);
        if ((since - first) % each == each - 2) Screenshot.grab(minecraft.gameDirectory, "hold_" + plan.replace(':', '-') + "_" + step + ".png", minecraft.getMainRenderTarget(), said -> {});
    }

    /** The king on his throne, and the shops and a home of his people, from the street and from inside. */
    private static void court(Minecraft minecraft) {
        var houses = piece.houses();
        int step = (since - 500) / 30, at = (step - 2) / 2;
        if (since == 1) view(minecraft, FORTRESS[7]);
        if (since < 500) return;
        if (at == 9) {
            var server = minecraft.getSingleplayerServer();
            if ((since - 500) % 30 == 0) server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                for (var entity : server.overworld().getAllEntities()) if (entity instanceof Lord lord && lord.kind() == LordKind.DARK_KING) {
                    player.teleportTo(server.overworld(), lord.getX(), lord.getY() + 1, lord.getZ() + 4, 180, 0);
                    rpg.medievalrpg.king.RoyalQuests.change(player, rpg.medievalrpg.king.RoyalQuests.state(player).withPass(true).withApproval(step % 2 == 1));
                    rpg.medievalrpg.king.RoyalQuests.open(player, lord);
                }
            });
            if ((since - 500) % 30 == 28) {
                shoot(minecraft, "court_" + step);
                minecraft.setScreen(null);
            }
            return;
        }
        if (at > 9) {
            plan = null;
            return;
        }
        if ((since - 500) % 30 == 0) {
            if (step < 2) view(minecraft, new int[][] {{0, 8, 2, 0, 6, -14}, {5, 6, -7, 0, 6, -13}}[step]);
            else {
                var house = houses.get(at);
                var door = house.door();
                if (step % 2 == 0) look(minecraft, door.relative(house.front(), 9).above(4), door.above(1));
                else look(minecraft, door.relative(house.front().getOpposite(), 1).above(1), house.station().above(0));
            }
        }
        if ((since - 500) % 30 == 28) Screenshot.grab(minecraft.gameDirectory, "hold_court_" + step + ".png", minecraft.getMainRenderTarget(), said -> {});
    }

    /** The nearest village of the Crown as it is, under siege, taken and free again. The player must be of the Legion. */
    private static void siege(Minecraft minecraft) {
        var level = minecraft.getSingleplayerServer().overworld();
        var connection = minecraft.player.connection;
        if (since == 1) {
            target = rpg.medievalrpg.village.Settlements.get(level).all().stream().filter(village -> !village.great())
                    .peek(village -> LogUtils.getLogger().info("Shots know {} {} at {}", village.race, village.habitat, village.center))
                    // Under the open sky there is more to be seen than in a cavern.
                    .filter(village -> village.habitat == rpg.medievalrpg.village.Culture.Habitat.TOWNS)
                    .min(java.util.Comparator.comparingDouble(village -> village.center.distSqr(minecraft.player.blockPosition()))).orElseThrow().center;
            LogUtils.getLogger().info("Shots of the village at {}", target);
        }
        int[][] from = {{34, 26, 34}, {-11, 7, 11}};
        if (since == 1 || since == 260 || since == 1100 || since == 1300) look(minecraft, target.offset(from[0][0], from[0][1], from[0][2]), target);
        if (since == 230 || since == 1070 || since == 1270) look(minecraft, target.offset(from[1][0], from[1][1], from[1][2]), target.above(2));
        for (int[] shot : new int[][] {{228, 0}, {258, 1}, {1068, 4}, {1098, 5}, {1268, 6}, {1298, 7}}) if (since == shot[0]) shoot(minecraft, "siege_" + shot[1]);
        if (since == 262) {
            connection.sendCommand("tp @s " + target.getX() + " " + (target.getY() + 1) + " " + target.getZ() + " 0 5");
            minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            connection.sendCommand("gamemode survival");
            connection.sendCommand("effect give @s resistance 600 9 true");
        }
        if (since == 300) minecraft.getSingleplayerServer().execute(() -> LogUtils.getLogger().info("Siege: {}",
                rpg.medievalrpg.npc.Siege.begin(level, minecraft.getSingleplayerServer().getPlayerList().getPlayers().getFirst(), target)));
        if (since == 480) shoot(minecraft, "siege_2");
        if (since == 640) shoot(minecraft, "siege_3");
        if (since == 700) connection.sendCommand("rpg settlements fall");
        if (since == 704) {
            minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            connection.sendCommand("gamemode spectator");
        }
        if (since == 708) look(minecraft, target.offset(from[0][0], from[0][1], from[0][2]), target);
        if (since == 1110) {
            connection.sendCommand("tp @s " + target.getX() + " " + (target.getY() + 3) + " " + target.getZ());
        }
        if (since == 1120) connection.sendCommand("rpg settlements recover");
        if (since == 1140) look(minecraft, target.offset(from[0][0], from[0][1], from[0][2]), target);
        if (since == 1310) plan = null;
    }

    private static void shoot(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, "hold_" + name + ".png", minecraft.getMainRenderTarget(), said -> {});
    }

    private static void view(Minecraft minecraft, int[] view) {
        var b = StrongholdPlans.get(piece.key());
        look(minecraft, piece.centre().offset(b.at(view[0], view[1], view[2])), piece.centre().offset(b.at(view[3], view[4], view[5])));
    }

    private static void look(Minecraft minecraft, net.minecraft.core.BlockPos eye, net.minecraft.core.BlockPos to) {
        double dx = to.getX() - eye.getX(), dy = to.getY() - eye.getY(), dz = to.getZ() - eye.getZ();
        minecraft.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f %.1f %.1f %.1f %.1f", eye.getX() + 0.5, (double) eye.getY(), eye.getZ() + 0.5,
                Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
    }

    private static StrongholdPiece find(ServerLevel level, String plan, int skip) {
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
                        if (piece != null && skip-- == 0) return piece;
                    }
                }
            }
        }
        // Not in this world, or badly spelt: on to the next.
        LogUtils.getLogger().warn("Shots found no {}", plan);
        return null;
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
