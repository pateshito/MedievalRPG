package rpg.medievalrpg.player;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.hunter.Hunter;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.npc.GuildCatalog;
import rpg.medievalrpg.npc.NpcGuilds;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.player.training.TrainingService;
import rpg.medievalrpg.robot.Specialty;
import rpg.medievalrpg.rune.RuneSmith;

import java.util.List;

/**
 * The advancements of the mod's tab that no vanilla trigger can tell. They give nothing, but some are rewarded with an accessory ({@link rpg.medievalrpg.accessory.TrinketSources}); tools/advancements.py writes
 * them, and the others, which need no code.
 */
public final class Milestones {
    /** The hunting level of its advancement. */
    public static final int HUNTER_LEVEL = 3;

    /** The forging level of its advancement. */
    public static final int FORGE_LEVEL = 3;

    private Milestones() {}

    /** Completes the advancement {@code id} of the mod for {@code player}, if there is one and it is not done yet. */
    public static void grant(ServerPlayer player, String id) {
        if (player instanceof FakePlayer) return;
        var advancement = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, id));
        if (advancement == null) return;
        var progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) return;
        for (var criterion : List.copyOf(advancement.value().criteria().keySet())) player.getAdvancements().award(advancement, criterion);
    }

    /** The advancements of the general level that {@code level} reaches. */
    public static void level(ServerPlayer player, int level) {
        if (level >= 10) grant(player, "level_10");
        if (level >= 30) grant(player, "level_30");
    }

    /** The advancement of the guilds that {@code rank}, an index in {@link GuildCatalog#RANKS}, reaches. */
    public static void guildRank(ServerPlayer player, int rank) {
        if (rank >= GuildCatalog.RANKS.indexOf("B")) grant(player, "guild_rank_b");
    }

    /** What a character from before there were advancements has clearly done already. */
    public static void onLogin(ServerPlayer player) {
        level(player, ProgressionService.level(player));
        if (!TrainingService.learned(player).isEmpty()) grant(player, "profession");
        int rank = NpcGuilds.bestRank(player);
        if (rank >= 0) grant(player, "join_guild");
        guildRank(player, rank);
        var royal = RoyalQuests.state(player);
        if (royal.pass()) grant(player, "royal_pass");
        if (royal.approved()) grant(player, "kings_duel");
        var unlocked = SkillService.state(player).unlocked();
        if (!unlocked.isEmpty()) grant(player, "first_skill");
        if (SkillService.ultimate(player).isPresent()) grant(player, "ultimate_skill");
        if (Specialty.of(player).isPresent()) grant(player, "engineer_specialty");
        if (Hunter.is(player) && Hunter.state(player).level() >= HUNTER_LEVEL) grant(player, "hunter_level_3");
        if (RuneSmith.is(player)) {
            var forge = RuneSmith.state(player);
            if (!forge.known().isEmpty()) grant(player, "rune_engraved");
            if (forge.level() >= FORGE_LEVEL) grant(player, "forge_level_3");
        }
    }
}
