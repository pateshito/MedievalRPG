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
                default -> {}
            }
            if (worldTicks > 40) {
                player.setXRot(12);
            }
        }

        private static net.minecraft.world.phys.Vec3 before;
        private static int arrived = -1;

        /**
         * Builds a village of {@code race} near the player (the command takes the player there), then saves dev_v0..3
         * looking north, east, south and west and dev_v4 from high above.
         */
        private static void village(Minecraft minecraft, String race) {
            var player = minecraft.player;
            if (player == null || minecraft.screen != null) return;
            worldTicks++;
            if (worldTicks == 40) {
                minecraft.options.hideGui = true;
                player.connection.sendCommand("time set noon");
                player.connection.sendCommand("gamerule doDaylightCycle false");
                player.connection.sendCommand("gamerule doMobSpawning false");
                player.connection.sendCommand("effect give @s night_vision 99999 0 true");
                player.connection.sendCommand("rpg settlements build medievalrpg:" + race);
                before = player.position();
            }
            if (worldTicks > 40 && arrived < 0 && before != null && player.position().distanceTo(before) > 40) {
                arrived = worldTicks;
            }
            if (arrived < 0) return;
            int since = worldTicks - arrived;
            if (since == 60) player.connection.sendCommand("gamemode spectator");
            for (int i = 0; i < 4; i++) {
                if (since == 100 + i * 30) {
                    player.setYRot(180 + i * 90);
                    player.setXRot(5);
                }
                if (since == 120 + i * 30) grab(minecraft, "dev_v" + i + ".png");
            }
            if (since == 230) {
                player.connection.sendCommand("tp @s ~ ~45 ~");
            }
            if (since == 260) {
                player.setXRot(90);
            }
            if (since == 300) grab(minecraft, "dev_v4.png");
            String place = System.getProperty("medievalrpg.devplace");
            if (place != null) {
                var parts = place.split(" ");
                if (since == 320) player.connection.sendCommand("tp @s " + parts[0] + " " + parts[1] + " " + parts[2] + " " + parts[3] + " 20");
                if (since == 380) grab(minecraft, "dev_v5.png");
            }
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
