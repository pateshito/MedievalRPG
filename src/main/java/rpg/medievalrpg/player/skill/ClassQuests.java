package rpg.medievalrpg.player.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Foes;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Minimal quest system for class quests (DISEÑO_PROGRESION.md, section 6; master specification, section 22). A
 * class instructor or a guild board offers them; the player accepts one, the server follows its progress, and
 * handing it in to an instructor or a board unlocks the skill and pays the reward. Only the player's class.
 */
public final class ClassQuests {
    /** How close the player has to stay to the instructor or board it opened the quests from. */
    public static final double GIVER_REACH = 8;
    /** How close to a visit destination counts as having reached it, horizontally. */
    public static final double ARRIVAL = 12;
    private final ProgressionService progression;
    private final SkillService skills;
    /** Where each player opened the quest screen: the instructor or the board. */
    private final Map<ServerPlayer, Giver> givers = new WeakHashMap<>();

    public ClassQuests(ProgressionService progression, SkillService skills) {
        this.progression = progression;
        this.skills = skills;
    }

    /** Who offers the quests: an instructor (entity) or a guild board (block position). */
    public record Giver(Optional<Entity> instructor, Optional<BlockPos> board) {
        boolean near(ServerPlayer player) {
            if (instructor.isPresent()) {
                var entity = instructor.get();
                return entity.isAlive() && entity.level() == player.level() && entity.distanceToSqr(player) <= GIVER_REACH * GIVER_REACH;
            }
            return board.isPresent() && player.distanceToSqr(board.get().getCenter()) <= GIVER_REACH * GIVER_REACH;
        }
    }

    /** Opens the quest screen from an instructor or a guild board. */
    public void open(ServerPlayer player, Giver giver, String name) {
        givers.put(player, giver);
        skills.synchronize(player);
        if (!(player instanceof FakePlayer)) {
            PacketDistributor.sendToPlayer(player, new SkillPackets.OpenQuests(name));
        }
    }

    public void act(ServerPlayer player, SkillPackets.QuestAction.Action action, ResourceLocation skill) {
        String problem = switch (action) {
            case ACCEPT -> accept(player, skill);
            case ABANDON -> abandon(player, skill);
            case TURN_IN -> turnIn(player, skill);
        };
        if (problem != null) {
            player.displayClientMessage(Component.translatable("quest.medievalrpg.problem." + problem), true);
        }
        skills.synchronize(player);
    }

    private boolean atGiver(ServerPlayer player) {
        var giver = givers.get(player);
        return giver != null && giver.near(player);
    }

    /** Why the player cannot take this quest now, or null if it can. */
    public String acceptProblem(ServerPlayer player, SkillCatalog.Skill skill) {
        var state = SkillService.state(player);
        if (skill.ultimate()) return "royal";
        if (SkillService.archetype(player).filter(skill.archetype()::equals).isEmpty()) return "other_class";
        if (state.knows(skill.id())) return "known";
        if (state.quests().containsKey(skill.id())) return "active";
        if (ProgressionService.level(player) < skill.quest().minLevel()) return "level";
        if (skill.quest().after().filter(previous -> !state.knows(previous)).isPresent()) return "after";
        if (state.quests().size() >= SkillState.MAX_QUESTS) return "full";
        return null;
    }

    /** Accepts a quest; returns a problem key or null. */
    public String accept(ServerPlayer player, ResourceLocation id) {
        var skill = SkillService.catalog().skill(id).orElse(null);
        if (skill == null) return "unknown";
        if (!atGiver(player)) return "away";
        var problem = acceptProblem(player, skill);
        if (problem != null) return problem;
        var objective = Foes.facing(skill.quest().objective(), Sides.of(player));
        Optional<BlockPos> destination = objective.type().equals("visit")
                ? Optional.of(destination(player, objective.minDistance(), objective.maxDistance())) : Optional.empty();
        player.setData(ModAttachments.SKILLS, SkillService.state(player)
                .withQuest(id, new SkillState.QuestProgress(0, destination)));
        player.displayClientMessage(Component.translatable("quest.medievalrpg.accepted",
                Component.translatable(questKey(id, Sides.of(player)))), false);
        if (objective.type().equals("kill")) Foes.pointTo(player, objective.targetId());
        return null;
    }

    /** Abandons a quest in progress; possible anywhere. */
    public String abandon(ServerPlayer player, ResourceLocation id) {
        var state = SkillService.state(player);
        if (!state.quests().containsKey(id)) return "not_active";
        player.setData(ModAttachments.SKILLS, state.withoutQuest(id));
        return null;
    }

    /** Hands in a finished quest: takes the goods of a gather quest, unlocks the skill and pays XP and copper. */
    public String turnIn(ServerPlayer player, ResourceLocation id) {
        var skill = SkillService.catalog().skill(id).orElse(null);
        var state = SkillService.state(player);
        var progress = state.quests().get(id);
        if (skill == null || progress == null) return "not_active";
        if (!atGiver(player)) return "away";
        var objective = Foes.facing(skill.quest().objective(), Sides.of(player));
        var quest = skill.quest();
        if (objective.type().equals("gather")) {
            if (!Wallet.exchange(player, matcher(objective), objective.count(), quest.copper())) return "missing_items";
        } else {
            if (progress.progress() < objective.goal()) return "unfinished";
            if (quest.copper() > 0 && !Wallet.exchange(player, stack -> false, 0, quest.copper())) return "no_room";
        }
        var next = SkillService.state(player).unlock(id);
        if (skill.active()) next = next.equipIfFree(id);
        player.setData(ModAttachments.SKILLS, next);
        if (quest.xp() > 0) progression.awardXp(player, quest.xp());
        skills.applyPassives(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.2F);
        player.displayClientMessage(Component.translatable("quest.medievalrpg.completed",
                Component.translatable(skill.translationKey())), false);
        rpg.medievalrpg.player.Milestones.grant(player, "first_skill");
        return null;
    }

    /** Items a gather objective accepts. */
    public static Predicate<ItemStack> matcher(SkillCatalog.Objective objective) {
        var id = ResourceLocation.tryParse(objective.targetId());
        if (id == null) return stack -> false;
        if (objective.tag()) {
            var tag = TagKey.create(Registries.ITEM, id);
            return stack -> stack.is(tag);
        }
        var item = BuiltInRegistries.ITEM.get(id);
        return stack -> stack.is(item);
    }

    /** Whether a kill objective counts {@code victim}. */
    public static boolean counts(SkillCatalog.Objective objective, LivingEntity victim) {
        if (objective.target().filter(SkillCatalog.ANY_MONSTER::equals).isPresent()) return victim instanceof Enemy;
        if (Foes.role(objective.targetId())) return Foes.counts(objective.targetId(), victim);
        var id = ResourceLocation.tryParse(objective.targetId());
        if (id == null) return false;
        if (objective.tag()) return victim.getType().is(TagKey.create(Registries.ENTITY_TYPE, id));
        return BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).equals(id);
    }

    public static String questKey(ResourceLocation skill) {
        return "quest." + skill.getNamespace() + "." + skill.getPath();
    }

    /** Quests that tell of the strongholds, which for the Legion are of the villages of the Crown. */
    private static final java.util.Set<String> OF_WAR = java.util.Set.of("guardian_charge", "rending_blow", "spellweaver", "executioner", "berserk", "relentless", "crushing_blow",
            "blade_dance", "assassinate");

    /** The title of the quest of {@code skill} as told to those of {@code side}. */
    public static String questKey(ResourceLocation skill, Side side) {
        return questKey(skill) + (side == Side.EVIL && OF_WAR.contains(skill.getPath()) ? ".evil" : "");
    }

    /** A point at a random bearing between the two distances from the player, on the surface if it is loaded. */
    private static BlockPos destination(ServerPlayer player, int min, int max) {
        var random = player.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        double distance = min + random.nextDouble() * Math.max(0, max - min);
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
        var level = player.level();
        int y = level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
                : player.getBlockY();
        return new BlockPos(x, y, z);
    }

    // ---- progress

    public void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || killer instanceof FakePlayer) return;
        for (var player : rpg.medievalrpg.party.Parties.hunters(killer)) count(player, event);
    }

    private void count(ServerPlayer player, LivingDeathEvent event) {
        var state = SkillService.state(player);
        if (state.quests().isEmpty()) return;
        var next = state;
        for (var entry : state.quests().entrySet()) {
            var skill = SkillService.catalog().skill(entry.getKey()).orElse(null);
            if (skill == null) continue;
            var objective = Foes.facing(skill.quest().objective(), Sides.of(player));
            if (!objective.type().equals("kill") || entry.getValue().progress() >= objective.goal()
                    || !counts(objective, event.getEntity())) continue;
            var advanced = entry.getValue().advance(objective.goal());
            next = next.withQuest(entry.getKey(), advanced);
            player.displayClientMessage(Component.translatable("quest.medievalrpg.progress",
                    Component.translatable(questKey(entry.getKey(), Sides.of(player))), advanced.progress(), objective.goal()), true);
        }
        if (next != state) {
            player.setData(ModAttachments.SKILLS, next);
            skills.synchronize(player);
        }
    }

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 10
                || player.level().dimension() != Level.OVERWORLD) return;
        var state = SkillService.state(player);
        if (state.quests().isEmpty()) return;
        var next = state;
        for (var entry : state.quests().entrySet()) {
            var progress = entry.getValue();
            if (progress.destination().isEmpty() || progress.progress() >= 1) continue;
            var target = progress.destination().get();
            double dx = player.getX() - (target.getX() + 0.5);
            double dz = player.getZ() - (target.getZ() + 0.5);
            if (dx * dx + dz * dz <= ARRIVAL * ARRIVAL) {
                next = next.withQuest(entry.getKey(), progress.advance(1));
                player.displayClientMessage(Component.translatable("quest.medievalrpg.arrived",
                        Component.translatable(questKey(entry.getKey(), Sides.of(player)))), false);
            }
        }
        if (next != state) {
            player.setData(ModAttachments.SKILLS, next);
            skills.synchronize(player);
        }
    }
}
