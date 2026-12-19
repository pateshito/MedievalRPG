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
