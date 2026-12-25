package rpg.medievalrpg.npc;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class NpcLifeSettings {
    public static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue DAYS_PER_YEAR;
    static final ModConfigSpec.IntValue POPULATION_LIMIT;
    static final ModConfigSpec.IntValue BIRTH_COOLDOWN_DAYS;
    static final ModConfigSpec.BooleanValue NATURAL_DEATH;
    static final ModConfigSpec.BooleanValue BIRTHS;
    public static final ModConfigSpec.IntValue HOLD_DAYS;

    /** The king of the capital (rpg.medievalrpg.king). */
    public static final ModConfigSpec.IntValue KING_PASS_RANK;
    public static final ModConfigSpec.IntValue KING_LEVEL;
    public static final ModConfigSpec.IntValue KING_DUEL_SECONDS;
    public static final ModConfigSpec.IntValue KING_DUEL_DAMAGE;
    public static final ModConfigSpec.IntValue DARK_KING_DAYS;
    public static final ModConfigSpec.IntValue CONQUEST_DAYS;
    public static final ModConfigSpec.IntValue WAR_DAYS;
    public static final ModConfigSpec.IntValue FESTIVAL_DAYS;
    public static final ModConfigSpec.IntValue DRAGON_DAYS;
    public static final ModConfigSpec.IntValue DRAGON_RETURN_DAYS;
    public static final ModConfigSpec.IntValue PIRATE_MINUTES;

    public static final ModConfigSpec.IntValue CHILD_DAYS;
    public static final ModConfigSpec.IntValue FAMILY_SIZE;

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
        builder.push("king");
        KING_PASS_RANK = builder.comment("Guild rank needed for the pass to the tower: 0 = E, 1 = D, 2 = C, 3 = B, 4 = A, 5 = S, 6 = SS.")
                .defineInRange("passRank", 3, 0, 6);
        KING_LEVEL = builder.comment("RPG level from which the king accepts a duel.").defineInRange("duelLevel", 30, 0, 500);
        KING_DUEL_SECONDS = builder.comment("Seconds a player has to last against the king.").defineInRange("duelSeconds", 60, 10, 600);
        KING_DUEL_DAMAGE = builder.comment("Damage dealt to the king that ends the duel at once.").defineInRange("duelDamage", 100, 1, 900);
        DARK_KING_DAYS = builder.comment("Days until the king of the dark capital is back on his throne after being killed.").defineInRange("darkKingDays", 7, 1, 365);
        CONQUEST_DAYS = builder.comment("Days a village taken by the Legion stays in ruins before its people return.").defineInRange("conquestDays", 5, 1, 365);
        WAR_DAYS = builder.comment("Days, more or less, between two armies that march by themselves against a village. 0 for none.").defineInRange("warDays", 3, 0, 365);
        FESTIVAL_DAYS = builder.comment("Days between two feasts of the same village; each has its own day. 0 for none.").defineInRange("festivalDays", 12, 0, 365);
        DRAGON_DAYS = builder.comment("Days, more or less, between two villages attacked by a dragon whose lair somebody has seen. 0 for none.").defineInRange("dragonDays", 7, 0, 365);
        DRAGON_RETURN_DAYS = builder.comment("Days until another dragon moves into the lair of one that was slain.").defineInRange("dragonReturnDays", 20, 1, 365);
        PIRATE_MINUTES = builder.comment("Minutes, more or less, a ship sails the deep sea before pirates come for it. 0 for none.").defineInRange("pirateMinutes", 14, 0, 600);
        HOLD_DAYS = builder.comment("Days, more or less, between two attacks on the village of a player, counting only those its founder plays. 0 for none.").defineInRange("holdAttackDays", 5, 0, 365);
        builder.pop();
        builder.push("family");
        CHILD_DAYS = builder.comment("Days a child of a player takes to grow up.").defineInRange("childDays", 20, 1, 365);
        FAMILY_SIZE = builder.comment("Most members of the family of a player, not counting the players.").defineInRange("familySize", 24, 1, 100);
        builder.pop();
        SPEC = builder.build();
    }

    private NpcLifeSettings() {}
}
