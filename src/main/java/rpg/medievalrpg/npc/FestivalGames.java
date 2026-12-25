package rpg.medievalrpg.npc;

import com.mojang.math.Transformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.village.Settlement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What is played at a {@link Festival}. The shooting stand: balloons float over the square and burst with whatever one throws or
 * shoots. The race: a lap of the village through marks of light. The tournament: three fighters of the village, each harder than the
 * one before, and nobody dies. A better mark than one had that day gives the tokens it lacks.
 */
public final class FestivalGames {
    public enum Kind {
        TARGETS, RACE, TOURNAMENT;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** Whether {@code mark} beats {@code other}; a race is measured in ticks, and the others in points. */
        boolean better(int mark, int other) {
            return mark > 0 && (other == 0 || (this == RACE ? mark < other : mark > other));
        }
    }

    /** The marks of light of a race, and the opponents of a tournament. */
    static final int GATES = 6, ROUNDS = 3;
    static final int SHOOTING = 45 * 20;
    private static final int BALLOONS = 8, RACE_LASTS = 240 * 20, ROUND_LASTS = 90 * 20, PRIZE = 9;
    /** The least a lap measures: in a small village it goes round more than once. */
    private static final double LAP = 90;
    /** On what belongs to a game: entities and the balls one is lent. */
    private static final String OF_THE_GAME = "medievalrpg:festival";

    private static final Map<UUID, Game> GAMES = new HashMap<>();

    private FestivalGames() {}

    public static void register(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, FestivalGames::onIncomingDamage);
        game.addListener(EventPriority.LOWEST, FestivalGames::onDamage);
        game.addListener(FestivalGames::onJoin);
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> stop(event.getEntity().getUUID()));
        game.addListener((ServerStoppedEvent event) -> GAMES.clear());
    }

    /** What the best possible mark gives in the village's own favourite game or in another. */
    public static int prize(boolean loved) {
        return loved ? PRIZE * 2 : PRIZE;
    }

    // ---- to play

    /** Whether {@code player} is playing something. */
    public static boolean playing(ServerPlayer player) {
        return GAMES.containsKey(player.getUUID());
    }

    @Nullable
    static Game game(ServerPlayer player) {
        return GAMES.get(player.getUUID());
    }

    /** {@code player} begins a game in {@code village}, or the key of why not. */
    @Nullable
    static String begin(ServerPlayer player, Settlement village, Kind kind) {
        if (playing(player)) return "playing";
        var level = player.serverLevel();
        // Two would shoot at the same balloons, and the square is only so large.
        if (kind == Kind.TOURNAMENT && GAMES.values().stream().anyMatch(game -> game.kind == kind && game.village == village)) return "taken";
        var game = switch (kind) {
            case TARGETS -> new Shooting(level, village, player);
            case RACE -> new Race(level, village, player);
            case TOURNAMENT -> new Tournament(level, village, player);
        };
        GAMES.put(player.getUUID(), game);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1, 1.4F);
        player.displayClientMessage(Component.translatable("festival.medievalrpg.game." + kind.key() + ".start").withStyle(ChatFormatting.GOLD), false);
        return null;
    }

    static void tick(ServerLevel level) {
        for (var game : List.copyOf(GAMES.values())) {
            if (game.level != level) continue;
            boolean gone = !game.player.isAlive() || game.player.isRemoved() || game.player.level() != level || !Festival.on(level, game.village.center)
                    || Math.hypot(game.player.getX() - game.village.center.getX(), game.player.getZ() - game.village.center.getZ()) > game.village.radius() + 32;
            if (gone) {
                stop(game.player.getUUID());
                game.player.displayClientMessage(Component.translatable("festival.medievalrpg.left").withStyle(ChatFormatting.GRAY), false);
            } else if (game.turn()) {
                stop(game.player.getUUID());
                settle(game);
            }
        }
    }

    private static void stop(UUID player) {
        var game = GAMES.remove(player);
        if (game == null) return;
        game.bar.removeAllPlayers();
        game.clear();
    }

    /** The games of a village whose feast is over. */
    static void close(ServerLevel level, BlockPos village) {
        for (var game : List.copyOf(GAMES.values())) if (game.level == level && game.village.center.equals(village)) stop(game.player.getUUID());
    }

    /** The tokens a mark is worth before the custom of the village doubles them. */
    static int worth(Kind kind, int mark, int par) {
        if (mark <= 0) return 0;
        return switch (kind) {
            case TARGETS -> Math.min(PRIZE, mark / 3);
            case RACE -> mark <= par ? PRIZE : mark <= par * 1.35 ? 6 : 3;
            case TOURNAMENT -> Math.min(PRIZE, mark * 3);
        };
    }

    private static void settle(Game game) {
        var feast = Festival.feast(game.level, game.village.center);
        if (feast == null) return;
        var player = game.player;
        var custom = Festival.Custom.of(game.village);
        var kind = game.kind;
        int mark = game.mark(), had = feast.mark(player.getUUID(), kind), paid = feast.paid(player.getUUID(), kind);
        int tokens = worth(kind, mark, game.par()) * (custom.loved == kind ? 2 : 1);
        int best = feast.marks.values().stream().mapToInt(marks -> marks[kind.ordinal()]).filter(one -> one > 0).reduce(0, (a, b) -> kind.better(b, a) ? b : a);
        player.displayClientMessage(Component.translatable("festival.medievalrpg.game." + kind.key() + ".end", show(kind, mark)).withStyle(mark > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY), false);
        int n = Kind.values().length;
        if (kind.better(mark, had)) feast.marks.computeIfAbsent(player.getUUID(), id -> new int[n])[kind.ordinal()] = mark;
        if (tokens > paid) {
            feast.paid.computeIfAbsent(player.getUUID(), id -> new int[n])[kind.ordinal()] = tokens;
            var prize = new ItemStack(FestivalGoods.token(), tokens - paid);
            player.displayClientMessage(Component.translatable("festival.medievalrpg.tokens", tokens - paid).withStyle(ChatFormatting.GREEN), false);
            if (!player.getInventory().add(prize)) player.drop(prize, false);
            Milestones.grant(player, "festival");
        } else if (mark > 0) {
            player.displayClientMessage(Component.translatable("festival.medievalrpg.no_better").withStyle(ChatFormatting.GRAY), false);
        }
        if (kind.better(mark, best)) {
            for (var guest : Festival.guests(game.level, game.village)) {
                guest.displayClientMessage(Component.translatable("festival.medievalrpg.record", player.getDisplayName(), Component.translatable("festival.medievalrpg.game." + kind.key()), show(kind, mark))
                        .withStyle(ChatFormatting.AQUA), false);
            }
        }
        if (tokens >= PRIZE * 2 / 3) {
            player.playNotifySound(rpg.medievalrpg.sound.ModSounds.PRIZE.get(), SoundSource.PLAYERS, 1, 1);
            Festival.firework(game.level, custom, player.blockPosition());
        }
    }

    /** A mark as it is told: points, a time or fights won. */
    public static Component show(Kind kind, int mark) {
        if (mark <= 0) return Component.literal("-");
        return kind == Kind.RACE ? Component.literal("%d:%04.1f".formatted(mark / 1_200, mark % 1_200 / 20.0).replace(',', '.')) : Component.translatable("festival.medievalrpg.mark." + kind.key(), mark);
    }

    abstract static class Game {
        final ServerLevel level;
        final Settlement village;
        final ServerPlayer player;
        final Kind kind;
        final long start;
        final ServerBossEvent bar;

        Game(ServerLevel level, Settlement village, ServerPlayer player, Kind kind) {
            this.level = level;
            this.village = village;
            this.player = player;
            this.kind = kind;
            this.start = level.getGameTime();
            this.bar = new ServerBossEvent(Component.translatable("festival.medievalrpg.game." + kind.key()), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
            bar.addPlayer(player);
        }

        long age() {
            return level.getGameTime() - start;
        }

        /** One tick; true when it is over. */
        abstract boolean turn();

        abstract int mark();

        int par() {
            return 0;
        }

        abstract void clear();
    }

    // ---- the shooting stand

    static final class Shooting extends Game {
        static final class Balloon {
            Display.BlockDisplay body;
            boolean golden;
            double angle, far, high, speed;

            Vec3 at(Vec3 centre, long now) {
                double turn = angle + now * speed;
                return centre.add(Math.cos(turn) * far, high + Math.sin(now * 0.07 + angle * 3) * 0.7, Math.sin(turn) * far);
            }
        }

        final List<Balloon> balloons = new ArrayList<>();
        private final Vec3 centre;
        private int points;

        Shooting(ServerLevel level, Settlement village, ServerPlayer player) {
            super(level, village, player, Kind.TARGETS);
            centre = Vec3.atBottomCenterOf(village.square());
            lend();
        }

        private void lend() {
            if (count() >= 4) return;
            var balls = new ItemStack(Items.SNOWBALL, 16);
            balls.set(DataComponents.ITEM_NAME, Component.translatable("festival.medievalrpg.ball"));
            var tag = new CompoundTag();
            tag.putBoolean(OF_THE_GAME, true);
            balls.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            player.getInventory().add(balls);
        }

        private int count() {
            return player.getInventory().items.stream().filter(FestivalGames::lent).mapToInt(ItemStack::getCount).sum();
        }

        @Override
        boolean turn() {
            long now = level.getGameTime();
            if (age() >= SHOOTING) return true;
            if (now % 10 == 0) lend();
            while (balloons.size() < BALLOONS) balloons.add(fill(now));
            var shots = level.getEntitiesOfClass(Projectile.class, new AABB(village.square()).inflate(24, 20, 24), shot -> shot.getOwner() == player && shot.getDeltaMovement().lengthSqr() > 0.01);
            for (var balloon : List.copyOf(balloons)) {
                var at = balloon.at(centre, now);
                if (balloon.body.isRemoved()) {
                    balloons.remove(balloon);
                    continue;
                }
                balloon.body.setPos(at.x, at.y, at.z);
                for (var shot : shots) {
                    // The whole way of this tick, and not only where it is: an arrow goes three blocks in one.
                    var from = shot.position();
                    var hit = new AABB(at, at).inflate(0.75);
                    if (!hit.contains(from) && hit.clip(from, from.add(shot.getDeltaMovement())).isEmpty()) continue;
                    burst(balloon, at);
                    shot.discard();
                    break;
                }
            }
            bar.setProgress(Math.clamp(1 - age() / (float) SHOOTING, 0, 1));
            if (now % 5 == 0) bar.setName(Component.translatable("festival.medievalrpg.game.targets.bar", points, (SHOOTING - age()) / 20));
            return false;
        }

        private Balloon fill(long now) {
            var random = level.getRandom();
            var balloon = new Balloon();
            balloon.golden = random.nextInt(5) == 0;
            balloon.angle = random.nextDouble() * Math.PI * 2;
            balloon.far = 3.5 + random.nextDouble() * 5;
            balloon.high = 3 + random.nextDouble() * 4;
            balloon.speed = (random.nextBoolean() ? 1 : -1) * (balloon.golden ? 0.035 : 0.008 + random.nextDouble() * 0.014);
            var custom = Festival.Custom.of(village);
            var block = balloon.golden ? Blocks.GOLD_BLOCK.defaultBlockState() : net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation
                    .withDefaultNamespace((random.nextBoolean() ? custom.first : custom.second).getName() + "_wool")).defaultBlockState();
            var body = EntityType.BLOCK_DISPLAY.create(level);
            var tag = body.saveWithoutId(new CompoundTag());
            tag.put("block_state", NbtUtils.writeBlockState(block));
            Transformation.EXTENDED_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, new Transformation(new Vector3f(-0.35F, -0.35F, -0.35F), new Quaternionf(), new Vector3f(0.7F, 0.8F, 0.7F), new Quaternionf()))
                    .ifSuccess(shape -> tag.put("transformation", shape));
            tag.putInt("teleport_duration", 2);
            body.load(tag);
            body.getPersistentData().putBoolean(OF_THE_GAME, true);
            var at = balloon.at(centre, now);
            body.setPos(at.x, at.y, at.z);
            level.addFreshEntity(body);
            balloon.body = body;
            return balloon;
        }

        private void burst(Balloon balloon, Vec3 at) {
            points += balloon.golden ? 3 : 1;
            balloon.body.discard();
            balloons.remove(balloon);
            level.sendParticles(balloon.golden ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.FIREWORK, at.x, at.y, at.z, 14, 0.2, 0.2, 0.2, 0.12);
            level.playSound(null, BlockPos.containing(at), rpg.medievalrpg.sound.ModSounds.POP.get(), SoundSource.PLAYERS, 1.5F, balloon.golden ? 1.3F : 1);
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, balloon.golden ? 1.8F : 1.2F);
        }

        @Override
        int mark() {
            return points;
        }

        @Override
        void clear() {
            for (var balloon : balloons) balloon.body.discard();
            player.getInventory().clearOrCountMatchingItems(FestivalGames::lent, -1, player.inventoryMenu.getCraftSlots());
        }
    }

    private static boolean lent(ItemStack stack) {
        return stack.is(Items.SNOWBALL) && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(OF_THE_GAME);
    }

    // ---- the race

    static final class Race extends Game {
        final List<BlockPos> way;
        private final int par;
        private int next;
        private int time;

        Race(ServerLevel level, Settlement village, ServerPlayer player) {
            super(level, village, player, Kind.RACE);
            way = lap(level, village);
            double length = 0;
            var from = player.blockPosition();
            for (var gate : way) {
                length += Math.sqrt(from.distSqr(gate));
                from = gate;
            }
            // One runs 5.6 blocks a second, and between houses nothing goes straight.
            par = (int) (length / 5.6 * 1.3 * 20) + 40;
        }

        /** Around the village by the furthest of its paths in each direction, and back to the square; more than once if it is small. */
        static List<BlockPos> lap(ServerLevel level, Settlement village) {
            var centre = village.square();
            var gates = new ArrayList<BlockPos>();
            for (int k = 0; k < GATES; k++) {
                int sector = k;
                var gate = village.patrol().stream().filter(at -> sector(centre, at) == sector && Math.hypot(at.getX() - centre.getX(), at.getZ() - centre.getZ()) < 60)
                        .max(Comparator.comparingDouble(at -> at.distSqr(centre))).orElse(null);
                if (gate == null) {
                    double angle = (k + 0.5) * Math.PI * 2 / GATES;
                    for (double far = Math.min(24, village.radius() * 0.7); gate == null && far > 4; far -= 2) {
                        gate = Conquest.ground(level, centre.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)), 4);
                    }
                }
                if (gate != null) gates.add(gate);
            }
            var end = Conquest.ground(level, village.spawn(), 3);
            var lap = new ArrayList<BlockPos>();
            double length = 0;
            while (!gates.isEmpty() && length < LAP) {
                for (var gate : gates) {
                    if (!lap.isEmpty()) length += Math.sqrt(lap.getLast().distSqr(gate));
                    lap.add(gate);
                }
                if (gates.size() < 2) break;
            }
            lap.add(end == null ? village.spawn() : end);
            return lap;
        }

        private static int sector(BlockPos centre, BlockPos at) {
            double turn = Math.atan2(at.getZ() - centre.getZ(), at.getX() - centre.getX()) / (Math.PI * 2);
            return Math.floorMod((int) Math.floor(turn * GATES), GATES);
        }

        @Override
        boolean turn() {
            long age = age();
            if (age >= RACE_LASTS) return true;
            var gate = way.get(next);
            double x = gate.getX() + 0.5 - player.getX(), z = gate.getZ() + 0.5 - player.getZ(), far = Math.hypot(x, z);
            // On one's own feet.
            boolean cheats = player.isPassenger() || player.isFallFlying() || player.getAbilities().flying;
            if (far < 3 && Math.abs(gate.getY() - player.getY()) < 5 && !cheats) {
                next++;
                player.playNotifySound(rpg.medievalrpg.sound.ModSounds.GATE.get(), SoundSource.PLAYERS, 1, Math.min(1.6F, 0.8F + next * 0.07F));
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, gate.getX() + 0.5, gate.getY() + 1, gate.getZ() + 0.5, 20, 0.8, 0.8, 0.8, 0);
                if (next == way.size()) {
                    time = (int) age;
                    return true;
                }
                return false;
            }
            if (age % 4 == 0) {
                for (int h = 0; h < 14; h++) level.sendParticles(player, ParticleTypes.END_ROD, true, gate.getX() + 0.5, gate.getY() + h * 0.8, gate.getZ() + 0.5, 1, 0.05, 0.1, 0.05, 0);
                for (int k = 0; k < 10; k++) {
                    double angle = k * Math.PI / 5 + age * 0.05;
                    level.sendParticles(player, ParticleTypes.WAX_ON, true, gate.getX() + 0.5 + Math.cos(angle) * 2, gate.getY() + 0.3, gate.getZ() + 0.5 + Math.sin(angle) * 2, 1, 0, 0, 0, 0);
                }
                player.displayClientMessage(cheats ? Component.translatable("festival.medievalrpg.on_foot").withStyle(ChatFormatting.RED)
                        : Component.translatable("festival.medievalrpg.game.race.next", next + 1, way.size(), arrow(x, z), (int) far), true);
            }
            bar.setProgress(Math.clamp(next / (float) way.size(), 0, 1));
            if (age % 5 == 0) bar.setName(Component.translatable("festival.medievalrpg.game.race.bar", show(Kind.RACE, (int) Math.max(1, age)), show(Kind.RACE, par)));
            return false;
        }

        /** Which way to turn to see it. */
        private String arrow(double x, double z) {
            double turn = Math.toDegrees(Math.atan2(-x, z)) - player.getYRot();
            return List.of("⬆", "⬈", "➡", "⬊", "⬇", "⬋", "⬅", "⬉").get(Math.floorMod((int) Math.round(turn / 45), 8));
        }

        @Override
        int mark() {
            return time;
        }

        @Override
        int par() {
            return par;
        }

        @Override
        void clear() {}
    }

    // ---- the tournament

    static final class Tournament extends Game {
        private static final float[] MIGHT = {0.55F, 0.8F, 1.1F}, HEALTH = {24, 36, 54};
        @Nullable Villager rival;
        private int won, tries;
        private long next, since;
        private boolean beaten;

        Tournament(ServerLevel level, Settlement village, ServerPlayer player) {
            super(level, village, player, Kind.TOURNAMENT);
            next = level.getGameTime() + 60;
        }

        @Override
        boolean turn() {
            long now = level.getGameTime();
            if (beaten) return true;
            if (rival != null && (rival.isRemoved() || !rival.isAlive())) return true;
            if (rival == null) {
                if (now < next) return false;
                call();
                // No room for anybody to fight.
                return rival == null && ++tries > 60;
            }
            if (now - since > ROUND_LASTS) return true;
            // Whoever leaves the square gives in.
            if (Math.hypot(player.getX() - village.square().getX(), player.getZ() - village.square().getZ()) > 26) return true;
            if (now % 4 == 0) {
                if (now - since > 30) {
                    NpcGuards.defend(level, rival, GuardKit.of(rival), player);
                    GuardMarch.of(rival).settle(level, rival);
                } else {
                    rival.getLookControl().setLookAt(player);
                }
            }
            bar.setProgress(Math.clamp(rival.getHealth() / rival.getMaxHealth(), 0, 1));
            return false;
        }

        private void call() {
            var random = level.getRandom();
            double angle = random.nextDouble() * Math.PI * 2, far = Math.min(6, village.radius() - 2) - random.nextDouble() * 2;
            var at = Conquest.ground(level, village.square().offset((int) Math.round(Math.cos(angle) * far), 0, (int) Math.round(Math.sin(angle) * far)), 3);
            if (at == null) return;
            var one = Medievalrpg.villagers().createDefender(level, village.race);
            if (one == null) return;
            one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            if (!level.noCollision(one)) return;
            Siege.enlist(one, village.center, false);
            one.getPersistentData().putBoolean(OF_THE_GAME, true);
            one.getAttribute(Attributes.MAX_HEALTH).removeModifiers();
            one.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH[won]);
            one.setHealth(HEALTH[won]);
            one.setCustomNameVisible(true);
            if (!level.addFreshEntity(one)) return;
            rival = one;
            since = level.getGameTime();
            tries = 0;
            bar.setName(Component.translatable("festival.medievalrpg.game.tournament.bar", won + 1, ROUNDS, one.getDisplayName()));
            level.sendParticles(ParticleTypes.FIREWORK, one.getX(), one.getY() + 1, one.getZ(), 30, 0.4, 0.8, 0.4, 0.1);
            level.playSound(null, at, SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2, 1);
            player.displayClientMessage(Component.translatable("festival.medievalrpg.game.tournament.round", won + 1, one.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
        }

        private void win() {
            won++;
            player.heal(player.getMaxHealth() * 0.4F);
            level.playSound(null, player.blockPosition(), rpg.medievalrpg.sound.ModSounds.PRIZE.get(), SoundSource.PLAYERS, 1, 0.9F);
            clear();
            rival = null;
            next = level.getGameTime() + 80;
            beaten = won == ROUNDS;
        }

        @Override
        int mark() {
            return won;
        }

        @Override
        void clear() {
            if (rival == null) return;
            level.sendParticles(ParticleTypes.CLOUD, rival.getX(), rival.getY() + 1, rival.getZ(), 16, 0.3, 0.6, 0.3, 0.03);
            rival.discard();
        }
    }

    @Nullable
    private static Tournament of(net.minecraft.world.entity.Entity rival) {
        if (!(rival instanceof Villager) || !rival.getPersistentData().getBoolean(OF_THE_GAME)) return null;
        for (var game : GAMES.values()) if (game instanceof Tournament tournament && tournament.rival == rival) return tournament;
        return null;
    }

    /** Only the two who fight may hurt each other. */
    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var tournament = of(event.getEntity());
        if (tournament != null) {
            if (event.getSource().getEntity() != tournament.player && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
            return;
        }
        var fighter = event.getSource().getEntity() == null ? null : of(event.getSource().getEntity());
        if (fighter == null) return;
        if (event.getEntity() != fighter.player) event.setCanceled(true);
        else event.setAmount(event.getAmount() * Tournament.MIGHT[Math.min(fighter.won, ROUNDS - 1)]);
    }

    /** The last blow is not given: who would fall has lost. */
    private static void onDamage(LivingDamageEvent.Pre event) {
        var tournament = of(event.getEntity());
        if (tournament != null) {
            if (event.getNewDamage() < event.getEntity().getHealth() || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
            event.setNewDamage(0);
            tournament.win();
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !(GAMES.get(player.getUUID()) instanceof Tournament own) || event.getSource().getEntity() == null
                || event.getSource().getEntity() != own.rival || event.getNewDamage() < player.getHealth()) return;
        event.setNewDamage(0);
        player.setHealth(Math.max(player.getHealth(), 4));
        own.beaten = true;
    }

    /** What a game cut short left in the world. */
    private static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof Display && event.getEntity().getPersistentData().getBoolean(OF_THE_GAME)) event.setCanceled(true);
    }
}
