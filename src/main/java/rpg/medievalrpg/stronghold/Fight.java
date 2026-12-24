package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import rpg.medievalrpg.stronghold.Faction.Role;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * How a lord fights: a list of moves, more of them in each of the three phases, chosen by how far the enemy is. Every blow
 * is drawn on the floor before it falls, in the colour of the lord, so that whoever looks where they stand can leave.
 */
abstract class Fight {
    /** What a move does {@code tick} ticks after it began. */
    interface Step {
        void at(ServerLevel level, LivingEntity target, int tick);
    }

    /** {@code rest}: before it can be used again. {@code near} and {@code far}: where the enemy has to be. */
    private record Move(String id, int phase, int length, int rest, double near, double far, Step step) {}

    /** Something left on the floor that hurts whoever stands on it. */
    private record Hazard(Vec3 at, double reach, int until, ParticleOptions look, Consumer<LivingEntity> harm) {}

    protected final Lord lord;
    protected final RandomSource random;
    private final List<Move> moves = new ArrayList<>();
    private final int[] ready = new int[16];
    private final List<Hazard> hazards = new ArrayList<>();
    private final ParticleOptions mark;
    @Nullable
    private Move now, last;
    private int tick, pause = 40;
    /** What the present move aims at, worked out when it began. */
    protected Vec3 from = Vec3.ZERO, spot = Vec3.ZERO, way = Vec3.ZERO;
    protected final List<Vec3> spots = new ArrayList<>();
    /** Who the present move has hit, if it hits each only once. */
    protected final Set<UUID> hit = new HashSet<>();

    Fight(Lord lord) {
        this.lord = lord;
        random = lord.getRandom();
        int colour = lord.kind().colour;
        mark = new DustParticleOptions(new Vector3f((colour >> 16 & 0xFF) / 255F, (colour >> 8 & 0xFF) / 255F, (colour & 0xFF) / 255F), 1.8F);
    }

    protected final void move(String id, int phase, int length, int rest, double near, double far, Step step) {
        moves.add(new Move(id, phase, length, rest * 20, near, far, step));
    }

    /** The names of all the moves, for the tests. */
    List<String> moves() {
        return moves.stream().map(Move::id).toList();
    }

    boolean busy() {
        return now != null;
    }

    /** Leaves whatever it was doing. */
    void stop() {
        now = null;
        lord.setNoGravity(false);
        lord.setInvisible(false);
        lord.charge(false);
        pause = 30;
    }

    /** Begins {@code id} at once, wherever the enemy is. */
    boolean begin(String id, LivingEntity target) {
        for (var move : moves) if (move.id.equals(id)) {
            stop();
            begin(move, target);
            return true;
        }
        return false;
    }

    private void begin(Move move, LivingEntity target) {
        now = move;
        last = move;
        tick = 0;
        from = lord.position();
        spot = floor(target.position());
        way = target.position().subtract(from).multiply(1, 0, 1);
        way = way.lengthSqr() < 1.0E-4 ? lord.getForward().multiply(1, 0, 1).normalize() : way.normalize();
        spots.clear();
        hit.clear();
        lord.charge(true);
    }

    /** Once a tick while there is somebody to fight. */
    void tick(ServerLevel level, LivingEntity target, int phase) {
        for (int i = 0; i < moves.size(); i++) if (ready[i] > 0) ready[i]--;
        always(level, target, phase);
        if (now != null) {
            var move = now;
            hold(target);
            move.step.at(level, target, tick);
            if (now == move && ++tick >= move.length) {
                stop();
                ready[moves.indexOf(move)] = move.rest;
                pause = phase == 3 ? 14 : phase == 2 ? 24 : 36;
            }
            return;
        }
        if (--pause > 0) return;
        double far = Math.sqrt(lord.distanceToSqr(target));
        var able = new ArrayList<Move>();
        for (int i = 0; i < moves.size(); i++) {
            var move = moves.get(i);
            if (ready[i] == 0 && move.phase <= phase && far >= move.near && far <= move.far && lord.onGround()) able.add(move);
        }
        if (able.size() > 1) able.remove(last);
        if (able.isEmpty() || !lord.hasLineOfSight(target)) {
            pause = 5;
            return;
        }
        begin(able.get(random.nextInt(able.size())), target);
    }

    /** What stays on the floor keeps hurting, also between fights. */
    void smoulder(ServerLevel level) {
        hazards.removeIf(hazard -> lord.tickCount > hazard.until);
        if (lord.tickCount % 5 != 0) return;
        for (var hazard : hazards) {
            for (int k = 0; k < hazard.reach * 3; k++) {
                double angle = random.nextDouble() * Math.PI * 2, out = Math.sqrt(random.nextDouble()) * hazard.reach;
                level.sendParticles(hazard.look, hazard.at.x + Math.cos(angle) * out, hazard.at.y + 0.15, hazard.at.z + Math.sin(angle) * out, 1, 0.1, 0.05, 0.1, 0.01);
            }
            if (lord.tickCount % 10 == 0) for (var victim : foes(level, hazard.at, hazard.reach, 1.5)) hazard.harm.accept(victim);
        }
    }

    protected final void leave(Vec3 at, double reach, int ticks, ParticleOptions look, Consumer<LivingEntity> harm) {
        if (hazards.size() > 24) hazards.removeFirst();
        hazards.add(new Hazard(floor(at), reach, lord.tickCount + ticks, look, harm));
    }

    void clean() {
        hazards.clear();
        orbs.clear();
    }

    /** What the lord does besides the moves. */
    protected void always(ServerLevel level, LivingEntity target, int phase) {}

    /** The lord has just come to {@code phase}, 2 or 3. */
    protected void shift(ServerLevel level, int phase) {}

    /** What is left of a wound. */
    protected float wound(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return amount;
    }

    // ---- where things are

    /** The floor under or over {@code at}, no more than a few steps away. */
    protected final Vec3 floor(Vec3 at) {
        var ground = Renegade.ground((ServerLevel) lord.level(), at.x, at.y + 2.5, at.z, at.y - 6);
        return ground == null ? at : new Vec3(at.x, ground, at.z);
    }

    protected final Vec3 around(Vec3 at, double least, double most) {
        double angle = random.nextDouble() * Math.PI * 2, far = Mth.lerp(random.nextDouble(), least, most);
        return floor(at.add(Math.cos(angle) * far, 0, Math.sin(angle) * far));
    }

    /** Somewhere the lord fits, {@code least} to {@code most} blocks from {@code at} and in sight of it. */
    protected final @Nullable Vec3 room(Vec3 at, double least, double most) {
        for (int tries = 0; tries < 16; tries++) {
            var there = around(at, least, most);
            if (Math.abs(there.y - lord.getY()) < 5 && lord.within(there) && lord.level().noCollision(lord, lord.getDimensions(lord.getPose()).makeBoundingBox(there).deflate(0.05))) return there;
        }
        return null;
    }

    protected final List<LivingEntity> foes(ServerLevel level, Vec3 at, double reach, double high) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach + 1, high, reach + 1),
                victim -> lord.fights(victim) && flat(victim.position(), at) < reach + victim.getBbWidth() / 2);
    }

    protected static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    // ---- marks on the floor

    /** The edge of a round blow, and a second one that closes in on it: when they meet, it falls. */
    protected final void circle(ServerLevel level, Vec3 at, double reach, double done) {
        if (lord.tickCount % 2 != 0) return;
        ring(level, mark, at, reach);
        if (done > 0.1 && done < 0.95) ring(level, mark, at, reach * done);
    }

    protected final void ring(ServerLevel level, ParticleOptions look, Vec3 at, double reach) {
        int count = Math.max(8, (int) (reach * 7));
        for (int k = 0; k < count; k++) {
            double angle = (k + lord.tickCount % 4 / 4.0) * Math.PI * 2 / count;
            level.sendParticles(look, at.x + Math.cos(angle) * reach, at.y + 0.12, at.z + Math.sin(angle) * reach, 1, 0, 0, 0, 0);
        }
    }

    /** The two edges of a straight blow. */
    protected final void lane(ServerLevel level, Vec3 at, Vec3 way, double length, double half) {
        if (lord.tickCount % 2 != 0) return;
        var side = new Vec3(-way.z, 0, way.x).scale(half);
        for (double far = 0; far <= length; far += 0.7) {
            var along = at.add(way.scale(far));
            level.sendParticles(mark, along.x + side.x, along.y + 0.12, along.z + side.z, 1, 0, 0, 0, 0);
            level.sendParticles(mark, along.x - side.x, along.y + 0.12, along.z - side.z, 1, 0, 0, 0, 0);
        }
    }

    /** The edges of a blow that opens like a fan, {@code half} radians to each side. */
    protected final void fan(ServerLevel level, Vec3 at, Vec3 way, double length, double half) {
        if (lord.tickCount % 2 != 0) return;
        for (int side = -1; side <= 1; side += 2) {
            var edge = way.yRot((float) (half * side));
            for (double far = 1; far <= length; far += 0.7) level.sendParticles(mark, at.x + edge.x * far, at.y + 0.12, at.z + edge.z * far, 1, 0, 0, 0, 0);
        }
        for (double turn = -half; turn <= half; turn += 0.7 / length) {
            var end = way.yRot((float) turn).scale(length);
            level.sendParticles(mark, at.x + end.x, at.y + 0.12, at.z + end.z, 1, 0, 0, 0, 0);
        }
    }

    // ---- blows

    protected final boolean harm(LivingEntity victim, double share, double push, double up, Vec3 from) {
        if (!victim.hurt(lord.damageSources().mobAttack(lord), (float) (lord.strength() * share))) return false;
        if (push != 0 || up > 0) {
            var away = victim.position().subtract(from).multiply(1, 0, 1).normalize().scale(push);
            victim.push(away.x, up, away.z);
            victim.hurtMarked = true;
        }
        return true;
    }

    /** Hits all those in a circle. */
    protected final void burst(ServerLevel level, Vec3 at, double reach, double share, double push, double up, ParticleOptions look, Consumer<LivingEntity> more) {
        level.sendParticles(look, at.x, at.y + 0.3, at.z, (int) (reach * 22), reach / 2.2, 0.25, reach / 2.2, 0.15);
        for (var victim : foes(level, at, reach, 3)) if (harm(victim, share, push, up, at)) more.accept(victim);
    }

    protected static final Consumer<LivingEntity> NOTHING = victim -> {};

    protected final void sound(SoundEvent sound, float volume, float pitch) {
        lord.level().playSound(null, lord.getX(), lord.getY(), lord.getZ(), sound, lord.getSoundSource(), volume, pitch);
    }

    protected final void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
        lord.level().playSound(null, at.x, at.y, at.z, sound, lord.getSoundSource(), volume, pitch);
    }

    /** Draws all those in reach to {@code centre}. */
    protected final void pull(ServerLevel level, Vec3 centre, double reach, double much, ParticleOptions look) {
        for (var victim : foes(level, centre, reach, 6)) {
            var to = centre.subtract(victim.position()).multiply(1, 0, 1);
            if (to.length() < 2) continue;
            victim.push(to.normalize().x * much, 0, to.normalize().z * much);
            victim.hurtMarked = true;
        }
        for (int k = 0; k < 14; k++) {
            double angle = lord.tickCount * 0.25 + k * Math.PI / 7, far = reach * (1 - (lord.tickCount * 3 + k * 5) % 40 / 40.0);
            level.sendParticles(look, centre.x + Math.cos(angle) * far, centre.y + 0.2, centre.z + Math.sin(angle) * far, 2, 0.1, 0.05, 0.1, 0);
        }
    }

    // ---- moves that several of them share

    /** A blow around the lord after {@code warning} ticks. */
    protected final Step slam(double reach, int warning, double share, ParticleOptions look) {
        return (level, target, t) -> {
            if (t == 0) sound(rpg.medievalrpg.sound.ModSounds.ROAR.get(), 2, 0.7F);
            if (t < warning) circle(level, lord.position(), reach, t / (double) warning);
            else if (t == warning) {
                lord.strike();
                burst(level, lord.position(), reach, share, 0.9, 0.45, look, NOTHING);
                sound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.7F);
            }
        };
    }

    /** Falls on where the enemy was; the circle there tells how long is left. */
    protected final Step leap(double reach, int crouch, int flight, double share, ParticleOptions look, Consumer<Vec3> more) {
        return (level, target, t) -> {
            if (t == 0) sound(SoundEvents.RAVAGER_STEP, 2, 0.5F);
            if (t <= crouch) {
                spot = floor(target.position());
                if (!lord.within(spot)) spot = floor(lord.position().lerp(spot, 0.5));
            }
            circle(level, spot, reach, t / (double) (crouch + flight));
            if (t == crouch) {
                from = lord.position();
                sound(SoundEvents.GOAT_LONG_JUMP, 2, 0.5F);
                lord.setNoGravity(true);
            }
            if (t > crouch && t <= crouch + flight) {
                double done = (t - crouch) / (double) flight, high = Math.max(3, flat(from, spot) * 0.35);
                carry(from.lerp(spot, done).add(0, Math.sin(done * Math.PI) * high, 0));
            }
            if (t == crouch + flight) {
                lord.setNoGravity(false);
                lord.strike();
                burst(level, lord.position(), reach, share, 0.8, 0.5, look, NOTHING);
                sound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.7F);
                more.accept(lord.position());
            }
        };
    }

    /** Runs through whoever stands in the lane that was drawn. */
    protected final Step charge(double length, double half, int warning, int run, double share, Consumer<LivingEntity> more) {
        return (level, target, t) -> {
            if (t == 0) sound(rpg.medievalrpg.sound.ModSounds.ROAR.get(), 1.6F, 1.1F);
            if (t < warning) lane(level, from, way, length, half);
            else if (t < warning + run) {
                if (t == warning) lord.strike();
                rush(level, from.add(way.scale(length * (t - warning + 1) / run)), half, share, more);
            }
        };
    }

    /** One step of a run to {@code to}, which hits each only once. */
    protected final void rush(ServerLevel level, Vec3 to, double half, double share, Consumer<LivingEntity> more) {
        carry(new Vec3(to.x, lord.getY() - 0.1, to.z));
        level.sendParticles(ParticleTypes.CLOUD, lord.getX(), lord.getY() + 0.2, lord.getZ(), 4, 0.4, 0.1, 0.4, 0.02);
        for (var victim : foes(level, lord.position(), half + 0.6, 2.5)) if (hit.add(victim.getUUID()) && harm(victim, share, 0.9, 0.35, lord.position().subtract(way))) more.accept(victim);
    }

    /** A ring that runs over the floor from the lord: those who jump are not touched. */
    private void wave(ServerLevel level, Vec3 at, double reach, double share, ParticleOptions look, Set<UUID> hit, Consumer<LivingEntity> more) {
        ring(level, look, at, reach);
        for (var victim : foes(level, at, reach + 0.6, 1.2)) {
            if (flat(victim.position(), at) > reach - 0.8 && victim.getY() - at.y < 0.6 && victim.onGround() && hit.add(victim.getUUID()) && harm(victim, share, 0.5, 0.4, at)) more.accept(victim);
        }
    }

    /** {@code count} of those rings, one every {@code gap} ticks. */
    protected final Step waves(int warning, int count, int gap, int life, double speed, double share, ParticleOptions look, SoundEvent noise, Consumer<LivingEntity> more) {
        var touched = new ArrayList<Set<UUID>>();
        return (level, target, t) -> {
            if (t == 0) {
                touched.clear();
                for (int k = 0; k < count; k++) touched.add(new HashSet<>());
                sound(rpg.medievalrpg.sound.ModSounds.ROAR.get(), 2, 0.6F);
            }
            if (t < warning) circle(level, from, 2, t / (double) warning);
            for (int k = 0; k < count; k++) {
                int age = t - warning - k * gap;
                if (age == 0) {
                    lord.strike();
                    sound(noise, 1.8F, 0.7F);
                }
                if (age >= 0 && age < life) wave(level, from, 1 + age * speed, share, look, touched.get(k), more);
            }
        };
    }

    /** Things that fall from the sky on the {@link #spots}, one every {@code every} ticks. */
    protected final void rain(ServerLevel level, int t, int every, int warning, double reach, ParticleOptions trail, Consumer<Vec3> lands) {
        for (int k = 0; k < spots.size(); k++) {
            int age = t - k * every;
            if (age < 0 || age > warning) continue;
            var at = spots.get(k);
            circle(level, at, reach, age / (double) warning);
            double high = 14 * (1 - age / (double) warning);
            if (trail != null) level.sendParticles(trail, at.x + high * 0.3, at.y + high, at.z, 6, 0.25, 0.3, 0.25, 0.01);
            if (age == warning) lands.accept(at);
        }
    }

    /** A spell that flies after somebody, no faster than they can run around a pillar. */
    private static final class Orb {
        Vec3 at, going;
        int left = 90;
        final LivingEntity after;

        Orb(Vec3 at, Vec3 going, LivingEntity after) {
            this.at = at;
            this.going = going;
            this.after = after;
        }
    }

    private final List<Orb> orbs = new ArrayList<>();

    protected final void orb(Vec3 going, LivingEntity after) {
        orbs.add(new Orb(lord.getEyePosition().add(going.scale(0.8)), going.scale(0.34), after));
    }

    protected final void fly(ServerLevel level, ParticleOptions look, double share, Consumer<LivingEntity> more) {
        orbs.removeIf(orb -> {
            orb.going = orb.going.scale(0.93).add(orb.after.getBoundingBox().getCenter().subtract(orb.at).normalize().scale(0.026));
            orb.at = orb.at.add(orb.going);
            level.sendParticles(look, orb.at.x, orb.at.y, orb.at.z, 3, 0.08, 0.08, 0.08, 0.005);
            if (--orb.left <= 0 || !level.getBlockState(BlockPos.containing(orb.at)).getCollisionShape(level, BlockPos.containing(orb.at)).isEmpty()) return true;
            for (var victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(orb.at, orb.at).inflate(0.5), lord::fights)) {
                if (harm(victim, share, 0.2, 0, orb.at)) more.accept(victim);
                return true;
            }
            return false;
        });
    }

    /** Throws {@code item} so that it lands on {@code to} after {@code flight} ticks. */
    protected final void lob(ServerLevel level, Item item, Vec3 to, int flight, Consumer<Vec3> lands) {
        var ball = new Snowball(level, lord) {
            @Override
            protected void onHit(HitResult result) {
                if (level().isClientSide || isRemoved()) return;
                discard();
                lands.accept(result.getLocation());
            }

            @Override
            protected boolean canHitEntity(net.minecraft.world.entity.Entity other) {
                return !(other instanceof Renegade) && super.canHitEntity(other);
            }
        };
        ball.setItem(new ItemStack(item));
        var start = lord.getEyePosition();
        ball.setPos(start);
        double reach = 0, fall = 0, speed = 1, down = 0;
        for (int k = 0; k < flight; k++) {
            reach += speed;
            fall += down;
            speed *= 0.99;
            down = down * 0.99 + 0.03;
        }
        ball.setDeltaMovement((to.x - start.x) / reach, (to.y - start.y + fall) / reach, (to.z - start.z) / reach);
        level.addFreshEntity(ball);
    }

    /** Moves the lord to {@code to} as far as the walls let it. */
    protected final void carry(Vec3 to) {
        lord.move(MoverType.SELF, to.subtract(lord.position()));
        lord.setDeltaMovement(Vec3.ZERO);
        lord.fallDistance = 0;
    }

    protected final void vanish(ServerLevel level, Vec3 to, ParticleOptions look) {
        level.sendParticles(look, lord.getX(), lord.getY(0.5), lord.getZ(), 40, 0.5, 0.9, 0.5, 0.03);
        lord.teleportTo(to.x, to.y, to.z);
        level.sendParticles(look, to.x, to.y + 1, to.z, 40, 0.5, 0.9, 0.5, 0.03);
    }

    /** Those who come when called stay a minute and leave nothing behind. */
    protected final List<Renegade> call(ServerLevel level, Faction faction, Role role, int count) {
        var came = new ArrayList<Renegade>();
        int there = level.getEntitiesOfClass(Renegade.class, lord.getBoundingBox().inflate(32), Renegade::passing).size();
        for (int k = 0; k < Math.min(count, 10 - there); k++) for (int tries = 0; tries < 12; tries++) {
            var at = around(lord.position(), 4, 9);
            var type = Strongholds.type(faction);
            var pos = BlockPos.containing(at.x, at.y + 0.1, at.z);
            if (level.getBlockState(pos.below()).isAir() || !level.noCollision(type.getSpawnAABB(at.x, at.y + 0.05, at.z))) continue;
            var guard = type.create(level);
            if (guard == null) break;
            guard.moveTo(at.x, at.y + 0.05, at.z, random.nextFloat() * 360, 0);
            guard.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
            guard.takeUp(role);
            guard.pass(1200);
            guard.setTarget(lord.getTarget());
            level.addFreshEntity(guard);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 20, 0.4, 0.8, 0.4, 0.02);
            came.add(guard);
            break;
        }
        return came;
    }

    /** Keeps still and faces the enemy, unless a move carries it. */
    private void hold(LivingEntity target) {
        lord.getNavigation().stop();
        lord.setDeltaMovement(0, lord.isNoGravity() ? 0 : lord.getDeltaMovement().y, 0);
        lord.getLookControl().setLookAt(target, 30, 30);
    }

    protected final Predicate<Renegade> own() {
        return one -> one != lord && one.isAlive() && one.passing();
    }
}
