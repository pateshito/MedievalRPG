package rpg.medievalrpg.stronghold;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import rpg.medievalrpg.story.Blot;
import rpg.medievalrpg.story.StoryThings;

import java.util.function.Consumer;

/** How the Corrector fights: he crosses out, underlines, folds the page and, in the end, puts the full stop to it. */
final class CorrectorFight extends Fight {
    private static final ParticleOptions RED = new DustParticleOptions(new Vector3f(0.85F, 0.1F, 0.14F), 2.4F), INK = ParticleTypes.SQUID_INK;
    /** Those who are written on move worse. */
    private static final Consumer<LivingEntity> STAINS = victim -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));

    CorrectorFight(Lord lord) {
        super(lord);
        move("strike_out", 1, 72, 5, 0, 26, this::strikeOut);
        move("underline", 1, 62, 8, 0, 26, this::underline);
        move("footnotes", 1, 74, 9, 0, 28, this::footnotes);
        move("correction", 1, 26, 4, 0, 6, this::correction);
        move("fold", 2, 48, 11, 0, 26, this::fold);
        move("erase", 2, 34, 8, 0, 28, this::erase);
        move("full_stop", 3, 90, 17, 0, 30, this::fullStop);
    }

    /** A stroke of ink through the floor, {@code length} long from {@code at}. */
    private void stroke(ServerLevel level, Vec3 at, Vec3 way, double length, double half, double share) {
        for (double far = 0; far <= length; far += 0.5) {
            var point = at.add(way.scale(far));
            level.sendParticles(RED, point.x, point.y + 0.25, point.z, 3, half * 0.4, 0.1, half * 0.4, 0);
            if (far % 2 == 0) level.sendParticles(INK, point.x, point.y + 0.4, point.z, 2, half * 0.4, 0.2, half * 0.4, 0.02);
        }
        for (var victim : foes(level, at.add(way.scale(length / 2)), length / 2 + half, 3)) {
            var to = victim.position().subtract(at).multiply(1, 0, 1);
            double along = to.dot(way), aside = Math.abs(to.x * -way.z + to.z * way.x);
            if (along < -0.5 || along > length + 0.5 || aside > half + victim.getBbWidth() / 2 || !hit.add(victim.getUUID())) continue;
            if (harm(victim, share, 0.3, 0.25, at)) STAINS.accept(victim);
        }
    }

    /** Three crosses, each on where the enemy is by then. */
    private void strikeOut(ServerLevel level, LivingEntity target, int t) {
        int moment = t % 24;
        if (moment == 0) {
            spot = floor(target.position());
            way = new Vec3(1, 0, 0).yRot((float) (Math.PI / 4 + t / 24 * Math.PI / 4));
            hit.clear();
            lord.charge(true);
            sound(SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 2.4F, 0.7F);
        }
        for (int side = 0; side < 2; side++) {
            var path = side == 0 ? way : new Vec3(-way.z, 0, way.x);
            var start = spot.subtract(path.scale(9));
            if (moment < 18) lane(level, start, path, 18, 1.2);
            else if (moment == 18) stroke(level, start, path, 18, 1.2, 0.85);
        }
        if (moment != 18) return;
        lord.strike();
        sound(spot, SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.6F);
    }

    /** Every other line of the page, and then the others. */
    private void underline(ServerLevel level, LivingEntity target, int t) {
        if (t == 0) {
            sound(SoundEvents.BOOK_PAGE_TURN, 3, 0.5F);
            from = floor(target.position());
        }
        int part = t < 30 ? 0 : 1, moment = t - part * 30;
        if (moment == 0) {
            hit.clear();
            lord.charge(true);
        }
        var side = new Vec3(-way.z, 0, way.x);
        for (int k = -3; k <= 3; k++) {
            if (Math.floorMod(k, 2) != part) continue;
            var start = from.add(side.scale(k * 3.4)).subtract(way.scale(13));
            if (moment < 24) lane(level, start, way, 26, 1.6);
            else if (moment == 24) stroke(level, start, way, 26, 1.6, 0.9);
        }
        if (moment != 24) return;
        lord.strike();
        sound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.4F, 0.5F);
    }

    /** Ink that drips from above and stays on the paper. */
    private void footnotes(ServerLevel level, LivingEntity target, int t) {
        if (t == 0) {
            sound(SoundEvents.SQUID_SQUIRT, 3, 0.5F);
            for (int k = 0; k < 11; k++) spots.add(k % 2 == 0 ? around(target.position(), 0, 3.5) : around(lord.position(), 3, 13));
        }
        rain(level, t, 4, 28, 2.4, INK, at -> {
            burst(level, at, 2.4, 0.75, 0.2, 0.2, INK, STAINS);
            sound(at, SoundEvents.SLIME_BLOCK_BREAK, 2, 0.6F);
            leave(at, 1.9, 120, INK, STAINS);
        });
    }

    /** What he does to whoever comes too near. */
    private void correction(ServerLevel level, LivingEntity target, int t) {
        if (t < 16) fan(level, from, way, 6.5, 1.1);
        if (t != 16) return;
        lord.strike();
        sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.8F, 0.8F);
        for (double turn = -1.1; turn <= 1.1; turn += 0.12) {
            var end = from.add(way.yRot((float) turn).scale(5.4));
            level.sendParticles(RED, end.x, end.y + 1, end.z, 3, 0.2, 0.3, 0.2, 0);
        }
        for (var victim : foes(level, from, 6.5, 3)) {
            if (victim.position().subtract(from).multiply(1, 0, 1).normalize().dot(way) > Math.cos(1.1) && harm(victim, 0.95, 0.9, 0.3, from)) STAINS.accept(victim);
        }
    }

    /** Half of the page closes over the other: the one on the side of the red line. */
    private void fold(ServerLevel level, LivingEntity target, int t) {
        if (t == 0) {
            sound(SoundEvents.BOOK_PAGE_TURN, 4, 0.4F);
            // Whoever he goes after is on the side that closes.
            way = way.yRot((random.nextFloat() - 0.5F) * 1.2F);
        }
        var crease = new Vec3(-way.z, 0, way.x);
        if (t < 36) {
            lane(level, from.subtract(crease.scale(20)), crease, 40, 0.3);
            if (t % 3 == 0) for (int k = 0; k < 34; k++) {
                var at = from.add(way.scale(1 + random.nextDouble() * 18)).add(crease.scale((random.nextDouble() - 0.5) * 36));
                level.sendParticles(RED, at.x, at.y + 0.15 + t * 0.03, at.z, 1, 0, 0, 0, 0);
            }
        }
        if (t != 36) return;
        lord.strike();
        sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.5F);
        for (int k = 0; k < 160; k++) {
            var at = from.add(way.scale(random.nextDouble() * 19)).add(crease.scale((random.nextDouble() - 0.5) * 38));
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 1, 0.2, 0.1, 0.2, 0.02);
        }
        for (var victim : foes(level, from, 26, 6)) if (victim.position().subtract(from).dot(way) > 0.2) harm(victim, 1.15, 0.4, 0.5, from);
    }

    /** He rubs himself out and is written again behind his reader. */
    private void erase(ServerLevel level, LivingEntity target, int t) {
        if (t == 0) {
            sound(SoundEvents.SAND_BREAK, 2.4F, 0.6F);
            level.sendParticles(ParticleTypes.WHITE_ASH, lord.getX(), lord.getY() + 1, lord.getZ(), 90, 0.5, 1, 0.5, 0.05);
            lord.setInvisible(true);
        }
        if (t == 12) {
            var to = room(target.position().subtract(target.getForward().multiply(1, 0, 1).normalize().scale(2.6)), 0, 1.5);
            if (to != null) vanish(level, to, INK);
            lord.setInvisible(false);
            from = lord.position();
            way = target.position().subtract(from).multiply(1, 0, 1).normalize();
            sound(SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 2, 1.2F);
        }
        if (t > 12 && t < 27) lane(level, from, way, 9, 1.4);
        if (t != 27) return;
        lord.strike();
        stroke(level, from, way, 9, 1.4, 1);
        sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.8F, 0.7F);
    }

    /** Everything is crossed out but for a circle that somebody else writes. */
    private void fullStop(ServerLevel level, LivingEntity target, int t) {
        if (t == 0) {
            sound(rpg.medievalrpg.sound.ModSounds.WAIL.get(), 4, 0.6F);
            Vec3 light = null;
            // Neither under one's feet nor too far to run to.
            for (int tries = 0; tries < 20 && light == null; tries++) {
                var there = room(target.position(), 5, 9);
                if (there != null && flat(there, lord.position()) > 4 && flat(there, target.position()) < 11) light = there;
            }
            spot = light == null ? floor(target.position()) : light;
            for (var player : level.getEntitiesOfClass(ServerPlayer.class, lord.getBoundingBox().inflate(40))) {
                player.displayClientMessage(Component.translatable("entity.medievalrpg.corrector.full_stop").withStyle(net.minecraft.ChatFormatting.AQUA), true);
            }
        }
        if (t < 76) {
            ring(level, ParticleTypes.END_ROD, spot, 3.4);
            if (t % 2 == 0) level.sendParticles(ParticleTypes.END_ROD, spot.x, spot.y + 2.5, spot.z, 3, 0.1, 2, 0.1, 0);
            circle(level, from, 3 + t * 0.28, 0);
            if (t % 12 == 0) sound(SoundEvents.NOTE_BLOCK_BASS.value(), 3, 0.6F + t / 100F);
        }
        if (t != 76) return;
        lord.strike();
        sound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.4F);
        for (int k = 0; k < 420; k++) {
            var at = from.add((random.nextDouble() - 0.5) * 46, 0, (random.nextDouble() - 0.5) * 46);
            if (flat(at, spot) > 3.6) level.sendParticles(k % 3 == 0 ? RED : INK, at.x, at.y + 0.3, at.z, 1, 0.2, 0.4, 0.2, 0.02);
        }
        for (var victim : foes(level, from, 34, 12)) if (flat(victim.position(), spot) > 3.7) harm(victim, 1.9, 0.6, 0.5, from);
    }

    /** Those he crossed out come to him when he turns the page. */
    @Override
    protected void shift(ServerLevel level, int phase) {
        sound(SoundEvents.BOOK_PAGE_TURN, 4, 0.5F);
        for (int k = 0; k < phase; k++) {
            var at = room(lord.position(), 4, 9);
            var blot = at == null ? null : StoryThings.blot().create(level);
            if (blot == null) continue;
            blot.moveTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
            blot.match(8);
            blot.follow(lord);
            blot.setTarget(lord.getTarget());
            level.addFreshEntity(blot);
            level.sendParticles(INK, at.x, at.y + 0.3, at.z, 40, 0.4, 0.4, 0.4, 0.05);
        }
    }
}
