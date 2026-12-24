package rpg.medievalrpg.family;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * What runs in the blood of a family: each child has one of each parent. All of them are good and all show, in a fight at
 * the side of the parents and in the work at home ({@link rpg.medievalrpg.npc.Kinfolk}).
 */
public enum Gift implements StringRepresentable {
    MIGHT, SWIFTNESS, MARKSMAN, EMBER, HEALER, STONE_SKIN, SHADOW, TINKER, FORTUNE, KEEN_SENSES, UNDYING, REGROWTH;

    public static final Codec<Gift> CODEC = StringRepresentable.fromEnum(Gift::values);

    /** What the people of {@code race} are known for. */
    public static Gift ofRace(ResourceLocation race) {
        return switch (race.getPath()) {
            case "elf" -> MARKSMAN;
            case "dark_elf" -> SHADOW;
            case "dwarf" -> STONE_SKIN;
            case "orc", "giant" -> MIGHT;
            case "beastfolk" -> KEEN_SENSES;
            case "goblin" -> FORTUNE;
            case "gnome" -> TINKER;
            case "undead" -> UNDYING;
            case "ratman" -> SWIFTNESS;
            case "lizardman", "troll" -> REGROWTH;
            case "demon" -> EMBER;
            default -> HEALER;
        };
    }

    /** What the children of someone of class {@code archetype} may take after them. */
    public static Gift ofClass(ResourceLocation archetype) {
        return switch (archetype.getPath()) {
            case "knight", "rune_guardian" -> STONE_SKIN;
            case "archer" -> MARKSMAN;
            case "ranger", "beast_master" -> KEEN_SENSES;
            case "assassin" -> SHADOW;
            case "mage", "sorcerer" -> EMBER;
            case "paladin", "cleric", "totem_shaman" -> HEALER;
            case "druid" -> REGROWTH;
            case "engineer" -> TINKER;
            case "necromancer" -> UNDYING;
            case "plague_alchemist", "moon_dancer" -> SWIFTNESS;
            case "monster_hunter" -> FORTUNE;
            default -> MIGHT;
        };
    }

    public Component title() {
        return Component.translatable("gift.medievalrpg." + getSerializedName());
    }

    public Component about() {
        return Component.translatable("gift.medievalrpg." + getSerializedName() + ".about");
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
