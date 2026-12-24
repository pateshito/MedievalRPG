package rpg.medievalrpg.king;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.RoyalPackets;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.NpcGuilds;
import rpg.medievalrpg.npc.NpcIdentity;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.npc.NpcLifeSettings;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.skill.ClassQuests;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Foes;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.LordArmor;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The road to the king: the pass, which the guild master of the capital gives for a quest to members of high rank; the
 * duel; the king's quests, which earn trust; and the last one, which teaches the ultimate skill of the player's class.
 * One quest at a time, the server checks every step, and each player's progress is its own ({@link RoyalState}).
 */
public final class RoyalQuests {
    /** How close the player has to stay to the king or the guild master it talked to; the king is tall. */
    private static final double REACH = 9;
    private static final int DAY = 24_000;
    private static final Map<ServerPlayer, Mob> GIVERS = new WeakHashMap<>();
    private final ProgressionService progression;
    private final SkillService skills;

    public RoyalQuests(ProgressionService progression, SkillService skills) {
        this.progression = progression;
        this.skills = skills;
    }

    // ---- state

    public static RoyalState state(ServerPlayer player) {
        return player.getData(ModAttachments.ROYAL);
    }

    /** Sets the player's state and tells its client. */
    public static void change(ServerPlayer player, RoyalState state) {
        player.setData(ModAttachments.ROYAL, state);
        synchronize(player);
    }

    static void approve(ServerPlayer player) {
        change(player, state(player).withApproval(true));
        rpg.medievalrpg.player.Milestones.grant(player, "kings_duel");
        rpg.medievalrpg.player.wardrobe.Wardrobe.award(player, prize(player));
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("wardrobe.medievalrpg.royal",
                net.minecraft.network.chat.Component.keybind("key.medievalrpg.appearance")), false);
    }

    /** The looks of the king of one's side, for having his approval. */
    private static java.util.List<net.minecraft.world.item.Item> prize(ServerPlayer player) {
        return Sides.evil(player) ? LordArmor.of(LordKind.DARK_KING) : RegaliaItems.items();
    }

    static long today(ServerPlayer player) {
        return player.server.overworld().getDayTime() / DAY;
    }

    private static boolean wanted(ServerPlayer player) {
        var level = player.server.overworld();
        return Settlements.get(level).capital(Sides.of(player)).filter(capital -> NpcLaw.wanted(level, capital.center, player)).isPresent();
    }

    /** Whether the guards of the tower let the player through: with the pass, and not wanted in the capital. */
    public static boolean mayEnter(ServerPlayer player, BlockPos capital) {
        // The Legion asks nobody for leave: its people have the guards of the city to deal with.
        if (Sides.evil(player)) return true;
        return state(player).pass() && !NpcLaw.wanted(player.server.overworld(), capital, player);
    }

    private static KingCatalog.Quest quest(ServerPlayer player, String id) {
        return KingCatalog.get(Sides.of(player)).quest(id, SkillService.archetype(player).orElse(null)).orElse(null);
    }

    // ---- talking

    /** Talks to the king, or to the guild master of the capital about the pass. */
    public static void open(ServerPlayer player, Mob giver) {
        boolean king = King.serves(player, giver);
        if (king && King.busy(giver)) {
            if (!King.fighting(player)) King.say(giver, player, "busy", ChatFormatting.GRAY);
            return;
        }
        GIVERS.put(player, giver);
        synchronize(player);
        if (player instanceof FakePlayer) return;
        if (giver instanceof Lord lord) {
            PacketDistributor.sendToPlayer(player, new RoyalPackets.Open(true, lord.called(), lord.faction().race().toString()));
            return;
        }
        var identity = giver instanceof Villager villager ? MedievalVillagers.identity(villager) : java.util.Optional.<NpcIdentity>empty();
        PacketDistributor.sendToPlayer(player, new RoyalPackets.Open(king, identity.map(NpcIdentity::name).orElse(""),
                identity.map(who -> who.race().toString()).orElse("")));
    }

    private static Mob giver(ServerPlayer player, boolean king) {
        var giver = GIVERS.get(player);
        return giver != null && giver.isAlive() && giver.level() == player.level() && King.serves(player, giver) == king
                && giver.distanceToSqr(player) <= REACH * REACH ? giver : null;
    }

    public void act(ServerPlayer player, RoyalPackets.Action.Kind kind, String quest) {
        String problem = switch (kind) {
            case DUEL -> duel(player);
            case ACCEPT -> accept(player, quest);
            case TURN_IN -> turnIn(player);
            case ABANDON -> abandon(player);
        };
        if (problem != null) player.displayClientMessage(Component.translatable("king.medievalrpg.problem." + problem), true);
        synchronize(player);
    }

    /** Asks the king for the duel; returns a problem key or null. */
    public String duel(ServerPlayer player) {
        var king = giver(player, true);
        var state = state(player);
        if (king == null) return "away";
        if (!player.isAlive() || player.isSpectator()) return "away";
        if (state.approved()) return "approved";
        if (King.busy(king) || king instanceof Lord && king.getTarget() != null) return "busy";
        if (ProgressionService.level(player) < NpcLifeSettings.KING_LEVEL.get()) return "level";
        if (state.duelDay() == today(player)) return "tomorrow";
        change(player, state.withDuelDay(today(player)));
        King.challenge(king, player);
        return null;
    }

    /** Why the player cannot take a quest now, or null if it can. Where it is asked for is checked by {@link #accept}. */
    public static String acceptProblem(ServerPlayer player, KingCatalog.Quest quest) {
        var catalog = KingCatalog.get(Sides.of(player));
        var state = state(player);
        if (state.quest().isPresent()) return "active";
        if (quest.id().equals(catalog.pass().id())) {
            if (state.pass()) return "has_pass";
            if (NpcGuilds.bestRank(player) < NpcLifeSettings.KING_PASS_RANK.get()) return "rank";
            return wanted(player) ? "wanted" : null;
        }
        if (!state.approved()) return "not_approved";
        if (catalog.level(state.trust()) < quest.level()) return "trust";
        if (quest.id().equals(catalog.last().id())) {
            var skill = SkillService.archetype(player).flatMap(SkillCatalog.get()::ultimate).orElse(null);
            if (skill == null) return "no_class";
            return SkillService.state(player).knows(skill.id()) ? "learned" : null;
        }
        return state.daysLeft(quest.id(), today(player)) > 0 ? "waiting" : null;
    }

    public String accept(ServerPlayer player, String id) {
        var quest = quest(player, id);
        if (quest == null) return "unknown";
        if (giver(player, !id.equals(KingCatalog.get(Sides.of(player)).pass().id())) == null) return "away";
        var problem = acceptProblem(player, quest);
        if (problem != null) return problem;
        change(player, state(player).withQuest(new RoyalState.Active(id, java.util.List.of())));
        player.displayClientMessage(Component.translatable("quest.medievalrpg.accepted", Component.translatable(quest.translationKey())), false);
        quest.objectives().stream().filter(objective -> objective.type().equals("kill") && Foes.inStrongholds(objective.targetId()))
                .findFirst().ifPresent(objective -> Foes.pointTo(player, objective.targetId()));
        return null;
    }

    public String abandon(ServerPlayer player) {
        var state = state(player);
        if (state.quest().isEmpty()) return "not_active";
        change(player, state.withQuest(null));
        return null;
    }

    /** Hands in the quest in progress: takes what it asked for and gives its reward. */
    public String turnIn(ServerPlayer player) {
        var state = state(player);
        var active = state.quest().orElse(null);
        var quest = active == null ? null : quest(player, active.id());
        if (quest == null) return "not_active";
        var catalog = KingCatalog.get(Sides.of(player));
        boolean pass = quest.id().equals(catalog.pass().id()), last = quest.id().equals(catalog.last().id());
        var giver = giver(player, !pass);
        if (giver == null) return "away";
        var gathers = new ArrayList<SkillCatalog.Objective>();
        for (int i = 0; i < quest.objectives().size(); i++) {
            var objective = quest.objectives().get(i);
            if (objective.type().equals("gather")) {
                if (Wallet.plainCount(player.getInventory().items, ClassQuests.matcher(objective)) < objective.count()) return "missing_items";
                gathers.add(objective);
            } else if (active.step(i) < objective.goal()) return "unfinished";
        }
        var ultimate = last ? SkillService.archetype(player).flatMap(SkillCatalog.get()::ultimate).orElse(null) : null;
        if (last && ultimate == null) return "no_class";
        // The copper goes first: it is the only part that can fail, and then nothing has been taken.
        boolean first = gathers.isEmpty();
        if (!Wallet.exchange(player, first ? stack -> false : ClassQuests.matcher(gathers.getFirst()),
                first ? 0 : gathers.getFirst().count(), quest.copper())) return "no_room";
        for (int i = 1; i < gathers.size(); i++) Wallet.exchange(player, ClassQuests.matcher(gathers.get(i)), gathers.get(i).count(), 0);
        if (!state.done().containsKey(quest.id())) {
            for (var reward : quest.items()) player.getInventory().placeItemBackInInventory(reward.stack());
        }
        int before = catalog.level(state.trust());
        var next = state.finish(today(player)).withTrust(state.trust() + quest.trust());
        change(player, pass ? next.withPass(true) : next);
        if (quest.xp() > 0) progression.awardXp(player, quest.xp());
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1);
        player.displayClientMessage(Component.translatable("king.medievalrpg.completed", Component.translatable(quest.translationKey())), false);
        if (pass) player.displayClientMessage(Component.translatable("king.medievalrpg." + (Sides.evil(player) ? "dark." : "") + "pass_given").withStyle(ChatFormatting.GOLD), false);
        if (pass) rpg.medievalrpg.player.Milestones.grant(player, "royal_pass");
        int level = catalog.level(next.trust());
        if (level > before) {
            King.say(giver, player, "trust", ChatFormatting.GOLD, Component.translatable("king.medievalrpg.trust." + level));
        }
        if (ultimate != null) {
            player.setData(ModAttachments.SKILLS, SkillService.state(player).unlock(ultimate.id()));
            skills.synchronize(player);
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
            King.say(giver, player, "ultimate", ChatFormatting.GOLD, Component.translatable(ultimate.translationKey()));
            rpg.medievalrpg.player.Milestones.grant(player, "ultimate_skill");
        }
        return null;
    }

    // ---- progress

    public void onKill(LivingDeathEvent event) {
        var victim = event.getEntity();
        var killer = event.getSource().getEntity() instanceof ServerPlayer direct ? direct : victim.getKillCredit();
        if (!(killer instanceof ServerPlayer first) || first instanceof FakePlayer) return;
        for (var player : rpg.medievalrpg.party.Parties.hunters(first)) count(player, victim);
    }

    private static void count(ServerPlayer player, net.minecraft.world.entity.LivingEntity victim) {
        var active = state(player).quest().orElse(null);
        var quest = active == null ? null : quest(player, active.id());
        if (quest == null) return;
        var next = active;
        for (int i = 0; i < quest.objectives().size(); i++) {
            var objective = quest.objectives().get(i);
            if (!objective.type().equals("kill") || active.step(i) >= objective.goal() || !ClassQuests.counts(objective, victim)) continue;
            next = next.advance(i);
            player.displayClientMessage(Component.translatable("quest.medievalrpg.progress", Component.translatable(quest.translationKey()),
                    next.step(i), objective.goal()), true);
        }
        if (next != active) change(player, state(player).withQuest(next));
    }

    // ---- client sync

    public static void synchronize(ServerPlayer player) {
        // Whoever won his approval before it had a prize gets it too.
        if (state(player).approved()) rpg.medievalrpg.player.wardrobe.Wardrobe.award(player, prize(player));
        if (!(player instanceof FakePlayer)) PacketDistributor.sendToPlayer(player, snapshot(player));
    }

    public static RoyalPackets.Snapshot snapshot(ServerPlayer player) {
        var state = state(player);
        long today = today(player);
        var waiting = new java.util.HashMap<String, Integer>();
        state.done().keySet().forEach(id -> waiting.put(id, state.daysLeft(id, today)));
        return new RoyalPackets.Snapshot(Sides.of(player), state.pass(), wanted(player), state.approved(), state.duelDay() == today,
                NpcGuilds.bestRank(player), NpcLifeSettings.KING_PASS_RANK.get(), NpcLifeSettings.KING_LEVEL.get(),
                NpcLifeSettings.KING_DUEL_SECONDS.get(), NpcLifeSettings.KING_DUEL_DAMAGE.get(), state.trust(), state.quest(), waiting);
    }
}
