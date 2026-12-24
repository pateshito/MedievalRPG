package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import rpg.medievalrpg.Medievalrpg;

import java.util.Locale;
import java.util.UUID;

/**
 * The species of the beastfolk, in the order of {@code BREEDS} in {@code tools/race_models.py}. The other races leave it
 * at {@link #FOX}, which is also what beastfolk saved before there were species are.
 */
public enum Breed implements StringRepresentable {
    FOX, WOLF, CAT, TIGER, LION, PANTHER, BEAR, BOAR, RABBIT, RACCOON, FROG;

    public static final ResourceLocation RACE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "beastfolk");
    public static final Codec<Breed> CODEC = StringRepresentable.fromEnum(Breed::values);
    private static final Breed[] ALL = values();

    /** The species with that number, the first for one that does not exist. */
    public static Breed of(int number) {
        return number >= 0 && number < ALL.length ? ALL[number] : FOX;
    }

    /** The species of one of the beastfolk nobody chose it for: always the same for the same person. */
    public static Breed of(UUID id) {
        long seed = (id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 29)) * 0x9E3779B97F4A7C15L;
        return ALL[(int) Long.remainderUnsigned(seed ^ seed >>> 32, ALL.length)];
    }

    /**
     * Whether they are frogs: without any hair, with the eyes on top of the head. The numbers others have for the hair style
     * and the beard say what grows on their heads and how their skin is painted, in the colour of the hair.
     */
    public boolean bare() {
        return this == FROG;
    }

    public Component title() {
        return Component.translatable("breed.medievalrpg." + getSerializedName());
    }

    /** What this species is better at. */
    public Component gift() {
        String key = "breed.medievalrpg." + getSerializedName() + ".gift";
        return this == FROG || this == RABBIT ? Component.translatable(key, Component.keybind("key.medievalrpg.species")) : Component.translatable(key);
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
