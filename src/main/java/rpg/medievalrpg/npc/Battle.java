package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.stronghold.Strongholds;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * An army in a village with players in it. It comes in {@link #WAVES} waves, all from the same side, and makes for the
 * square: while more attackers than defenders stand there the village loses heart, and at nothing it is taken. It is saved
 * when the last wave is beaten. Guards count as defenders, and a player as three of them, on either side.
 */
final class Battle {
    enum Outcome { FIGHTING, TAKEN, SAVED, ABANDONED }

    static final int WAVES = 3;
    /** On the soldiers of an army of the Legion. */
    private static final String TROOP = "medievalrpg:troop";
    private static final int BREATH = 100, WAVE_LASTS = 1_800, HIDDEN = 1_200, ABANDONED = 1_200, STUCK = 120;
    private static final double SQUARE = 14, HEART = 1 / 900.0, RECOVERS = 1 / 300.0;

    final Settlement village;
    /** Where they fight for it. */
    private final BlockPos middle;
    private final int waves;
    private final double strength;
    private final boolean pirates;
    /** Who attacks. */
    final Side side;
    private final ServerBossEvent bar;
    private final List<Mob> troops = new ArrayList<>();
    private final Faction faction;
    /** From where they come. */
    private final double angle;
    /** Where each has stood, and since when. */
    private record Halt(Vec3 at, long since) {}

    private final Map<Mob, Halt> halts = new WeakHashMap<>();
    private int wave = -1;
    private long next, since, alone;
    private double heart = 1;

    Battle(ServerLevel level, Settlement village, Side side) {
        this(level, village, side, WAVES, 1, false);
    }

    /** One of {@code waves}, each of so many men as {@code strength} times the usual, or of pirates. */
    Battle(ServerLevel level, Settlement village, Side side, int waves, double strength, boolean pirates) {
        this.village = village;
        this.waves = waves;
        this.strength = strength;
        this.pirates = pirates;
        this.middle = village.owned() && village.square().equals(village.center) ? village.spawn() : village.square();
        this.side = side;
        this.faction = Faction.values()[level.getRandom().nextInt(Faction.values().length)];
        this.angle = level.getRandom().nextDouble() * Math.PI * 2;
        this.next = level.getGameTime() + BREATH;
        this.alone = level.getGameTime();
        this.bar = new ServerBossEvent(title(level), side == Side.EVIL ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
    }

    private Component title(ServerLevel level) {
        return Component.translatable("war.medievalrpg.bar", VillageWelcome.name(level, village.nameKey()), Math.max(1, wave + 1), waves);
    }

    static boolean troop(Mob mob) {
        return mob.getPersistentData().getBoolean(TROOP);
    }

    /** Who has sworn to go over to the Legion already fights for it. */
    static Side allegiance(ServerPlayer player) {
        return Siege.attacker(player) ? Side.EVIL : Side.GOOD;
    }

    private static boolean near(ServerPlayer player, Settlement village) {
        return player.level().dimension() == Level.OVERWORLD && player.isAlive() && !player.isSpectator()
                && Math.hypot(player.getX() - village.center.getX(), player.getZ() - village.center.getZ()) <= village.radius() + 32;
    }

    static boolean anybody(ServerLevel level, Settlement village) {
        return level.players().stream().anyMatch(player -> near(player, village));
    }

    boolean around(ServerPlayer player) {
        return near(player, village);
    }

    List<ServerPlayer> near(ServerLevel level) {
        return level.players().stream().filter(player -> near(player, village)).toList();
    }

    /** One of those who are attacking, or null. */
    @org.jetbrains.annotations.Nullable
    Mob soldier(net.minecraft.util.RandomSource random) {
        return troops.isEmpty() ? null : troops.get(random.nextInt(troops.size()));
    }

    /** Whether {@code player} stands with those who attack; pirates are with nobody. */
    private boolean attacks(ServerPlayer player) {
        return !pirates && allegiance(player) == side;
    }

    Outcome turn(ServerLevel level) {
        long now = level.getGameTime();
        var players = near(level);
        for (var player : List.copyOf(bar.getPlayers())) if (!players.contains(player)) bar.removePlayer(player);
        for (var player : players) bar.addPlayer(player);
        if (!players.isEmpty()) alone = now;
        else return now - alone > ABANDONED ? Outcome.ABANDONED : Outcome.FIGHTING;
        boolean had = !troops.isEmpty();
        troops.removeIf(one -> !one.isAlive() || one.isRemoved());
        if (troops.isEmpty() && had) {
            if (wave == waves - 1) return Outcome.SAVED;
            next = now + BREATH;
        }
        if (wave < waves - 1 && (troops.isEmpty() ? now >= next : now - since > WAVE_LASTS)) muster(level, players);
        var foes = foes(level, players);
        for (var one : troops) {
            // Nobody has to look for the last one all over the village.
            if (now - since > HIDDEN) one.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
            if (one instanceof Villager guard) fight(level, guard, foes);
            else if (one.getTarget() == null && !inSquare(one)) one.getNavigation().moveTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5, 1);
            unstick(level, one, now);
        }
        if (side == Side.EVIL || village.owned()) {
            // The guards of the village hear it wherever they are.
            troops.stream().min(Comparator.comparingDouble(one -> one.distanceToSqr(middle.getCenter()))).ifPresent(one -> NpcGuards.alert(level, village.center, one));
        }
        int attackers = (int) troops.stream().filter(this::inSquare).count(), defenders = 0;
        for (var foe : foes) if (inSquare(foe)) defenders += foe instanceof ServerPlayer ? 3 : 1;
        // Those who attack count only beside their own army.
        if (attackers > 0) for (var player : players) if (attacks(player) && inSquare(player)) attackers += 3;
        if (attackers > defenders) heart -= (attackers - defenders) * HEART;
        else if (attackers == 0) heart = Math.min(1, heart + RECOVERS);
        bar.setProgress((float) Math.clamp(heart, 0, 1));
        return heart <= 0 ? Outcome.TAKEN : Outcome.FIGHTING;
    }

    /** Who gets nowhere among the houses, and has nobody in sight, turns up nearer to the square. */
    private void unstick(ServerLevel level, Mob one, long now) {
        var halt = halts.get(one);
        if (halt == null || one.position().distanceToSqr(halt.at()) > 4 || inSquare(one) || one.getTarget() != null && one.hasLineOfSight(one.getTarget())) {
            halts.put(one, new Halt(one.position(), now));
            return;
        }
        if (now - halt.since() < STUCK) return;
        double x = one.getX() - middle.getX(), z = one.getZ() - middle.getZ();
        for (double share = 0.75; share > 0.1; share -= 0.08) {
            var at = Siege.foothold(level, village, middle.offset((int) (x * share), 0, (int) (z * share)));
            if (at == null || !level.noCollision(one, one.getBoundingBox().move(at.getBottomCenter().subtract(one.position())))) continue;
            level.sendParticles(ParticleTypes.CLOUD, one.getX(), one.getY() + 1, one.getZ(), 10, 0.3, 0.6, 0.3, 0.02);
            one.stopRiding();
            one.getNavigation().stop();
            one.setTarget(null);
            one.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            break;
        }
        halts.put(one, new Halt(one.position(), now));
    }

    private boolean inSquare(LivingEntity one) {
        return Math.hypot(one.getX() - middle.getX(), one.getZ() - middle.getZ()) <= Math.min(SQUARE, village.radius()) && Math.abs(one.getY() - middle.getY()) < 16;
    }

    /** Everybody who stands against the army: the players of the other side and those who keep the village. */
    private List<LivingEntity> foes(ServerLevel level, List<ServerPlayer> players) {
        var foes = new ArrayList<LivingEntity>();
        for (var player : players) if (!attacks(player) && !player.isCreative()) foes.add(player);
        var area = new AABB(middle).inflate(village.radius() + 16, 32, village.radius() + 16);
        if (village.owned()) foes.addAll(level.getEntitiesOfClass(Villager.class, area, one -> one.isAlive() && NpcLaw.guard(one) && !Siege.defender(one) && !Townsfolk.resting(level, one.getUUID())));
        else if (side == Side.GOOD) foes.addAll(level.getEntitiesOfClass(Renegade.class, area, Renegade::isAlive));
        else foes.addAll(level.getEntitiesOfClass(Villager.class, area, one -> one.isAlive() && !one.isBaby() && NpcLaw.guard(one)));
        return foes;
    }

    private void fight(ServerLevel level, Villager guard, List<LivingEntity> foes) {
        var target = foes.stream().filter(foe -> foe.distanceToSqr(guard) < 24 * 24).min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
        if (target != null) NpcGuards.defend(level, guard, GuardKit.of(guard), target);
        else GuardMarch.of(guard).go(level, guard, middle, 4, 0.65, true);
        GuardMarch.of(guard).settle(level, guard);
    }

    private void muster(ServerLevel level, List<ServerPlayer> players) {
        boolean last = wave + 1 == waves - 1;
        long defending = players.stream().filter(player -> !attacks(player)).count();
        int count = (side == Side.EVIL ? 4 : GuardKit.of(village.race).garrison + 2) + wave + 1 + (int) Math.min(8, 2 * Math.max(0, defending - 1));
        int before = troops.size();
        count = Math.max(2, (int) Math.round(count * strength));
        for (int k = 0; k < count; k++) call(level, k, false);
        if (last) call(level, 0, true);
        next = level.getGameTime() + BREATH;
        // A wave of nobody is not a wave: it is called again.
        if (troops.size() == before) return;
        wave++;
        since = level.getGameTime();
        bar.setName(title(level));
        for (var player : players) {
            player.displayClientMessage(Component.translatable("war.medievalrpg." + (last ? "last_wave" : "wave"), wave + 1, waves).withStyle(attacks(player) ? ChatFormatting.GOLD : ChatFormatting.RED), false);
        }
        level.playSound(null, middle, rpg.medievalrpg.sound.ModSounds.horn(side == Side.EVIL), SoundSource.HOSTILE, 48, 1);
    }

    private void call(ServerLevel level, int number, boolean leader) {
        var random = level.getRandom();
        double edge = Math.min(village.radius(), 44);
        for (int tries = 0; tries < 40; tries++) {
            // Nearer and from further to the sides if there is no room where they should come from.
            double way = angle + (random.nextDouble() - 0.5) * (0.6 + tries * 0.1), far = edge * (1 - tries * 0.015) - random.nextDouble() * 3;
            var at = Siege.foothold(level, village, middle.offset((int) (Math.cos(way) * far), 0, (int) (Math.sin(way) * far)));
            // Where the world stands still nobody would ever march.
            if (at == null || !level.isPositionEntityTicking(at)) continue;
            if (pirates) {
                var pirate = rpg.medievalrpg.sea.Pirate.settle(level, at, leader, false);
                if (pirate == null) return;
                pirate.restrictTo(middle, 8);
                pirate.getPersistentData().putBoolean(TROOP, true);
                troops.add(pirate);
                return;
            }
            Mob one = side == Side.EVIL ? Strongholds.type(faction).create(level) : Medievalrpg.villagers().createDefender(level, village.owned() ? rpg.medievalrpg.village.Culture.HUMAN : village.race);
            if (one == null) return;
            one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            if (!level.noCollision(one)) continue;
            if (one instanceof Renegade soldier) {
                soldier.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
                soldier.takeUp(leader ? Faction.Role.CAPTAIN : number % 4 == 3 ? Faction.Role.ARCHER : number == 4 ? Faction.Role.SHAMAN : Faction.Role.SOLDIER);
                if (leader) soldier.nameAfter(random);
                soldier.station(middle, 8);
                soldier.getPersistentData().putBoolean(TROOP, true);
            } else {
                Siege.enlist((Villager) one, village.center, leader);
            }
            if (level.addFreshEntity(one)) troops.add(one);
            return;
        }
    }

    /** For whoever has to find out why a battle does not end. */
    @Override
    public String toString() {
        return "wave " + wave + ", heart " + heart + ", troops " + troops.stream().map(one -> one.getType().toShortString() + " " + one.getHealth() + " " + one.blockPosition().subtract(middle).toShortString() + " age " + one.tickCount).toList();
    }

    void end() {
        bar.removeAllPlayers();
        for (var one : troops) {
            if (!one.isAlive()) continue;
            ((ServerLevel) one.level()).sendParticles(ParticleTypes.CLOUD, one.getX(), one.getY() + 1, one.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
            one.discard();
        }
    }
}
