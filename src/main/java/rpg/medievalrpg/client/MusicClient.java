package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.sound.Mood;
import rpg.medievalrpg.sound.Moods;

import java.util.EnumMap;
import java.util.Map;

/** Plays the music of what the player lives ({@link Moods}), one piece fading into the next, and keeps that of the game silent meanwhile. */
final class MusicClient {
    /** How long a fight takes to be heard and a place to be left, and the silence before the game plays anything of its own again. */
    private static final int QUICK = 15, SLOW = 70, SILENCE = 20 * 60, RETRY = 100;
    private static Mood mood = Mood.NONE;
    @Nullable private static Track track;
    private static long now, silent, retry;
    /** Until when the music of a place rests, having been heard. */
    private static final Map<Mood, Long> RESTS = new EnumMap<>(Mood.class);

    private MusicClient() {}

    /** What is being played, for the tour of the developer. */
    static String playing() {
        return mood + ": " + (track == null ? "nothing" : track.mood + " at " + track.getVolume() + (Minecraft.getInstance().getSoundManager().isActive(track) ? "" : ", not heard"));
    }

    /** As if the server had said so. */
    static void hear(Mood next) {
        mood = next;
    }

    private static final class Track extends AbstractTickableSoundInstance {
        private final Mood mood;
        private int age, fade = QUICK;
        private boolean leaving;

        Track(Mood mood) {
            super(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, mood.track())), SoundSource.MUSIC, RandomSource.create());
            this.mood = mood;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.01F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        void leave(int ticks) {
            if (leaving && fade <= ticks) return;
            leaving = true;
            fade = ticks;
        }

        @Override
        public void tick() {
            age++;
            volume = Math.clamp(volume + (leaving ? -1F : 1F) / fade, 0, 1);
            if (leaving && volume <= 0) stop();
        }
    }

    private static void tick() {
        var game = Minecraft.getInstance();
        if (game.level == null || game.isPaused()) return;
        now++;
        var wanted = HudSettings.ownMusic() ? mood : Mood.NONE;
        var sounds = game.getSoundManager();
        if (track != null) {
            // Nobody hears it: it has faded out, or the volume of the music is at nothing.
            if (track.isStopped() || track.age == 0 && now > retry || track.age > 0 && !sounds.isActive(track)) {
                sounds.stop(track);
                track = null;
                retry = now + (wanted == Mood.NONE ? 0 : 20);
            } else if (track.mood != wanted) {
                track.leave(wanted.fight() ? QUICK : SLOW);
            } else if (wanted.times > 0 && track.age >= wanted.seconds * wanted.times * 20 - SLOW) {
                track.leave(SLOW);
                RESTS.put(wanted, now + SLOW + wanted.rest * 20L);
            }
            silent = now + SILENCE;
            // What begins a fight does not wait for the last note of what there was.
            if (track == null || track.mood == wanted || !wanted.fight()) return;
        }
        if (wanted == Mood.NONE || now < retry || now < RESTS.getOrDefault(wanted, 0L)) return;
        track = new Track(wanted);
        track.fade = wanted.fight() ? QUICK : SLOW;
        retry = now + RETRY;
        sounds.play(track);
    }

    private static void forget() {
        if (track != null) Minecraft.getInstance().getSoundManager().stop(track);
        track = null;
        mood = Mood.NONE;
        now = silent = retry = 0;
        RESTS.clear();
    }

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void setup(FMLClientSetupEvent event) {
            Moods.setHandler(MusicClient::hear);
        }

        @SubscribeEvent
        static void onTick(ClientTickEvent.Post event) {
            tick();
        }

        @SubscribeEvent
        static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
            forget();
        }

        @SubscribeEvent
        static void onMusic(SelectMusicEvent event) {
            if (Minecraft.getInstance().level != null && HudSettings.ownMusic() && (mood != Mood.NONE || track != null || now < silent)) event.setMusic(null);
        }
    }
}
