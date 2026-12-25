package rpg.medievalrpg.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.NpcVoice;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** What somebody says, appearing letter by letter while they babble it, a syllable for each. */
final class Speech {
    static final int LINE = 11;
    private static final String VOWELS = "aeiou";
    private final NpcVoice voice;
    private final String race;
    /** How much higher and faster than their voice they speak: children do. */
    private final float pitch, haste;
    private final RandomSource random = RandomSource.create();
    private String text = "";
    private List<String> wrapped = List.of();
    private long[] schedule = new long[0];
    private long start;
    private int shown;
    private long lastBlip;

    Speech(NpcVoice voice, String race, float pitch, float haste) {
        this.voice = voice;
        this.race = NpcVoice.knownRace(race) ? race : "human";
        this.pitch = pitch;
        this.haste = haste;
    }

    void say(String line) {
        text = line;
        schedule = new long[text.length()];
        long time = 0;
        long step = 1000L / Math.max(1, (int) (voice.speed * NpcVoice.raceSpeed(race) * haste));
        for (int i = 0; i < text.length(); i++) {
            if (i > 0) {
                char previous = text.charAt(i - 1);
                time += step;
                if (".!?…".indexOf(previous) >= 0 && text.charAt(i) == ' ') time += 260;
                if (",;:".indexOf(previous) >= 0) time += 120;
            }
            schedule[i] = time;
        }
        start = Util.getMillis();
        shown = 0;
        lastBlip = -1;
    }

    /** Breaks the line to {@code width}; again whenever the screen changes. */
    void wrap(Font font, int width) {
        var parts = new ArrayList<String>();
        for (var part : font.getSplitter().splitLines(text, width, Style.EMPTY)) parts.add(part.getString());
        wrapped = parts;
    }

    int lines() {
        return wrapped.size();
    }

    boolean finished() {
        return shown >= text.length();
    }

    void skip() {
        shown = text.length();
    }

    /** Draws what has been said by now, {@code tone} times as high as usual. */
    void render(GuiGraphics graphics, Font font, int x, int y, int lines, int color, float tone) {
        advance(tone);
        int cursor = 0;
        for (int i = 0; i < Math.min(lines, wrapped.size()); i++) {
            String line = wrapped.get(i);
            int begin = Math.max(cursor, text.indexOf(line, cursor));
            int visible = Math.min(line.length(), shown - begin);
            if (visible <= 0) break;
            graphics.drawString(font, line.substring(0, visible), x, y + i * LINE, color, false);
            cursor = begin + line.length();
        }
    }

    private void advance(float tone) {
        long elapsed = Util.getMillis() - start;
        int target = shown;
        while (target < text.length() && schedule[target] <= elapsed) target++;
        if (target == shown) return;
        // Only one syllable a frame: if several letters are shown at once, that of the last one is heard.
        for (int i = target - 1; i >= shown; i--) {
            if (Character.isLetterOrDigit(text.charAt(i))) {
                if (i != lastBlip) blip(i, tone);
                break;
            }
        }
        shown = target;
    }

    private void blip(int index, float tone) {
        lastBlip = index;
        char letter = plain(text.charAt(index));
        int vowel = VOWELS.indexOf(letter);
        boolean consonant = vowel < 0;
        if (consonant) vowel = Math.floorMod(letter * 7 + 3, VOWELS.length());
        float shape = (Math.floorMod(letter * 37, 11) / 10.0F - 0.5F) * 2;
        float high = (voice.pitch * (1 + voice.spread * shape) + (random.nextFloat() - 0.5F) * 0.04F) * pitch * tone;
        if (questionEnds(index)) high *= 1.12F;
        var sound = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "voice." + race + "." + VOWELS.charAt(vowel) + (consonant ? 1 : 0));
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.VOICE, 0.55F, Math.clamp(high, 0.5F, 2.0F), random, false, 0,
                SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** The last letters before a question mark go up. */
    private boolean questionEnds(int index) {
        for (int i = index + 1; i < Math.min(text.length(), index + 5); i++) {
            char c = text.charAt(i);
            if (c == '?') return true;
            if (c == ' ' || c == '.' || c == ',') return false;
        }
        return false;
    }

    private static char plain(char c) {
        String base = Normalizer.normalize(String.valueOf(Character.toLowerCase(c)), Normalizer.Form.NFD);
        return base.isEmpty() ? c : base.charAt(0);
    }
}
