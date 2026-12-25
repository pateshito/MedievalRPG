package rpg.medievalrpg.sound;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.List;

/** The mod's own sounds, made by tools/sounds.py and tools/music.py. */
public final class ModSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Medievalrpg.MODID);
    private static final List<DeferredHolder<SoundEvent, SoundEvent>> ALL = new ArrayList<>();

    public static final DeferredHolder<SoundEvent, SoundEvent> STRIKE = sound("skill.strike"), CLEAVE = sound("skill.cleave"), ARROW = sound("skill.arrow"), ARCANE = sound("skill.arcane"),
            FROST = sound("skill.frost"), VENOM = sound("skill.venom"), HOLY = sound("skill.holy"), SHADOW = sound("skill.shadow"), WILD = sound("skill.wild"), QUAKE = sound("skill.quake"),
            NOVA = sound("skill.nova"), DASH = sound("skill.dash"), HEAL = sound("skill.heal"), RALLY = sound("skill.rally"), SUMMON = sound("skill.summon"),
            ULTIMATE_MIGHT = sound("skill.ultimate_might"), ULTIMATE_ARROW = sound("skill.ultimate_arrow"), ULTIMATE_ARCANE = sound("skill.ultimate_arcane"),
            ULTIMATE_HOLY = sound("skill.ultimate_holy"), ULTIMATE_SHADOW = sound("skill.ultimate_shadow"), ULTIMATE_WILD = sound("skill.ultimate_wild");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_APPEAR = sound("boss.appear"), BOSS_FALL = sound("boss.fall"), ROAR = sound("boss.roar"), WAIL = sound("boss.wail"),
            DUEL = sound("king.duel"), HORN_CROWN = sound("war.horn_crown"), HORN_LEGION = sound("war.horn_legion"), VICTORY = sound("war.victory"), DEFEAT = sound("war.defeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> FEAST = sound("festival.start"), PRIZE = sound("festival.prize"), POP = sound("festival.pop"), GATE = sound("festival.gate"), HONK = sound("mount.honk");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_SLAM = sound("dragon.slam");
    /** What each kind of dragon says at each stage of its life, by the name of the sound. */
    private static final java.util.Map<String, DeferredHolder<SoundEvent, SoundEvent>> DRAGONS = new java.util.HashMap<>();

    static {
        for (var mood : Mood.values()) if (mood != Mood.NONE) sound(mood.track());
        for (var key : rpg.medievalrpg.dragon.DragonVoice.keys()) DRAGONS.put(key, sound(key));
    }

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        var made = SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name)));
        ALL.add(made);
        return made;
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }

    public static List<SoundEvent> all() {
        return ALL.stream().map(DeferredHolder::get).toList();
    }

    /** One of those of {@link rpg.medievalrpg.dragon.DragonVoice}. */
    public static SoundEvent dragon(String key) {
        return DRAGONS.get(key).get();
    }

    /** The horn of the side that marches. */
    public static SoundEvent horn(boolean legion) {
        return legion ? HORN_LEGION.get() : HORN_CROWN.get();
    }
}
