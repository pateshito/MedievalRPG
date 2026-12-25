package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import rpg.medievalrpg.Medievalrpg;

/** A dragon has several throats: with each thing it says sounds what sounds.json has under the same name and a number. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DragonLayers {
    /** How far the game takes a sound that is not louder than it should. */
    private static final int REACH = 16;

    private DragonLayers() {}

    @SubscribeEvent
    static void onPlay(PlaySoundEvent event) {
        var said = event.getOriginalSound();
        var name = said.getLocation();
        if (event.getSound() == null || said instanceof Layer || !name.getNamespace().equals(Medievalrpg.MODID) || !name.getPath().startsWith("dragon.")) return;
        var game = Minecraft.getInstance();
        var sounds = game.getSoundManager();
        // Until it is resolved it does not know how loud it is.
        if (sounds.getSoundEvent(name.withSuffix(".1")) == null || said.resolve(sounds) == null) return;
        float volume = said.getVolume() / said.getSound().getVolume().sample(RandomSource.create()), pitch = said.getPitch() / said.getSound().getPitch().sample(RandomSource.create());
        for (int n = 1; sounds.getSoundEvent(name.withSuffix("." + n)) != null; n++) {
            var layer = new Layer(name.withSuffix("." + n), said, volume, pitch);
            game.tell(() -> sounds.play(layer));
        }
    }

    /** One that is heard as far as the voice it goes with, however loud that is, without covering it. */
    private static final class Layer extends AbstractSoundInstance {
        private final int reach;

        Layer(ResourceLocation name, SoundInstance said, float volume, float pitch) {
            super(name, said.getSource(), RandomSource.create());
            this.volume = Math.min(1, volume);
            this.pitch = pitch;
            reach = Math.round(REACH * Math.max(1, volume));
            x = said.getX();
            y = said.getY();
            z = said.getZ();
            relative = said.isRelative();
            attenuation = said.getAttenuation();
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager sounds) {
            var found = super.resolve(sounds);
            if (found != null) sound = new Sound(sound.getLocation(), sound.getVolume(), sound.getPitch(), sound.getWeight(), sound.getType(), sound.shouldStream(), sound.shouldPreload(), reach);
            return found;
        }
    }
}
