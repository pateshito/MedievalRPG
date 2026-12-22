package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import rpg.medievalrpg.player.progression.DerivedAttributes;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Describes a skill with numbers worked out from the character's current attributes: what it does, its cost and
 * cooldown, and how its power scales. Used by the quest screen and the character menu.
 */
final class SkillText {
    private static final String KEY = "skill.medievalrpg.";

    private SkillText() {}

    /** Effective points of an attribute above the base, after the curve, from the client's copy of the character. */
    static double points(Player player, RpgAttribute attribute) {
        if (player == null) return 0;
        var progression = player.getData(ModAttachments.CLIENT_PROGRESSION).orElse(null);
        int invested = progression == null ? 0 : progression.state().pointsIn(attribute);
        double multiplier = player.getData(ModAttachments.CHARACTER_STATUS).identity()
                .map(identity -> CharacterCreationScreen.CATALOG.multiplier(identity, attribute)).orElse(1.0);
        return DerivedAttributes.curve((RpgAttribute.BASE + invested) * multiplier - RpgAttribute.BASE);
    }

    static double power(SkillCatalog.Effect effect, Player player, String baseKey) {
        double points = effect.stat().map(stat -> points(player, stat)).orElse(0.0);
        double weapon = player == null ? 0 : player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return effect.power(baseKey, points, weapon);
    }

    static String number(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05 ? String.valueOf((long) Math.rint(value))
                : String.format(Locale.ROOT, "%.1f", value);
    }

    private static String percent(double fraction) {
        return number(fraction * 100);
    }

    /** Tooltip lines: name, kind with cost and cooldown, effect, scaling. */
    static List<Component> describe(SkillCatalog.Skill skill, Player player) {
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(skill.translationKey()).withStyle(ChatFormatting.GOLD));
        lines.add(kindLine(skill));
        lines.add(Component.translatable(skill.translationKey() + ".description").withStyle(ChatFormatting.GRAY));
        lines.add(effectLine(skill, player).withStyle(ChatFormatting.WHITE));
        for (var extra : skill.extra()) lines.add(effectLine(extra, player).withStyle(ChatFormatting.WHITE));
        skill.effect().stat().ifPresent(stat -> lines.add(Component.translatable(KEY + "scaling",
                Component.translatable(stat.translationKey()), number(skill.effect().value("per_point")),
                number(points(player, stat))).withStyle(ChatFormatting.DARK_GRAY)));
        if (skill.effect().value("weapon") > 0) {
            lines.add(Component.translatable(KEY + "weapon", percent(skill.effect().value("weapon")))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    static Component kindLine(SkillCatalog.Skill skill) {
        if (!skill.active()) return Component.translatable(KEY + "kind.passive").withStyle(ChatFormatting.AQUA);
        var cost = skill.cost().orElseThrow();
        return Component.translatable(KEY + "kind.active", number(cost.amount()),
                Component.translatable(KEY + "resource." + cost.resource().name().toLowerCase(Locale.ROOT)),
                number(skill.cooldown())).withStyle(ChatFormatting.AQUA);
    }

    static MutableComponent effectLine(SkillCatalog.Skill skill, Player player) {
        return effectLine(skill.effect(), player);
    }

    static MutableComponent effectLine(SkillCatalog.Effect effect, Player player) {
        String damage = number(power(effect, player, "damage"));
        MutableComponent line = switch (effect.type()) {
            case "strike" -> Component.translatable(KEY + "effect.strike", damage, number(effect.value("range")));
            case "cleave" -> Component.translatable(KEY + "effect.cleave", damage, number(effect.value("radius")));
            case "nova" -> Component.translatable(KEY + "effect.nova", damage, number(effect.value("radius")));
            case "bolt" -> Component.translatable(KEY + (effect.magical() ? "effect.spell_bolt" : "effect.bolt"), damage,
                    number(effect.value("range")));
            case "dash" -> Component.translatable(KEY + (effect.value("distance") < 0 ? "effect.dash_back" : "effect.dash"),
                    number(Math.abs(effect.value("distance"))));
            case "heal" -> Component.translatable(KEY + (effect.value("radius") > 0 ? "effect.heal_area" : "effect.heal"),
                    number(power(effect, player, "heal")), number(effect.value("radius")));
            case "buff" -> Component.translatable(KEY + "effect.buff", effectName(effect), number(effect.value("effect_seconds")),
                    number(effect.value("radius")));
            case "robot_repair" -> Component.translatable(KEY + (effect.value("share") > 0 ? "effect.robot_repair_share" : "effect.robot_repair"),
                    number(power(effect, player, "heal")), percent(effect.value("share")));
            case "robot_pressure" -> Component.translatable(KEY + "effect.robot_pressure", number(effect.value("amount")));
            case "robot_boost" -> Component.translatable(KEY + "effect.robot_boost." + effect.target().orElse(""),
                    effect.target().filter("repair"::equals).isPresent() ? number(effect.value("amount")) : percent(effect.value("amount")),
                    number(effect.value("seconds")));
            case "robot_burst" -> Component.translatable(KEY + "effect.robot_burst", damage, number(effect.value("radius")));
            case "robot_call" -> Component.translatable(KEY + "effect.robot_call");
            case "robot_charge" -> Component.translatable(KEY + "effect.robot_charge", number(effect.value("distance")), damage);
            case "robot_volley" -> Component.translatable(KEY + "effect.robot_volley", number(effect.value("shots")), damage);
            case "attribute" -> Component.translatable(KEY + "effect.attribute." + effect.target().orElse("").replace(':', '.'),
                    effect.value("multiply") > 0 ? percent(effect.value("amount")) : number(effect.value("amount")));
            case "bonus" -> Component.translatable(KEY + "bonus." + effect.target().orElse(""), percent(effect.value("amount")));
            default -> Component.empty();
        };
        if (!effect.type().equals("buff") && !effect.type().equals("attribute") && !effect.type().equals("bonus")
                && effect.target().isPresent() && effect.value("effect_seconds") > 0) {
            line.append(Component.translatable(KEY + "effect.applies", effectName(effect), number(effect.value("effect_seconds"))));
        }
        if (effect.value("fire_seconds") > 0) {
            line.append(Component.translatable(KEY + "effect.fire", number(effect.value("fire_seconds"))));
        }
        if (effect.value("undead_damage") > 0) {
            line.append(Component.translatable(KEY + "effect.undead", number(effect.value("undead_damage"))));
        }
        return line;
    }

    private static Component effectName(SkillCatalog.Effect effect) {
        var name = SkillService.mobEffect(effect.target().orElse(""))
                .map(holder -> (Component) Component.translatable(holder.value().getDescriptionId()))
                .orElse(Component.literal(effect.target().orElse("")));
        int level = (int) effect.value("effect_level");
        return level > 1 ? Component.empty().append(name).append(" ")
                .append(Component.translatable("enchantment.level." + level)) : name;
    }

    /** Steps done on a quest: kills or the visit from the server, goods carried for a gather quest. */
    static int done(SkillCatalog.Skill skill, rpg.medievalrpg.networking.SkillPackets.Quest quest, Player player) {
        var objective = skill.quest().objective();
        if (objective.type().equals("gather")) {
            return player == null ? 0 : Math.min(objective.count(), rpg.medievalrpg.economy.Wallet.plainCount(
                    player.getInventory().items, rpg.medievalrpg.player.skill.ClassQuests.matcher(objective)));
        }
        return quest.progress();
    }

    /** Short progress of a quest in progress: «3/5», or distance and bearing for a place not reached yet. */
    static Component progress(SkillCatalog.Skill skill, rpg.medievalrpg.networking.SkillPackets.Quest quest, Player player) {
        var objective = skill.quest().objective();
        if (!objective.type().equals("visit")) return Component.literal(done(skill, quest, player) + "/" + objective.count());
        if (quest.progress() >= 1 || quest.destination().isEmpty() || player == null) {
            return Component.translatable("quest.medievalrpg.visit_short_done");
        }
        var destination = quest.destination().get();
        double dx = destination.getX() + 0.5 - player.getX();
        double dz = destination.getZ() + 0.5 - player.getZ();
        return Component.translatable("quest.medievalrpg.visit_short", (int) Math.round(Math.sqrt(dx * dx + dz * dz)),
                bearing(dx, dz));
    }

    /** Compass direction of a horizontal offset, as a translated abbreviation. */
    static Component bearing(double dx, double dz) {
        // Minecraft: north is -Z, east is +X.
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = Math.floorMod((int) Math.round(angle / 45), 8);
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return Component.translatable("direction.medievalrpg." + names[sector]);
    }
}
