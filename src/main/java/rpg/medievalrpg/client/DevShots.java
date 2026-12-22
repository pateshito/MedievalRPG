package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.Consumer;

/**
 * Development aid: with the environment variable MEDIEVALRPG_DEVSHOTS set, the character screen turns the figure to a
 * few angles and saves a screenshot of each in the screenshots folder, so the screen can be checked without looking
 * at the window.
 */
final class DevShots {
    private static final boolean ENABLED = System.getenv("MEDIEVALRPG_DEVSHOTS") != null;
    private static final float[] ANGLES = numbers("MEDIEVALRPG_DEVANGLES", "0,45,90,135,180,270");
    private static int ticks;

    private DevShots() {}

    /** The race to show, the variable's value when it names one. */
    static String race() {
        String value = System.getenv("MEDIEVALRPG_DEVSHOTS");
        return value == null || value.isBlank() || value.equals("1") ? null : value;
    }

    /** The look choices to show, from MEDIEVALRPG_DEVLOOK (comma-separated). */
    static int[] look() {
        float[] values = numbers("MEDIEVALRPG_DEVLOOK", "-1,-1,-1,-1,-1,-1,-1,-1,-1");
        int[] out = new int[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (int) values[i];
        return out;
    }

    /** The look tab to open, from MEDIEVALRPG_DEVTAB. */
    static int tab() {
        return (int) numbers("MEDIEVALRPG_DEVTAB", "0")[0];
    }

    /** The class to show, by its place in the sorted list, from MEDIEVALRPG_DEVCLASS. */
    static int archetype() {
        return (int) numbers("MEDIEVALRPG_DEVCLASS", "0")[0];
    }

    /** Where the character starts, a name of StartPlace, from MEDIEVALRPG_DEVSTART; null for the default. */
    static String start() {
        return System.getenv("MEDIEVALRPG_DEVSTART");
    }

    /** The colour whose free picker starts open, or -1, from MEDIEVALRPG_DEVPICKER. */
    static int picker() {
        return (int) numbers("MEDIEVALRPG_DEVPICKER", "-1")[0];
    }

    private static float[] numbers(String variable, String fallback) {
        String value = System.getenv(variable);
        String[] parts = (value == null || value.isBlank() ? fallback : value).split(",");
        float[] out = new float[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = Float.parseFloat(parts[i].trim());
        return out;
    }

    static boolean first() {
        return ticks == 0;
    }

    /**
     * In the world, with MEDIEVALRPG_DEVWORLD set: dresses the player in the armour it names (comma-separated items for
     * head, chest, legs and feet), turns the camera to face the player and saves dev_w0 (all armour shown), dev_w1 (the
     * helmet hidden with its toggle) and dev_w2 (from behind).
     */
    @net.neoforged.fml.common.EventBusSubscriber(modid = rpg.medievalrpg.Medievalrpg.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    static final class InWorld {
        private static int worldTicks;

        @net.neoforged.bus.api.SubscribeEvent
        static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
            String armour = System.getenv("MEDIEVALRPG_DEVWORLD");
            var minecraft = Minecraft.getInstance();
            if (System.getenv("MEDIEVALRPG_DEVVILLAGE") != null) {
                village(minecraft, System.getenv("MEDIEVALRPG_DEVVILLAGE"));
                return;
            }
            if (armour == null || minecraft.player == null || minecraft.screen != null
                    || rpg.medievalrpg.networking.RaceLooks.look(minecraft.player.getId()).isEmpty()) {
                return;
            }
            worldTicks++;
            var player = minecraft.player;
            String[] slots = {"armor.head", "armor.chest", "armor.legs", "armor.feet"};
            String[] items = armour.split(",");
            switch (worldTicks) {
                case 40 -> {
                    player.connection.sendCommand("time set noon");
                    player.connection.sendCommand("weather clear");
                    for (int i = 0; i < Math.min(items.length, slots.length); i++) {
                        player.connection.sendCommand("item replace entity @s " + slots[i] + " with " + items[i].trim());
                    }
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                    minecraft.options.hideGui = true;
                }
                case 100 -> grab(minecraft, "dev_w0.png");
                case 105 -> rpg.medievalrpg.networking.RaceLooks.toggleOwn(net.minecraft.world.entity.EquipmentSlot.HEAD);
                case 140 -> grab(minecraft, "dev_w1.png");
                case 145 -> {
                    rpg.medievalrpg.networking.RaceLooks.toggleOwn(net.minecraft.world.entity.EquipmentSlot.HEAD);
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                }
                case 180 -> grab(minecraft, "dev_w2.png");
                case 185, 260 -> {
                    // Where a character that chose its start stands, and where it comes back after dying.
                    if (start() == null) return;
                    com.mojang.logging.LogUtils.getLogger().info("DevShots start {}: at {}", worldTicks == 185 ? "before dying" : "after dying",
                            player.blockPosition());
                    if (worldTicks == 185) {
                        player.connection.sendCommand("gamerule doImmediateRespawn true");
                        player.connection.sendCommand("kill @s");
                    }
                }
                default -> {}
            }
            if (worldTicks > 40) {
                player.setXRot(12);
            }
        }

        private static final java.util.List<String> QUEUE = new java.util.ArrayList<>();
        private static String race;
        private static int since;
        private static int trip;

        /**
         * For every race of the comma-separated list: builds a village some way from the last one, then visits the
         * viewpoints its layout left in {@link rpg.medievalrpg.village.DevViews} and saves shot_{race}_{n}.png from
         * each. Closes the game at the end.
         */
        private static void village(Minecraft minecraft, String races) {
            var player = minecraft.player;
            if (player == null) return;
            if (minecraft.screen != null) {
                if (!(minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen)) return;
                minecraft.setScreen(null);
            }
            worldTicks++;
            if (worldTicks == 40) {
                minecraft.options.hideGui = true;
                minecraft.options.pauseOnLostFocus = false;
                for (String command : new String[]{"gamemode spectator", "time set noon", "weather clear", "gamerule doDaylightCycle false",
                        "gamerule doWeatherCycle false", "gamerule doMobSpawning false"}) player.connection.sendCommand(command);
                QUEUE.addAll(java.util.List.of(races.split(",")));
            }
            if (worldTicks < 60) return;
            var views = rpg.medievalrpg.village.DevViews.VIEWS;
            if (race == null) {
                if (QUEUE.isEmpty()) {
                    minecraft.stop();
                    return;
                }
                race = QUEUE.removeFirst();
                since = 0;
                trip++;
                rpg.medievalrpg.village.DevViews.reset();
                player.connection.sendCommand("tp @s " + trip * 1500 + " 200 " + trip * 700);
            }
            since++;
            // A race with a "!" after it gets its starting village, the big one, near the world's spawn.
            if (since == 20) {
                if (race.equals("capital")) minecraft.options.renderDistance().set(20);
                player.connection.sendCommand(race.equals("capital") ? "rpg settlements capital build" : "rpg settlements " + (race.endsWith("!") ? "starter" : "build") + " medievalrpg:" + race.replace("!", ""));
            }
            if (!rpg.medievalrpg.village.DevViews.ready || race.equals("capital") && !rpg.medievalrpg.village.DevViews.capital) {
                if (since > 20 * 240) race = null;
                else if (since > 20) since = 21;
                return;
            }
            // Three seconds at the first view, while the chunks arrive; then two a view.
            if (since == 22 && !views.isEmpty()) player.connection.sendCommand("tp @s " + views.getFirst());
            if (since < 90) return;
            int step = (since - 90) / 40, phase = (since - 90) % 40;
            if (race.equals("capital") && step >= views.size()) {
                trespass(minecraft, since - 90 - views.size() * 40);
                return;
            }
            if (step >= views.size() + Math.min(2, views.size())) {
                race = null;
                return;
            }
            if (phase == 0) player.connection.sendCommand("tp @s " + views.get(step % views.size()));
            if (phase == 37) light(minecraft, step);
            if (phase == 38) grab(minecraft, "shot_" + trip + "_" + race.replace("!", "") + "_" + step + ".png");
        }

        /** On foot and in survival, walks at the door of the tower five times and logs how far it got. */
        private static void trespass(Minecraft minecraft, int tick) {
            var player = minecraft.player;
            var c = rpg.medievalrpg.village.DevViews.capitalAt;
            if (tick == 0) {
                player.connection.sendCommand("tp @s " + (c.getX() + 0.5) + " " + (c.getY() + 1) + " " + (c.getZ() + 26.5) + " 180 0");
                player.connection.sendCommand("gamemode survival");
                minecraft.options.hideGui = false;
            }
            minecraft.options.keyUp.setDown(tick > 60 && tick < 460);
            if (tick % 20 == 0) com.mojang.logging.LogUtils.getLogger().info("DevShots tower: {} blocks from the centre, health {}",
                    String.format("%.1f", Math.hypot(player.getX() - c.getX() - 0.5, player.getZ() - c.getZ() - 0.5)), player.getHealth());
            if (tick == 100 || tick == 300 || tick == 450) grab(minecraft, "shot_" + trip + "_capital_9" + tick + ".png");
            if (tick < 500) return;
            minecraft.options.keyUp.setDown(false);
            minecraft.options.hideGui = true;
            player.connection.sendCommand("gamemode spectator");
            race = null;
        }

        /** Logs how many lamps around the camera do not light the air beside them, on the server and on the client. */
        private static void light(Minecraft minecraft, int step) {
            var server = minecraft.getSingleplayerServer();
            if (server == null || minecraft.level == null || minecraft.player == null) return;
            var centre = minecraft.player.blockPosition();
            int lamps = 0, darkServer = 0, darkClient = 0;
            for (var pos : net.minecraft.core.BlockPos.betweenClosed(centre.offset(-24, -14, -24), centre.offset(24, 14, 24))) {
                int emission = minecraft.level.getBlockState(pos).getLightEmission(minecraft.level, pos);
                if (emission < 10) continue;
                for (var side : net.minecraft.core.Direction.values()) {
                    var beside = pos.relative(side);
                    if (!minecraft.level.getBlockState(beside).isAir()) continue;
                    lamps++;
                    var type = net.minecraft.world.level.LightLayer.BLOCK;
                    if (server.overworld().getBrightness(type, beside) < emission - 1) darkServer++;
                    if (minecraft.level.getBrightness(type, beside) < emission - 1) darkClient++;
                    break;
                }
            }
            com.mojang.logging.LogUtils.getLogger().info("DevShots light {} {}: {} lamps, {} dark on the server, {} on the client",
                    race, step, lamps, darkServer, darkClient);
        }

        private static void grab(Minecraft minecraft, String name) {
            Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(), message -> {});
        }
    }

    /** Whether the character screen confirms the character once its shots are taken (MEDIEVALRPG_DEVCONFIRM). */
    static boolean confirmAfter() {
        return ENABLED && System.getenv("MEDIEVALRPG_DEVCONFIRM") != null && ticks / 20 - 2 > ANGLES.length;
    }

    static void tick(Screen screen, Minecraft minecraft, Consumer<Float> turn) {
        if (!ENABLED) {
            return;
        }
        ticks++;
        int step = ticks / 20 - 2;
        if (step < 0 || step > ANGLES.length) {
            return;
        }
        if (ticks % 20 == 0) {
            if (step > 0) {
                Screenshot.grab(minecraft.gameDirectory, "dev_" + (step - 1) + ".png", minecraft.getMainRenderTarget(), message -> {});
            }
            if (step < ANGLES.length) {
                turn.accept(ANGLES[step]);
            }
        }
    }
}
