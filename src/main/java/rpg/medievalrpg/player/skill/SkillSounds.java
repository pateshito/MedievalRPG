package rpg.medievalrpg.player.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import rpg.medievalrpg.sound.ModSounds;

/** What each skill sounds like: a spell of a priest is not that of a necromancer. */
public final class SkillSounds {
    /** What the power of a class comes from. */
    private enum School { MIGHT, ARROW, ARCANE, HOLY, SHADOW, WILD }

    private SkillSounds() {}

    private static School school(ResourceLocation archetype) {
        return switch (archetype.getPath()) {
            case "archer", "ranger", "monster_hunter" -> School.ARROW;
            case "mage", "rune_guardian", "moon_dancer" -> School.ARCANE;
            case "paladin", "cleric" -> School.HOLY;
            case "sorcerer", "assassin", "necromancer", "plague_alchemist" -> School.SHADOW;
            case "druid", "beast_master", "totem_shaman" -> School.WILD;
            default -> School.MIGHT;
        };
    }

    public static SoundEvent ultimate(ResourceLocation archetype) {
        return (switch (school(archetype)) {
            case MIGHT -> ModSounds.ULTIMATE_MIGHT;
            case ARROW -> ModSounds.ULTIMATE_ARROW;
            case ARCANE -> ModSounds.ULTIMATE_ARCANE;
            case HOLY -> ModSounds.ULTIMATE_HOLY;
            case SHADOW -> ModSounds.ULTIMATE_SHADOW;
            case WILD -> ModSounds.ULTIMATE_WILD;
        }).get();
    }

    /** Null if the skill makes its own noise. */
    @org.jetbrains.annotations.Nullable
    static SoundEvent of(ResourceLocation archetype, SkillCatalog.Effect effect) {
        var school = school(archetype);
        return switch (effect.type()) {
            case "strike" -> (venom(effect) ? ModSounds.VENOM : school == School.HOLY ? ModSounds.HOLY : ModSounds.STRIKE).get();
            case "cleave", "flurry", "lunge" -> ModSounds.CLEAVE.get();
            case "bolt" -> effect.magical() ? spell(school, effect) : ModSounds.ARROW.get();
            case "nova" -> !effect.magical() || school == School.MIGHT ? ModSounds.QUAKE.get() : school == School.ARCANE && !frost(effect) ? ModSounds.NOVA.get() : spell(school, effect);
            case "quake" -> ModSounds.QUAKE.get();
            case "dash" -> ModSounds.DASH.get();
            case "heal", "minion_heal" -> ModSounds.HEAL.get();
            case "buff", "minion_buff" -> ModSounds.RALLY.get();
            case "raise", "beast_pack" -> ModSounds.SUMMON.get();
            case "trigger", "minion_burst" -> ModSounds.NOVA.get();
            default -> null;
        };
    }

    private static boolean venom(SkillCatalog.Effect effect) {
        return effect.target().filter(target -> target.equals("minecraft:poison") || target.equals("minecraft:wither")).isPresent();
    }

    private static boolean frost(SkillCatalog.Effect effect) {
        return effect.target().filter("minecraft:slowness"::equals).isPresent();
    }

    private static SoundEvent spell(School school, SkillCatalog.Effect effect) {
        return (switch (school) {
            case ARCANE -> frost(effect) ? ModSounds.FROST : ModSounds.ARCANE;
            case HOLY -> ModSounds.HOLY;
            case SHADOW -> ModSounds.SHADOW;
            case WILD -> venom(effect) ? ModSounds.VENOM : ModSounds.WILD;
            case ARROW -> venom(effect) ? ModSounds.VENOM : ModSounds.ARROW;
            case MIGHT -> ModSounds.QUAKE;
        }).get();
    }
}
