package rpg.medievalrpg.player.training;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum TrainingTrack implements StringRepresentable {
    MINING, WOODCUTTING, SWORDS, AXES, FARMING, SMITHING, TAILORING, COOKING, TRADING, HUNTING, BOWS, SHIELDS, POLEARMS, MACES;

    public static final Codec<TrainingTrack> CODEC = StringRepresentable.fromEnum(TrainingTrack::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Professions are learned from a master (at most two at a time); weapon masteries are not. */
    public boolean profession() {
        return this != SWORDS && this != AXES && this != BOWS && this != SHIELDS && this != POLEARMS && this != MACES;
    }

    public ResourceLocation id() {
        return ResourceLocation.fromNamespaceAndPath("medievalrpg", getSerializedName());
    }

    public int experience(int base, double multiplier) {
        return (int) Math.round(base * multiplier);
    }

    public String translationKey() {
        return "training.medievalrpg." + getSerializedName();
    }

    public int rank(int xp) {
        return xp / 100;
    }
}
