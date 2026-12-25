package rpg.medievalrpg.story;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.manual.FirstStep;
import rpg.medievalrpg.networking.StoryPackets;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.party.Parties;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.stronghold.Foes;
import rpg.medievalrpg.stronghold.GuildHalls;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The main story, which is also how the game is taught: the server follows each player along the {@link StoryStep steps}, brings
 * those who have something to say to where the player is, listens to the answers and says where to go next. What is said and how it
 * looks is up to the client. Every player lives their own; nothing of it changes the world of the others.
 */
public final class Story {
    private static final int EVERY = 20, VILLAGE_MARGIN = 28, CALL_REST = 200, SEARCH_AGAIN = 400;
    private static final String GREETED = "medievalrpg:story_king_day";
    /** Which of the names offered is hers, and which answer at the chair means it. */
    static final int HER_NAME = 1;
    static final int YES = 0;
    /** The founders one may go after once the first has spoken. */
    private static final List<GuildHalls.Guild> OTHERS = List.of(GuildHalls.Guild.MERCHANTS, GuildHalls.Guild.SMITHS, GuildHalls.Guild.MAGES);

    /** What is being said to somebody, and by whom. */
    private record Telling(int entity, String scene) {}

    /** Where the present step sends somebody; {@code from} is where they were when it was worked out. */
    private static final class Course {
        String what = "";
        BlockPos from = BlockPos.ZERO;
        long at = Long.MIN_VALUE;
        Optional<BlockPos> found = Optional.empty();
        @Nullable Optional<BlockPos> told;
    }

    private static final Map<UUID, Telling> TELLING = new HashMap<>();
    private static final Map<UUID, Course> COURSES = new HashMap<>();
    private static final Map<UUID, Long> CALLED = new HashMap<>();
    /** Those the ink still has to come for, after a founder has spoken. */
    private static final Set<UUID> FOLLOWED = new HashSet<>();

    private Story() {}

    // ---- state

    public static StoryState state(ServerPlayer player) {
        return player.getData(ModAttachments.STORY);
    }

    static void change(ServerPlayer player, StoryState state) {
        player.setData(ModAttachments.STORY, state);
    }

    private static boolean ready(ServerPlayer player) {
        return !(player instanceof FakePlayer) && player.isAlive() && !player.isSpectator() && player.getData(ModAttachments.PLAYER_PROFILE).character().isPresent();
    }

    /** Whether the story of {@code player} needs {@code kind} to be there. */
    static boolean wants(ServerPlayer player, FigureKind kind) {
        var state = state(player);
        if (!ready(player)) return false;
        // Whoever is in the Margin needs somebody to show them the way out.
        if (kind == FigureKind.CHRONICLER && Margin.in(player.level())) return true;
        if (state.hidden()) return false;
        boolean chair = state.ending().filter(Ending.CHAIR::equals).isPresent();
        return switch (kind) {
            case CHRONICLER -> !chair;
            case CORRECTOR -> chair || state.step().figure == FigureKind.CORRECTOR || state.step() == StoryStep.THE_CHAIR && Margin.in(player.level());
            case KING, DARK_KING -> false;
            default -> echoes(state, kind.guild);
        };
    }

    /** Whether the echo of the founder of {@code guild} still has something to tell. */
    private static boolean echoes(StoryState state, GuildHalls.Guild guild) {
        return !state.step().before(StoryStep.CHAMPION) && state.beaten().contains(guild) && !state.heard().contains(guild);
    }

    /** Who guides the player: she, or he once she is gone. */
    static FigureKind guide(StoryState state) {
        return state.ending().filter(Ending.CHAIR::equals).isPresent() ? FigureKind.CORRECTOR : FigureKind.CHRONICLER;
    }

    /** Whom the present step wants the player to speak to, or null. */
    @Nullable
    private static FigureKind speaker(StoryState state) {
        return state.step() == StoryStep.EPILOGUE ? guide(state) : state.step().figure;
    }

    // ---- going on

    /** Whether what the present step asks for has been done. What has to be heard is ended by hearing it. */
    private static boolean satisfied(ServerPlayer player, StoryState state) {
        var step = state.step();
        return switch (step.goal) {
            case FIRST -> player.getData(ModAttachments.MANUAL).done().contains(step.lesson) || !FirstStep.of(Gnomes.is(player)).contains(step.lesson);
            case BLOTS -> state.progress() >= StoryStep.BLOTS || player.level().getDifficulty() == Difficulty.PEACEFUL;
            case CAPTAIN, CORRECTOR -> state.progress() >= 1;
            case HALL -> state.beaten().contains(GuildHalls.Guild.ADVENTURERS) || GuildHalls.at(player.serverLevel(), player.blockPosition()) == GuildHalls.Guild.ADVENTURERS;
            case FOUNDER -> state.beaten().contains(GuildHalls.Guild.ADVENTURERS);
            case ECHO -> state.heard().contains(GuildHalls.Guild.ADVENTURERS);
            case ECHOES -> state.count() >= StoryStep.OTHERS;
            case PASS -> RoyalQuests.state(player).pass();
            default -> false;
        };
    }

    /** Goes past all the steps that are already done. */
    static void settle(ServerPlayer player) {
        var from = state(player).step();
        while (satisfied(player, state(player))) reward(player);
        announce(player, from);
    }

    /** The present step is done, whatever it asked for. */
    static void complete(ServerPlayer player) {
        var from = state(player).step();
        if (from == StoryStep.DONE) return;
        reward(player);
        while (satisfied(player, state(player))) reward(player);
        announce(player, from);
    }

    private static void reward(ServerPlayer player) {
        var state = state(player);
        var step = state.step();
        change(player, state.at(step.next()));
        if (step.xp > 0) Medievalrpg.progression().awardXp(player, step.xp);
        pay(player, step.copper);
        switch (step) {
            case THE_LINE -> Milestones.grant(player, "story_begins");
            case TORN_PAGE -> give(player, new ItemStack(StoryThings.lostPage()));
            case THREE -> Milestones.grant(player, "story_founders");
            case MARGIN -> Milestones.grant(player, "story_corrector");
            case THE_CHAIR -> state.ending().ifPresent(ending -> {
                Milestones.grant(player, "story_end");
                give(player, StoryThings.signed(player, ending));
            });
            default -> {}
        }
    }

    private static void announce(ServerPlayer player, StoryStep from) {
        var to = state(player).step();
        if (from == to) return;
        COURSES.remove(player.getUUID());
        StoryPackets.send(player, new StoryPackets.Turn(from.ordinal(), to.ordinal()));
    }

    private static void pay(ServerPlayer player, long copper) {
        if (copper <= 0 || Wallet.deposit(player, copper) || Wallet.exchange(player, stack -> false, 0, copper)) return;
        for (var currency : Currency.values()) {
            for (long left = currency.units(copper); left > 0; left -= 64) give(player, new ItemStack(ModItems.coin(currency), (int) Math.min(64, left)));
            copper %= currency.copperValue();
        }
    }

    static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static void advance(ServerPlayer player) {
        var state = state(player);
        change(player, state.withProgress(state.progress() + 1));
        settle(player);
    }

    /** The first steps the manual knows of have been taken. */
    public static void lesson(ServerPlayer player, FirstStep step) {
        if (ready(player) && state(player).active() && state(player).step().lesson == step) settle(player);
    }

    /** The founder of {@code guild} has been beaten in front of {@code player}. It is remembered even if the story has not come to it yet. */
    public static void beaten(ServerPlayer player, GuildHalls.Guild guild) {
        change(player, state(player).withBeaten(guild));
        if (state(player).active()) settle(player);
    }

    /** The Corrector has been beaten in front of {@code player}. */
    public static void corrected(ServerPlayer player) {
        if (state(player).step() == StoryStep.MARGIN) advance(player);
    }

    public static void onKill(LivingDeathEvent event) {
        var victim = event.getEntity();
        if (!((event.getSource().getEntity() instanceof ServerPlayer direct ? direct : victim.getKillCredit()) instanceof ServerPlayer killer) || killer instanceof FakePlayer) return;
        for (var player : Parties.hunters(killer)) {
            var state = state(player);
            if (!state.active()) continue;
            if (state.step().goal == StoryStep.Goal.BLOTS && victim instanceof Blot
                    || state.step().goal == StoryStep.Goal.CAPTAIN && captain(player, victim)) advance(player);
        }
    }

    /** For those of the Crown the captain of a fort; for the Legion, the champion of a village. */
    private static boolean captain(ServerPlayer player, LivingEntity victim) {
        return Foes.counts(Foes.facing(Foes.CAPTAIN, Sides.of(player)), victim);
    }

    // ---- talking

    /** Whether {@code player} is in the middle of listening to {@code figure}. */
    static boolean listening(ServerPlayer player, Figure figure) {
        var telling = TELLING.get(player.getUUID());
        return telling != null && telling.entity() == figure.getId();
    }

    private static void tell(ServerPlayer player, Mob speaker, FigureKind kind, String scene) {
        TELLING.put(player.getUUID(), new Telling(speaker.getId(), scene));
        if (speaker instanceof Figure figure) figure.talkTo(player);
        StoryPackets.send(player, new StoryPackets.Talk(speaker.getId(), kind.ordinal(), scene));
    }

    public static void talk(ServerPlayer player, Figure figure) {
        var state = state(player);
        if (!ready(player)) return;
        if (!wants(player, figure.kind())) {
            player.displayClientMessage(Component.translatable("story.medievalrpg.stranger", figure.getDisplayName()), true);
            return;
        }
        tell(player, figure, figure.kind(), scene(state, figure.kind(), Margin.in(player.level())));
        if (state.step() == StoryStep.DONE) StoryThings.replace(player);
    }

    /** What {@code kind} has to say to somebody who is at {@code state}. */
    static String scene(StoryState state, FigureKind kind, boolean margin) {
        if (kind.echo()) return echoes(state, kind.guild) ? kind.id() : "echo_again";
        var step = state.step();
        if (margin) return kind == FigureKind.CORRECTOR ? "margin_seat" : step == StoryStep.THE_CHAIR ? step.getSerializedName() : "leave";
        if (step == StoryStep.EPILOGUE) return "epilogue_" + state.ending().orElse(Ending.NAME).getSerializedName();
        if (step.goal == StoryStep.Goal.TALK && step.figure == kind) return step.getSerializedName();
        return kind == FigureKind.CHRONICLER && (step == StoryStep.MARGIN || step == StoryStep.THE_CHAIR) ? "gate" : "idle";
    }

    /** The king has something to say about the oath the first time, before he speaks of quests. Returns whether he does. */
    public static boolean audience(ServerPlayer player, Mob king) {
        var state = state(player);
        if (!ready(player) || !King.serves(player, king)) return false;
        if (state.active() && state.step() == StoryStep.THE_KING) {
            tell(player, king, Sides.evil(player) ? FigureKind.DARK_KING : FigureKind.KING, Sides.evil(player) ? "dark_king" : "king");
            return true;
        }
        long day = player.server.overworld().getDayTime() / 24_000;
        if (state.ending().isEmpty() || StoryThings.kept(player).getLong(GREETED) > day) return false;
        StoryThings.kept(player).putLong(GREETED, day + 1);
        state.ending().ifPresent(ending -> player.displayClientMessage(Component.translatable("story.medievalrpg.king.after." + ending.getSerializedName()
                + (Sides.evil(player) ? ".evil" : ""), king.getDisplayName()).withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC), false));
        return false;
    }

    /** The player has heard {@code scene} to the end; {@code picks} are the answers given on the way. */
    public static void finish(ServerPlayer player, int entity, String scene, List<Integer> picks) {
        var telling = TELLING.get(player.getUUID());
        if (telling == null || telling.entity() != entity || !telling.scene().equals(scene)) return;
        TELLING.remove(player.getUUID());
        if (!(player.level().getEntity(entity) instanceof Mob speaker) || speaker.distanceToSqr(player) > 18 * 18) return;
        var state = state(player);
        int last = picks.isEmpty() ? -1 : picks.getLast();
        if (speaker instanceof Figure figure) {
            if (figure.kind().echo()) {
                if (!scene.equals(figure.kind().id())) return;
                change(player, state.withHeard(figure.kind().guild));
                FOLLOWED.add(player.getUUID());
                settle(player);
                return;
            }
            switch (scene) {
                case "the_name", "again" -> {
                    if (state.step() == StoryStep.THE_NAME) tell(player, figure, figure.kind(), last == HER_NAME ? "named" : "again");
                    return;
                }
                case "named" -> {
                    if (state.step() != StoryStep.THE_NAME) return;
                    complete(player);
                    if (last == YES) Margin.enter(player);
                    return;
                }
                case "gate" -> {
                    if (last == YES && (state.step() == StoryStep.MARGIN || state.step() == StoryStep.THE_CHAIR)) Margin.enter(player);
                    return;
                }
                case "leave" -> {
                    if (last == YES) Margin.leave(player);
                    return;
                }
                case "the_chair" -> {
                    if (state.step() != StoryStep.THE_CHAIR || picks.size() < 2) return;
                    if (last != YES) {
                        // Whoever wants to think it over may do so somewhere else.
                        tell(player, figure, figure.kind(), "leave");
                        return;
                    }
                    var ending = Ending.values()[Math.clamp(picks.get(picks.size() - 2), 0, 2)];
                    change(player, state.withEnding(ending));
                    complete(player);
                    tell(player, figure, figure.kind(), "ending_" + ending.getSerializedName());
                    return;
                }
                default -> {}
            }
            if (scene.startsWith("ending_")) Margin.leave(player);
            else if (scene.equals("epilogue_" + state.ending().map(Ending::getSerializedName).orElse("")) && state.step() == StoryStep.EPILOGUE) complete(player);
            else if (state.step().goal == StoryStep.Goal.TALK && scene.equals(state.step().getSerializedName()) && figure.kind() == state.step().figure) {
                complete(player);
                if (figure.kind() == FigureKind.CORRECTOR && !wants(player, FigureKind.CORRECTOR)) figure.vanish();
            }
        } else if (scene.equals("margin_meet")) Margin.wake(speaker);
        else if (state.step() == StoryStep.THE_KING && King.serves(player, speaker)) {
            complete(player);
            RoyalQuests.open(player, speaker);
        }
    }

    /** The Corrector, still in his chair, speaks to whoever has come for him. */
    static void meet(ServerPlayer player, Mob corrector) {
        tell(player, corrector, FigureKind.CORRECTOR, "margin_meet");
    }

    // ---- the journal

    public static void act(ServerPlayer player, int action) {
        if (!ready(player)) return;
        var state = state(player);
        switch (action) {
            case StoryPackets.CALL -> call(player);
            case StoryPackets.HIDE -> {
                change(player, state.withHidden(true));
                TELLING.remove(player.getUUID());
            }
            case StoryPackets.SHOW -> {
                change(player, state.withHidden(false));
                settle(player);
            }
            // Whoever already knows what a step teaches may pass over it, for nothing.
            case StoryPackets.SKIP -> {
                if (!state.active() || state.step().goal != StoryStep.Goal.FIRST) return;
                change(player, state.at(state.step().next()));
                while (satisfied(player, state(player))) reward(player);
                announce(player, state.step());
            }
            default -> {}
        }
    }

    /** The one who guides, or whoever the step waits for, comes to where the player is. */
    private static void call(ServerPlayer player) {
        var state = state(player);
        var level = player.serverLevel();
        if (state.hidden() || Margin.in(level)) return;
        long now = level.getGameTime();
        if (now - CALLED.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2) < CALL_REST) {
            player.displayClientMessage(Component.translatable("story.medievalrpg.call.soon"), true);
            return;
        }
        var kind = state.step().figure == FigureKind.CORRECTOR ? FigureKind.CORRECTOR : guide(state);
        var spot = spot(level, player, player.blockPosition(), 2.5, 7, player.getRandom());
        if (spot == null) {
            player.displayClientMessage(Component.translatable("story.medievalrpg.call.no_room"), true);
            return;
        }
        CALLED.put(player.getUUID(), now);
        // She is in no two places at once, unless somebody else is with her.
        for (var there : near(level, player.position(), kind, 24)) if (others(level, there, player).isEmpty()) there.vanish();
        appear(level, kind, spot, player);
    }

    private static List<ServerPlayer> others(ServerLevel level, Figure figure, ServerPlayer but) {
        return level.getPlayers(other -> other != but && other.distanceToSqr(figure) < 16 * 16 && wants(other, figure.kind()));
    }

    // ---- who comes, and where

    static List<Figure> near(ServerLevel level, Vec3 at, FigureKind kind, double reach) {
        return level.getEntitiesOfClass(Figure.class, new AABB(at, at).inflate(reach), figure -> figure.isAlive() && figure.kind() == kind);
    }

    static Figure appear(ServerLevel level, FigureKind kind, Vec3 at, @Nullable ServerPlayer facing) {
        var figure = StoryThings.figure().create(level);
        if (figure == null) return null;
        figure.become(kind);
        float yaw = facing == null ? 180 : (float) Math.toDegrees(Math.atan2(facing.getZ() - at.z, facing.getX() - at.x)) - 90;
        figure.moveTo(at.x, at.y, at.z, yaw, 0);
        figure.yBodyRot = yaw;
        figure.setYHeadRot(yaw);
        level.addFreshEntity(figure);
        Figure.puff(level, figure);
        return figure;
    }

    /** Somewhere to stand between {@code least} and {@code most} blocks from {@code from}, in sight of {@code player} if it can be; or null. */
    @Nullable
    static Vec3 spot(ServerLevel level, @Nullable ServerPlayer player, BlockPos from, double least, double most, RandomSource random) {
        Vec3 hidden = null;
        for (int tries = 0; tries < 80; tries++) {
            double angle = random.nextDouble() * Math.PI * 2, far = least + random.nextDouble() * (most - least);
            int x = (int) Math.floor(from.getX() + 0.5 + Math.cos(angle) * far), z = (int) Math.floor(from.getZ() + 0.5 + Math.sin(angle) * far);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            for (int y = from.getY() + 3; y >= from.getY() - 5; y--) {
                var pos = new BlockPos(x, y, z);
                if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP) || !level.getFluidState(pos).isEmpty()
                        || !level.noCollision(new AABB(x + 0.1, y, z + 0.1, x + 0.9, y + 2.4, z + 0.9))) continue;
                var at = Vec3.atBottomCenterOf(pos);
                if (player == null || level.clip(new ClipContext(player.getEyePosition(), at.add(0, 1.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) return at;
                if (hidden == null) hidden = at;
                break;
            }
        }
        return hidden;
    }

    /** The village {@code player} is in, if it would open its doors to them. */
    @Nullable
    private static Settlement village(ServerPlayer player) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) return null;
        return Settlements.get(level).containing(player.blockPosition()).filter(village -> village.side() == Sides.of(player) && !Conquest.fallen(level, village.center)).orElse(null);
    }

    /** Whether there is a village within a stone's throw. */
    private static boolean byVillage(ServerPlayer player) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) return false;
        var pos = player.blockPosition();
        return Settlements.get(level).all().stream().anyMatch(village -> {
            int reach = village.radius() + VILLAGE_MARGIN;
            return Math.abs(village.center.getX() - pos.getX()) < reach && Math.abs(village.center.getZ() - pos.getZ()) < reach;
        });
    }

    private static void bring(ServerPlayer player, StoryState state) {
        var level = player.serverLevel();
        var village = village(player);
        var guide = guide(state);
        if (village != null && near(level, player.position(), guide, 48).isEmpty()) {
            // On the streets, where she would walk, and not right under one's nose.
            var from = village.patrol().stream().filter(pos -> pos.distSqr(player.blockPosition()) > 5 * 5 && pos.distSqr(player.blockPosition()) < 26 * 26)
                    .min(Comparator.comparingDouble(pos -> pos.distSqr(player.blockPosition()))).orElse(player.blockPosition());
            var spot = spot(level, null, from, 0, from.equals(player.blockPosition()) ? 10 : 3, player.getRandom());
            if (spot != null) appear(level, guide, spot, player);
        }
        boolean calm = player.onGround() && player.getLastHurtByMob() == null && player.tickCount - player.getLastHurtByMobTimestamp() > 60;
        if (state.step().goal == StoryStep.Goal.TALK && state.step().figure == FigureKind.CORRECTOR && calm && GuildHalls.at(level, player.blockPosition()) == null && near(level, player.position(), FigureKind.CORRECTOR, 40).isEmpty()) {
            var spot = spot(level, player, player.blockPosition(), 4, 8, player.getRandom());
            if (spot != null) appear(level, FigureKind.CORRECTOR, spot, player);
        }
        if (!state.beaten().isEmpty() && GuildHalls.at(level, player.blockPosition()) instanceof GuildHalls.Guild guild && echoes(state, guild)
                && near(level, player.position(), FigureKind.echo(guild), 40).isEmpty() && calm) {
            var spot = spot(level, player, player.blockPosition(), 3, 7, player.getRandom());
            if (spot != null) appear(level, FigureKind.echo(guild), spot, player);
        }
        boolean hunted = state.step().goal == StoryStep.Goal.BLOTS;
        if ((hunted || FOLLOWED.contains(player.getUUID())) && calm && !player.isCreative() && !byVillage(player) && GuildHalls.at(level, player.blockPosition()) == null
                && level.getDifficulty() != Difficulty.PEACEFUL && level.getEntitiesOfClass(Blot.class, player.getBoundingBox().inflate(40)).isEmpty()) {
            if (ambush(player, hunted ? StoryStep.BLOTS - state.progress() : StoryStep.BLOTS + 1) > 0) FOLLOWED.remove(player.getUUID());
        }
    }

    /** The ink comes out of the book and stands up. Returns how many of them there are. */
    static int ambush(ServerPlayer player, int count) {
        var level = player.serverLevel();
        int came = 0;
        for (int k = 0; k < count; k++) {
            var spot = spot(level, player, player.blockPosition(), 6, 12, player.getRandom());
            var blot = spot == null ? null : StoryThings.blot().create(level);
            if (blot == null) continue;
            blot.match(ProgressionService.level(player));
            blot.moveTo(spot.x, spot.y, spot.z, player.getRandom().nextFloat() * 360, 0);
            blot.setTarget(player);
            level.addFreshEntity(blot);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SQUID_INK, spot.x, spot.y + 0.3, spot.z, 40, 0.4, 0.4, 0.4, 0.05);
            came++;
        }
        if (came == 0) return 0;
        level.playSound(null, player.blockPosition(), SoundEvents.SQUID_SQUIRT, SoundSource.HOSTILE, 2, 0.5F);
        player.displayClientMessage(Component.translatable("story.medievalrpg.ambush").withStyle(net.minecraft.ChatFormatting.DARK_RED), true);
        return came;
    }

    // ---- where to go

    /** Where the present step goes on, as far as it is known now. */
    private static Optional<BlockPos> target(ServerPlayer player, StoryState state) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) return Optional.empty();
        var pos = player.blockPosition();
        var step = state.step();
        var speaker = speaker(state);
        if (step == StoryStep.MARGIN || step == StoryStep.THE_CHAIR) speaker = FigureKind.CHRONICLER;
        if (speaker != null) {
            var figure = near(level, player.position(), speaker, 64).stream().min(Comparator.comparingDouble(player::distanceToSqr));
            if (figure.isPresent()) return Optional.of(figure.get().blockPosition());
        }
        return switch (step.goal) {
            case TALK, CORRECTOR, CHOICE -> speaker == FigureKind.CORRECTOR && step != StoryStep.EPILOGUE || village(player) != null ? Optional.empty() : nearest(player, false).map(village -> village.center);
            case FIRST -> nearest(player, false).map(village -> step.lesson == FirstStep.GUILD || step.lesson == FirstStep.SKILL ? landmark(village, "guild", pos) : village.center)
                    .filter(at -> village(player) == null || step.lesson == FirstStep.GUILD || step.lesson == FirstStep.SKILL);
            case CAPTAIN -> Sides.evil(player) ? nearest(player, true).map(village -> village.center) : search(player, "fort", then -> Foes.fort(player, then));
            case HALL, FOUNDER, ECHO -> hall(player, GuildHalls.Guild.ADVENTURERS);
            case ECHOES -> OTHERS.stream().filter(guild -> !state.heard().contains(guild)).flatMap(guild -> hall(player, guild).stream()).min(Comparator.comparingDouble(pos::distSqr));
            case PASS, KING -> Settlements.get(level).capital(Sides.of(player)).map(capital -> capital.center);
            default -> Optional.empty();
        };
    }

    private static BlockPos landmark(Settlement village, String role, BlockPos from) {
        return village.landmarks().stream().filter(landmark -> landmark.role().equals(role)).map(landmark -> landmark.pos()).min(Comparator.comparingDouble(from::distSqr)).orElse(village.center);
    }

    /** The nearest village of the player's side, or of the other one. */
    private static Optional<Settlement> nearest(ServerPlayer player, boolean enemy) {
        var level = player.serverLevel();
        var pos = player.blockPosition();
        return Settlements.get(level).all().stream().filter(village -> village.side() == Sides.of(player) != enemy && !(enemy && village.great()) && !Conquest.fallen(level, village.center))
                .min(Comparator.comparingDouble(village -> village.center.distSqr(pos)));
    }

    private static final Map<UUID, Map<GuildHalls.Guild, Course>> HALLS = new HashMap<>();

    private static Optional<BlockPos> hall(ServerPlayer player, GuildHalls.Guild guild) {
        var course = HALLS.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).computeIfAbsent(guild, key -> new Course());
        return search(player, course, then -> Foes.hall(player, guild, then));
    }

    private static Optional<BlockPos> search(ServerPlayer player, String what, java.util.function.Consumer<java.util.function.Consumer<Optional<BlockPos>>> how) {
        var course = COURSES.computeIfAbsent(player.getUUID(), id -> new Course());
        if (!course.what.equals(what)) {
            course.what = what;
            course.at = Long.MIN_VALUE;
            course.found = Optional.empty();
        }
        return search(player, course, how);
    }

    /** What was found last, looking again now and then when the player has gone far from where it was looked for. */
    private static Optional<BlockPos> search(ServerPlayer player, Course course, java.util.function.Consumer<java.util.function.Consumer<Optional<BlockPos>>> how) {
        long now = player.level().getGameTime();
        if (course.at == Long.MIN_VALUE || now - course.at > SEARCH_AGAIN && course.from.distSqr(player.blockPosition()) > 256 * 256) {
            course.at = now;
            course.from = player.blockPosition();
            how.accept(found -> course.found = found);
        }
        return course.found;
    }

    // ---- events

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || (player.tickCount + player.getId()) % EVERY != 0 || !ready(player)) return;
        if (Margin.in(player.level())) Margin.visit(player);
        var state = state(player);
        if (state.hidden()) {
            send(player, Optional.empty());
            return;
        }
        if (!state.told()) {
            change(player, state.withTold());
            StoryPackets.send(player, new StoryPackets.Turn(-1, state.step().ordinal()));
        }
        settle(player);
        if (Margin.in(player.level())) {
            send(player, Optional.empty());
            return;
        }
        bring(player, state(player));
        send(player, state(player).active() ? target(player, state(player)) : Optional.empty());
    }

    private static void send(ServerPlayer player, Optional<BlockPos> target) {
        var course = COURSES.computeIfAbsent(player.getUUID(), id -> new Course());
        if (target.equals(course.told)) return;
        course.told = target;
        StoryPackets.send(player, new StoryPackets.Target(target));
    }

    private static void forget(UUID player) {
        TELLING.remove(player);
        COURSES.remove(player);
        HALLS.remove(player);
        CALLED.remove(player);
        FOLLOWED.remove(player);
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        forget(event.getEntity().getUUID());
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity().getUUID());
    }

    public static void onStopped(ServerStoppedEvent event) {
        TELLING.clear();
        COURSES.clear();
        HALLS.clear();
        CALLED.clear();
        FOLLOWED.clear();
    }

    // ---- for operators

    /** Takes {@code player} to {@code step}, as if everything before it had happened. */
    public static void jump(ServerPlayer player, StoryStep step, Ending ending) {
        var state = StoryState.EMPTY.withTold().at(step);
        if (StoryStep.CHAMPION.before(step)) state = state.withBeaten(GuildHalls.Guild.ADVENTURERS);
        if (StoryStep.FIRST_ECHO.before(step)) state = state.withHeard(GuildHalls.Guild.ADVENTURERS);
        if (StoryStep.THREE.before(step)) for (var guild : OTHERS) state = state.withBeaten(guild).withHeard(guild);
        if (StoryStep.THE_CHAIR.before(step)) state = state.withEnding(ending);
        var from = state(player).step();
        change(player, state.withBack(state(player).back()));
        announce(player, from);
    }

    static GlobalPos here(ServerPlayer player) {
        return GlobalPos.of(player.level().dimension(), player.blockPosition());
    }

    /** The highest place to stand at the column of {@code pos}, for coming back where the ground may have changed. */
    static BlockPos surface(ServerLevel level, BlockPos pos) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
    }
}
