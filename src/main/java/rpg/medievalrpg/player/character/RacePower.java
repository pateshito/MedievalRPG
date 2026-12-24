package rpg.medievalrpg.player.character;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;

import java.util.Locale;

/**
 * What each race does with its key. The beastfolk are not here: each of their species has its own, in
 * {@link BreedPowers}. What they do is in {@link RacePowers}.
 */
public enum RacePower {
    HUMAN(600), ELF(240), DARK_ELF(200), DWARF(160), ORC(160), GOBLIN(160), GIANT(200), GNOME(240), UNDEAD(300), RATMAN(400), LIZARDMAN(200), DEMON(240), TROLL(400);

    /** Ticks from one use to the next. */
    public final int rest;

    RacePower(int rest) {
        this.rest = rest;
    }

    /** What {@code race} has, or null for the beastfolk and for the races of a data pack. */
    @Nullable
    public static RacePower of(ResourceLocation race) {
        if (!race.getNamespace().equals(Medievalrpg.MODID)) return null;
        for (var power : values()) if (power.id().equals(race.getPath())) return power;
        return null;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("power.medievalrpg." + id());
    }

    /** What it does, with the key it is on. */
    public Component about() {
        return Component.translatable("power.medievalrpg." + id() + ".about", Component.keybind("key.medievalrpg.species"));
    }
}
