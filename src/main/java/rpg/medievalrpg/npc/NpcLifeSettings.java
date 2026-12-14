package rpg.medievalrpg.npc;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class NpcLifeSettings {
    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue DAYS_PER_YEAR;
    static final ModConfigSpec.IntValue POPULATION_LIMIT;
    static final ModConfigSpec.IntValue BIRTH_COOLDOWN_DAYS;
    static final ModConfigSpec.BooleanValue NATURAL_DEATH;
    static final ModConfigSpec.BooleanValue BIRTHS;

    static {
        var builder = new ModConfigSpec.Builder();
        DAYS_PER_YEAR = builder.comment("Minecraft days for one year of NPC life.")
                .defineInRange("daysPerYear", 7, 1, 365);
        POPULATION_LIMIT = builder.comment("Maximum living residents eligible for births in the starter settlement.")
                .defineInRange("populationLimit", 120, 1, 500);
        BIRTH_COOLDOWN_DAYS = builder.comment("Minimum time until a couple can have another child.")
                .defineInRange("birthCooldownDays", 14, 1, 365);
        NATURAL_DEATH = builder.define("naturalDeath", true);
        BIRTHS = builder.define("births", true);
        SPEC = builder.build();
    }

    private NpcLifeSettings() {}
}
