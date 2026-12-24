package rpg.medievalrpg.stronghold;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.stronghold.Faction.Role;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The way each lord fights. The numbers of a move are its phase, how long it lasts, its rest in seconds and where the enemy must be. */
final class Fights {
    private Fights() {}

    private static ParticleOptions dust(Block block) {
        return new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState());
    }

    private static Consumer<LivingEntity> with(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int strength) {
        return victim -> victim.addEffect(new MobEffectInstance(effect, ticks, strength));
    }

    private static final Consumer<LivingEntity> BURNS = victim -> victim.igniteForSeconds(4);

    // ---- the orc

    static final class Warlord extends Fight {
        Warlord(Lord lord) {
            super(lord);
            var stone = dust(Blocks.BLACKSTONE);
            move("slam", 1, 28, 6, 0, 6, slam(6, 22, 0.8, stone));
            move("leap", 1, 32, 8, 6, 22, leap(4.5, 14, 14, 0.9, stone, at -> {}));
            move("whirl", 2, 84, 11, 0, 10, this::whirl);
            move("fissures", 2, 30, 9, 4, 18, this::fissures);
            move("quake", 3, 74, 14, 0, 16, waves(20, 3, 14, 26, 0.62, 0.8, dust(Blocks.POLISHED_BLACKSTONE), SoundEvents.GENERIC_EXPLODE.value(), NOTHING));
        }

        /** Turns with his axe held out, and follows whoever runs away. */
        private void whirl(ServerLevel level, LivingEntity target, int t) {
            if (t < 18) {
                circle(level, lord.position(), 3.6, t / 18.0);
                return;
            }
            lord.setYRot(lord.getYRot() + 47);
            lord.setYBodyRot(lord.getYRot());
            lord.setYHeadRot(lord.getYRot());
            var to = target.position().subtract(lord.position()).multiply(1, 0, 1);
            if (to.length() > 1 && lord.within(lord.position().add(to.normalize()))) carry(lord.position().add(to.normalize().scale(0.2)).add(0, -0.1, 0));
            if (t % 3 == 0) level.sendParticles(ParticleTypes.SWEEP_ATTACK, lord.getX(), lord.getY(0.5), lord.getZ(), 3, 1.6, 0.2, 1.6, 0);
            circle(level, lord.position(), 3.6, 0);
            if (t % 9 == 0) {
                lord.strike();
                sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.6F);
                for (var victim : foes(level, lord.position(), 3.6, 2.5)) harm(victim, 0.45, 0.6, 0.15, lord.position());
            }
        }

        private void fissures(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.RAVAGER_ROAR, 2, 0.8F);
            for (int k = -1; k <= 1; k++) {
                var path = way.yRot(k * 0.55F);
                if (t < 24) lane(level, from, path, 16, 1);
                if (t != 24) continue;
                for (int far = 1; far <= 16; far++) {
                    var at = floor(from.add(path.scale(far)));
                    level.sendParticles(dust(Blocks.BLACKSTONE), at.x, at.y + 0.3, at.z, 14, 0.5, 0.4, 0.5, 0.2);
                    level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.2, at.z, 1, 0.3, 0, 0.3, 0);
                    for (var victim : foes(level, at, 1, 2)) if (hit.add(victim.getUUID())) harm(victim, 0.9, 0.3, 0.7, from);
                }
            }
            if (t == 24) {
                lord.strike();
                sound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.6F);
            }
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            sound(SoundEvents.RAID_HORN.value(), 6, 0.8F);
            call(level, Faction.ORC, Role.GUARD, 1);
            call(level, Faction.ORC, Role.SOLDIER, phase);
        }
    }

    // ---- the goblin

    static final class BombKing extends Fight {
        private record Mine(Vec3 at, int armed, int until) {}

        private final List<Mine> mines = new ArrayList<>();

        BombKing(Lord lord) {
            super(lord);
            move("bombs", 1, 48, 5, 4, 26, this::bombs);
            move("hop", 1, 16, 8, 0, 5, this::hop);
            move("mines", 2, 20, 12, 0, 18, this::mines);
            move("big_one", 2, 62, 13, 5, 26, this::bigOne);
            move("carpet", 3, 96, 14, 0, 26, this::carpet);
        }

        private void boom(Vec3 at, double reach, double share) {
            var level = (ServerLevel) lord.level();
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, (int) reach, reach / 3, 0.2, reach / 3, 0);
            burst(level, at, reach, share, 0.7, 0.4, ParticleTypes.FLAME, NOTHING);
            sound(at, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 1.1F);
        }

        private void bombs(ServerLevel level, LivingEntity target, int t) {
            if (t % 8 == 0 && t <= 16) {
                var to = t == 0 ? floor(target.position().add(target.getDeltaMovement().multiply(12, 0, 12))) : around(target.position(), 1, 4);
                spots.add(to);
                lord.strike();
                sound(SoundEvents.TNT_PRIMED, 1.4F, 1.3F);
                lob(level, Items.TNT, to, 28, at -> boom(floor(at), 2.8, 0.75));
            }
            for (int k = 0; k < spots.size(); k++) if (t - k * 8 < 28) circle(level, spots.get(k), 2.8, (t - k * 8) / 28.0);
        }

        /** Out of reach in one jump, and smoke where he was. */
        private void hop(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                var to = room(lord.position().subtract(way.scale(8)), 0, 4);
                spot = to == null ? lord.position() : to;
                leave(from, 3, 100, ParticleTypes.CAMPFIRE_COSY_SMOKE, with(MobEffects.BLINDNESS, 40, 0));
                sound(SoundEvents.FIREWORK_ROCKET_BLAST, 1.6F, 0.8F);
                lord.setNoGravity(true);
            }
            if (t <= 10) carry(from.lerp(spot, t / 10.0).add(0, Math.sin(t / 10.0 * Math.PI) * 3, 0));
            if (t == 10) lord.setNoGravity(false);
        }

        private void mines(ServerLevel level, LivingEntity target, int t) {
            if (t % 3 != 0 || mines.size() > 14) return;
            mines.add(new Mine(around(target.position(), 1.5, 8), lord.tickCount + 30, lord.tickCount + 400));
            sound(SoundEvents.TRIPWIRE_ATTACH, 1.4F, 0.8F);
        }

        private void bigOne(ServerLevel level, LivingEntity target, int t) {
            if (t == 10) {
                spot = floor(target.position());
                lord.strike();
                sound(SoundEvents.TNT_PRIMED, 3, 0.5F);
                lob(level, Items.CREEPER_HEAD, spot, 46, at -> boom(floor(at), 6.5, 1.4));
            }
            if (t >= 10 && t < 56) circle(level, spot, 6.5, (t - 10) / 46.0);
        }

        private void carpet(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.RAID_HORN.value(), 4, 1.4F);
                for (int k = 0; k < 16; k++) spots.add(around(k % 3 == 0 ? target.position() : lord.position(), k % 3 == 0 ? 0 : 3, k % 3 == 0 ? 4 : 13));
            }
            rain(level, t, 4, 28, 2.8, ParticleTypes.SMOKE, at -> boom(at, 2.8, 0.7));
        }

        @Override
        protected void always(ServerLevel level, LivingEntity target, int phase) {
            mines.removeIf(mine -> {
                if (lord.tickCount % 4 == 0) level.sendParticles(lord.tickCount < mine.armed ? ParticleTypes.SMOKE : ParticleTypes.SMALL_FLAME, mine.at.x, mine.at.y + 0.15, mine.at.z, 1, 0, 0, 0, 0);
                circle(level, mine.at, 0.6, 0);
                if (lord.tickCount < mine.armed) return false;
                if (lord.tickCount > mine.until) return true;
                if (foes(level, mine.at, 0.9, 1.5).isEmpty()) return false;
                boom(mine.at, 2.6, 0.7);
                return true;
            });
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            call(level, Faction.GOBLIN, Role.SOLDIER, 3 + phase - 1);
        }

        @Override
        void clean() {
            super.clean();
            mines.clear();
        }
    }

    // ---- the dark elf

    static final class NightMatron extends Fight {
        NightMatron(Lord lord) {
            super(lord);
            move("shadow_step", 1, 30, 5, 3, 24, this::step);
            move("knives", 1, 24, 6, 4, 18, this::knives);
            move("crossing", 1, 72, 10, 0, 24, (level, target, t) -> cross(level, target, t, 18));
            move("nightfall", 2, 24, 22, 0, 26, this::nightfall);
            move("eclipse", 3, 50, 14, 0, 14, this::eclipse);
            move("blades", 3, 96, 15, 0, 24, (level, target, t) -> cross(level, target, t, 12));
        }

        /** Gone, and at one's back a moment later. */
        private void step(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.ENDERMAN_TELEPORT, 1.4F, 0.6F);
                level.sendParticles(ParticleTypes.SQUID_INK, lord.getX(), lord.getY(0.5), lord.getZ(), 40, 0.5, 0.9, 0.5, 0.03);
                lord.setInvisible(true);
            }
            if (t == 10) {
                var back = target.position().subtract(target.getForward().multiply(1, 0, 1).normalize().scale(2.4));
                var to = room(back, 0, 1.5);
                if (to != null) vanish(level, to, ParticleTypes.SQUID_INK);
                lord.setInvisible(false);
                way = target.position().subtract(lord.position()).multiply(1, 0, 1).normalize();
            }
            if (t > 10 && t < 24) fan(level, lord.position(), way, 4.5, 0.9);
            if (t == 24) sweep(level, 4.5, 0.9, 1);
        }

        private void sweep(ServerLevel level, double length, double half, double share) {
            lord.strike();
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.8F);
            var at = lord.position().add(way.scale(2));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 1, at.z, 5, 1, 0.3, 1, 0);
            for (var victim : foes(level, lord.position(), length, 2.5)) {
                var to = victim.position().subtract(lord.position()).multiply(1, 0, 1).normalize();
                if (to.dot(way) > Math.cos(half)) harm(victim, share, 0.4, 0.1, lord.position());
            }
        }

        private void knives(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.TRIDENT_RETURN, 1.4F, 1.4F);
            for (int k = -2; k <= 2; k++) {
                var path = way.yRot(k * 0.3F);
                if (t < 18) lane(level, from, path, 15, 0.45);
                if (t < 18 || t > 22) continue;
                for (double far = (t - 18) * 3; far < (t - 17) * 3; far += 0.5) {
                    var at = from.add(path.scale(far));
                    level.sendParticles(ParticleTypes.CRIT, at.x, at.y + 1, at.z, 2, 0.05, 0.05, 0.05, 0.02);
                    for (var victim : foes(level, at, 0.45, 2)) if (hit.add(victim.getUUID()) && harm(victim, 0.65, 0.2, 0, from)) victim.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
                }
            }
            if (t == 18) lord.strike();
        }

        /** Runs across the place where the enemy stands, each time from another side. */
        private void cross(ServerLevel level, LivingEntity target, int t, int each) {
            int run = 6, moment = t % each;
            if (moment == 0) {
                var start = room(target.position(), 6, 9);
                if (start != null) vanish(level, start, ParticleTypes.SQUID_INK);
                sound(SoundEvents.ENDERMAN_TELEPORT, 1, 0.8F + t / 200F);
                from = lord.position();
                way = target.position().subtract(from).multiply(1, 0, 1).normalize();
                hit.clear();
                lord.charge(true);
            }
            if (moment < each - run) lane(level, from, way, 15, 1);
            else {
                if (moment == each - run) lord.strike();
                rush(level, from.add(way.scale(15.0 * (moment - (each - run) + 1) / run)), 1, 0.7, NOTHING);
            }
        }

        private void nightfall(ServerLevel level, LivingEntity target, int t) {
            if (t != 12) return;
            sound(SoundEvents.WARDEN_HEARTBEAT, 4, 0.6F);
            for (var victim : foes(level, lord.position(), 24, 8)) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0));
            call(level, Faction.DARK_ELF, Role.SOLDIER, 3);
        }

        /** Everything burns with moonlight but the ground at her feet. */
        private void eclipse(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.EVOKER_PREPARE_SUMMON, 3, 0.6F);
            if (t < 42) for (double reach : new double[] {3.2, 6, 9, 12}) circle(level, from, reach, 0);
            if (t != 42) return;
            lord.strike();
            sound(SoundEvents.EVOKER_CAST_SPELL, 3, 0.6F);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 0.5, from.z, 400, 6, 0.4, 6, 0.1);
            for (var victim : foes(level, from, 12, 4)) if (flat(victim.position(), from) > 3.2) harm(victim, 1.3, 0.3, 0.3, from);
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            call(level, Faction.DARK_ELF, Role.ARCHER, phase - 1);
        }
    }

    // ---- the troll

    static final class MountainEater extends Fight {
        private int burnt = -1000;
        private float bitten;

        MountainEater(Lord lord) {
            super(lord);
            var stone = dust(Blocks.STONE);
            move("slam", 1, 32, 6, 0, 7, slam(7, 26, 0.85, stone));
            move("boulders", 1, 56, 7, 6, 28, this::boulders);
            move("charge", 1, 42, 9, 6, 22, charge(18, 1.5, 24, 16, 0.9, NOTHING));
            move("feast", 2, 60, 24, 0, 30, this::feast);
            move("quake", 2, 74, 13, 0, 18, waves(24, 3, 14, 26, 0.6, 0.8, stone, SoundEvents.GENERIC_EXPLODE.value(), NOTHING));
            move("rockfall", 3, 90, 14, 0, 28, this::rockfall);
        }

        private void crash(Vec3 at, double share) {
            var level = (ServerLevel) lord.level();
            burst(level, at, 3, share, 0.6, 0.35, dust(Blocks.COBBLESTONE), NOTHING);
            sound(at, SoundEvents.DEEPSLATE_BREAK, 2, 0.6F);
        }

        private void boulders(ServerLevel level, LivingEntity target, int t) {
            if (t % 12 == 0 && t <= 24) {
                var to = floor(target.position().add(target.getDeltaMovement().multiply(14, 0, 14)));
                spots.add(to);
                lord.strike();
                sound(SoundEvents.IRON_GOLEM_ATTACK, 2, 0.5F);
                lob(level, Items.COBBLED_DEEPSLATE, to, 26, at -> crash(floor(at), 0.9));
            }
            for (int k = 0; k < spots.size(); k++) if (t - k * 12 < 26) circle(level, spots.get(k), 3, (t - k * 12) / 26.0);
        }

        /** He eats the rock of the floor, and is healed, unless they make him spit it out. */
        private void feast(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) bitten = 0;
            if (t % 6 == 0) {
                sound(SoundEvents.GENERIC_EAT, 2, 0.4F);
                level.sendParticles(dust(Blocks.STONE), lord.getX(), lord.getEyeY(), lord.getZ(), 14, 0.3, 0.2, 0.3, 0.05);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, lord.getX(), lord.getY(0.7), lord.getZ(), 6, 0.8, 0.8, 0.8, 0);
            }
            if (bitten > lord.getMaxHealth() * 0.06F) {
                sound(SoundEvents.RAVAGER_STUNNED, 2, 0.7F);
                level.sendParticles(ParticleTypes.ANGRY_VILLAGER, lord.getX(), lord.getEyeY() + 0.6, lord.getZ(), 8, 0.5, 0.2, 0.5, 0);
                stop();
            } else if (t == 59) lord.heal(lord.getMaxHealth() * 0.12F);
        }

        private void rockfall(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.RAVAGER_ROAR, 3, 0.5F);
                for (int k = 0; k < 14; k++) spots.add(k % 2 == 0 ? around(target.position(), 0, 4) : around(lord.position(), 3, 14));
            }
            rain(level, t, 4, 28, 3, dust(Blocks.STONE), at -> crash(at, 0.8));
        }

        @Override
        protected void always(ServerLevel level, LivingEntity target, int phase) {
            if (lord.isOnFire()) burnt = lord.tickCount;
            if (lord.tickCount - burnt < 160 || lord.tickCount % 20 != 0) return;
            lord.heal(phase == 3 ? 4 : 2.5F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, lord.getX(), lord.getY(0.6), lord.getZ(), 3, 0.7, 0.9, 0.7, 0);
        }

        @Override
        protected float wound(DamageSource source, float amount) {
            if (source.is(DamageTypeTags.IS_FIRE)) burnt = lord.tickCount;
            bitten += amount;
            return amount;
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            call(level, Faction.TROLL, Role.SOLDIER, phase - 1);
        }
    }

    // ---- the undead

    static final class Lich extends Fight {
        private List<Renegade> acolytes = List.of();
        private int warded;

        Lich(Lord lord) {
            super(lord);
            move("souls", 1, 34, 5, 4, 28, this::souls);
            move("graves", 1, 30, 20, 0, 28, this::graves);
            move("drain", 1, 58, 9, 0, 6, this::drain);
            move("cage", 1, 34, 8, 4, 24, this::cage);
            move("away", 2, 6, 9, 0, 4, this::away);
            move("harvest", 3, 92, 14, 0, 18, waves(20, 4, 14, 28, 0.55, 0.7, ParticleTypes.SOUL_FIRE_FLAME, SoundEvents.SOUL_ESCAPE.value(), with(MobEffects.WITHER, 100, 1)));
        }

        private void souls(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.EVOKER_PREPARE_ATTACK, 2, 0.7F);
            if (t < 14 || t % 5 != 0) return;
            lord.strike();
            sound(SoundEvents.SOUL_ESCAPE.value(), 3, 1);
            orb(target.getEyePosition().subtract(lord.getEyePosition()).normalize().yRot((random.nextFloat() - 0.5F) * 2).add(0, 0.3, 0), target);
        }

        private void graves(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.EVOKER_PREPARE_SUMMON, 2, 0.6F);
            ring(level, ParticleTypes.SOUL, lord.position(), 2 + t * 0.2);
            if (t == 24) call(level, Faction.UNDEAD, Role.SOLDIER, 3);
        }

        /** Whoever stays near him gives him their life. */
        private void drain(ServerLevel level, LivingEntity target, int t) {
            circle(level, lord.position(), 6, Math.min(1, t / 20.0));
            if (t < 20 || t % 8 != 0) return;
            for (var victim : foes(level, lord.position(), 6, 3)) {
                if (!harm(victim, 0.3, -0.15, 0, lord.position())) continue;
                Renegade.trail(level, ParticleTypes.SOUL, victim.getEyePosition(), lord.getEyePosition());
                lord.heal(5);
            }
            sound(SoundEvents.SOUL_ESCAPE.value(), 2, 0.6F);
        }

        private void cage(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.EVOKER_PREPARE_WOLOLO, 2, 0.6F);
            if (t < 26) circle(level, spot, 4, t / 26.0);
            if (t != 26) return;
            lord.strike();
            burst(level, spot, 4, 0.9, 0, 0.3, ParticleTypes.SOUL_FIRE_FLAME, with(MobEffects.WITHER, 80, 1));
            for (int k = 0; k < 12; k++) {
                double angle = k * Math.PI / 6;
                level.addFreshEntity(new net.minecraft.world.entity.projectile.EvokerFangs(level, spot.x + Math.cos(angle) * 4, spot.y, spot.z + Math.sin(angle) * 4, (float) angle, 0, lord));
            }
        }

        private void away(ServerLevel level, LivingEntity target, int t) {
            if (t != 2) return;
            var to = room(target.position(), 9, 14);
            if (to != null) vanish(level, to, ParticleTypes.SOUL);
            sound(SoundEvents.ENDERMAN_TELEPORT, 1.4F, 0.5F);
        }

        @Override
        protected void always(ServerLevel level, LivingEntity target, int phase) {
            fly(level, ParticleTypes.SOUL_FIRE_FLAME, 0.55, with(MobEffects.WITHER, 60, 0));
            if (!shielded()) return;
            if (lord.tickCount % 6 == 0) for (var one : acolytes) if (one.isAlive()) Renegade.trail(level, ParticleTypes.SOUL_FIRE_FLAME, one.getEyePosition(), lord.getEyePosition());
        }

        private boolean shielded() {
            return lord.tickCount < warded && acolytes.stream().anyMatch(LivingEntity::isAlive);
        }

        @Override
        protected float wound(DamageSource source, float amount) {
            if (!shielded()) return amount;
            sound(SoundEvents.SHIELD_BLOCK, 1.4F, 0.6F);
            return 0;
        }

        /** Nothing touches him while one of his acolytes stands, though they tire. */
        @Override
        protected void shift(ServerLevel level, int phase) {
            acolytes = call(level, Faction.UNDEAD, Role.SHAMAN, phase);
            warded = lord.tickCount + 900;
        }

        @Override
        void clean() {
            super.clean();
            acolytes = List.of();
        }
    }

    // ---- the rat man

    static final class PlagueKing extends Fight {
        private boolean under;

        PlagueKing(Lord lord) {
            super(lord);
            move("burrow", 1, 66, 8, 3, 26, this::burrow);
            move("spit", 1, 44, 8, 3, 22, this::spit);
            move("flurry", 1, 32, 4, 0, 5, this::flurry);
            move("pack", 2, 20, 22, 0, 26, this::pack);
            move("scurry", 2, 72, 11, 3, 20, this::scurry);
            move("pestilence", 3, 90, 15, 0, 26, this::pestilence);
        }

        private void foul(Vec3 at, double reach, int ticks) {
            leave(at, reach, ticks, ParticleTypes.ITEM_SLIME, victim -> {
                harm(victim, 0.18, 0, 0, at);
                victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
            });
        }

        /** Under the floor nothing reaches him; the earth he moves tells where he is. */
        private void burrow(ServerLevel level, LivingEntity target, int t) {
            var earth = dust(Blocks.COARSE_DIRT);
            if (t == 0) {
                sound(SoundEvents.WARDEN_DIG, 2, 1.4F);
                level.sendParticles(earth, lord.getX(), lord.getY() + 0.3, lord.getZ(), 80, 0.6, 0.4, 0.6, 0.1);
                lord.setInvisible(true);
                under = true;
                spot = lord.position();
            }
            if (t < 40) {
                spot = floor(spot.lerp(target.position(), 0.12));
                level.sendParticles(earth, spot.x, spot.y + 0.15, spot.z, 10, 0.4, 0.05, 0.4, 0.05);
                if (t % 6 == 0) sound(spot, SoundEvents.ROOTED_DIRT_BREAK, 1.6F, 0.7F);
            } else if (t < 56) {
                circle(level, spot, 3.2, (t - 40) / 16.0);
                level.sendParticles(earth, spot.x, spot.y + 0.15, spot.z, 14, 1, 0.05, 1, 0.05);
            }
            if (t != 56) return;
            under = false;
            lord.setInvisible(false);
            if (lord.within(spot)) lord.teleportTo(spot.x, spot.y, spot.z);
            lord.strike();
            sound(SoundEvents.WARDEN_EMERGE, 2, 1.5F);
            burst(level, spot, 3.2, 1, 0.3, 0.8, earth, with(MobEffects.POISON, 100, 1));
        }

        @Override
        void stop() {
            under = false;
            super.stop();
        }

        @Override
        protected float wound(DamageSource source, float amount) {
            return under ? 0 : amount;
        }

        private void spit(ServerLevel level, LivingEntity target, int t) {
            if (t % 6 == 0 && t <= 18) {
                var to = t == 0 ? floor(target.position()) : around(target.position(), 2, 5);
                spots.add(to);
                lord.strike();
                sound(SoundEvents.LLAMA_SPIT, 2, 0.6F);
                lob(level, Items.SLIME_BALL, to, 24, at -> foul(at, 2.4, 160));
            }
            for (int k = 0; k < spots.size(); k++) if (t - k * 6 < 24) circle(level, spots.get(k), 2.4, (t - k * 6) / 24.0);
        }

        private void flurry(ServerLevel level, LivingEntity target, int t) {
            if (t % 9 == 0) way = target.position().subtract(lord.position()).multiply(1, 0, 1).normalize();
            fan(level, lord.position(), way, 4, 0.8);
            if (t % 9 != 8) return;
            lord.strike();
            carry(lord.position().add(way.scale(0.8)));
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 1.4F);
            for (var victim : foes(level, lord.position(), 4, 2)) {
                if (victim.position().subtract(lord.position()).multiply(1, 0, 1).normalize().dot(way) > 0.65) harm(victim, 0.5, 0.2, 0, lord.position());
            }
        }

        private void pack(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.FOX_SCREECH, 4, 0.6F);
            if (t == 12) call(level, Faction.RATMAN, Role.SOLDIER, 4);
        }

        private void scurry(ServerLevel level, LivingEntity target, int t) {
            int moment = t % 24;
            if (moment == 0) {
                from = lord.position();
                way = target.position().subtract(from).multiply(1, 0, 1).normalize();
                hit.clear();
            }
            if (moment < 15) lane(level, from, way, 12, 0.9);
            else {
                rush(level, from.add(way.scale(12.0 * (moment - 14) / 9)), 0.9, 0.6, with(MobEffects.POISON, 80, 0));
                if (moment % 4 == 0) foul(lord.position(), 1.2, 100);
            }
        }

        private void pestilence(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.EVOKER_PREPARE_SUMMON, 3, 0.5F);
                for (int k = 0; k < 13; k++) spots.add(k % 3 == 0 ? floor(target.position()) : around(lord.position(), 2, 14));
            }
            rain(level, t, 5, 24, 2.6, ParticleTypes.ITEM_SLIME, at -> {
                burst(level, at, 2.6, 0.5, 0, 0.2, ParticleTypes.ITEM_SLIME, NOTHING);
                foul(at, 2.6, 200);
                sound(at, SoundEvents.SLIME_BLOCK_BREAK, 2, 0.6F);
            });
        }
    }

    // ---- the lizard man

    static final class TideLord extends Fight {
        TideLord(Lord lord) {
            super(lord);
            move("undertow", 1, 56, 9, 4, 16, this::undertow);
            move("tail", 1, 22, 5, 0, 5, slam(4.8, 16, 0.75, ParticleTypes.SPLASH));
            move("jet", 1, 40, 6, 5, 22, this::jet);
            move("storm", 2, 76, 11, 0, 26, this::storm);
            move("tide", 2, 78, 12, 0, 18, waves(18, 3, 16, 28, 0.55, 0.75, ParticleTypes.SPLASH, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, NOTHING));
            move("maelstrom", 3, 100, 18, 0, 20, this::maelstrom);
        }

        private void pull(ServerLevel level, double reach, double much) {
            for (var victim : foes(level, lord.position(), reach, 6)) {
                var to = lord.position().subtract(victim.position()).multiply(1, 0, 1);
                if (to.length() < 2) continue;
                victim.push(to.normalize().x * much, 0, to.normalize().z * much);
                victim.hurtMarked = true;
            }
            for (int k = 0; k < 14; k++) {
                double angle = lord.tickCount * 0.25 + k * Math.PI / 7, far = reach * (1 - (lord.tickCount * 3 + k * 5) % 40 / 40.0);
                level.sendParticles(ParticleTypes.FISHING, lord.getX() + Math.cos(angle) * far, lord.getY() + 0.2, lord.getZ() + Math.sin(angle) * far, 2, 0.1, 0.05, 0.1, 0);
            }
        }

        /** The water runs to him, and he waits with his weapon raised. */
        private void undertow(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 3, 0.7F);
            if (t < 34) pull(level, 15, 0.075);
            if (t >= 26 && t < 50) circle(level, lord.position(), 5.5, (t - 26) / 24.0);
            if (t != 50) return;
            lord.strike();
            burst(level, lord.position(), 5.5, 1.1, 0.8, 0.5, ParticleTypes.SPLASH, NOTHING);
            sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3, 0.6F);
        }

        private void jet(ServerLevel level, LivingEntity target, int t) {
            if (t < 20) lane(level, from, way, 20, 1.2);
            if (t < 20) return;
            if (t == 20) {
                lord.strike();
                sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2, 0.7F);
            }
            for (double far = 1; far <= 20; far += 0.8) {
                var at = from.add(way.scale(far));
                level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 1, at.z, 4, 0.4, 0.4, 0.4, 0.1);
                if (t % 5 == 0) for (var victim : foes(level, at, 1.2, 2)) if (hit.add(victim.getUUID())) harm(victim, 0.32, 1, 0.1, from);
            }
            if (t % 5 == 4) hit.clear();
        }

        private void bolt(ServerLevel level, Vec3 at) {
            var flash = EntityType.LIGHTNING_BOLT.create(level);
            if (flash != null) {
                flash.moveTo(at);
                flash.setVisualOnly(true);
                level.addFreshEntity(flash);
            }
            burst(level, at, 2.4, 0.85, 0.3, 0.3, ParticleTypes.ELECTRIC_SPARK, NOTHING);
        }

        private void storm(ServerLevel level, LivingEntity target, int t) {
            if (t % 6 == 0 && t < 54) spots.add(t % 12 == 0 ? floor(target.position()) : around(target.position(), 2, 8));
            rain(level, t, 6, 22, 2.4, null, at -> bolt(level, at));
        }

        private void maelstrom(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.ELDER_GUARDIAN_CURSE, 3, 0.7F);
            if (t < 84) pull(level, 18, 0.055);
            circle(level, lord.position(), 3, 0);
            if (t % 10 == 0) for (var victim : foes(level, lord.position(), 3, 3)) harm(victim, 0.4, 0.2, 0.1, lord.position());
            if (t % 9 == 0 && t < 72) spots.add(around(lord.position(), 4, 13));
            rain(level, t, 9, 24, 2.4, null, at -> bolt(level, at));
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            call(level, Faction.LIZARDMAN, Role.SOLDIER, phase);
        }
    }

    // ---- the demon

    static final class Archdemon extends Fight {
        Archdemon(Lord lord) {
            super(lord);
            move("breath", 1, 56, 7, 0, 9, this::breath);
            move("fall", 1, 34, 8, 6, 24, leap(4.8, 14, 16, 0.9, ParticleTypes.FLAME, at -> burn(at, 3.4, 120)));
            move("meteors", 1, 60, 8, 5, 28, (level, target, t) -> meteors(level, target, t, 5));
            move("chain", 2, 34, 9, 6, 22, this::chain);
            move("rings", 2, 72, 12, 0, 18, waves(18, 3, 13, 28, 0.62, 0.75, ParticleTypes.FLAME, SoundEvents.BLAZE_SHOOT, BURNS));
            move("star", 3, 66, 13, 0, 18, this::star);
            move("judgement", 3, 110, 18, 0, 28, (level, target, t) -> meteors(level, target, t, 18));
        }

        private void burn(Vec3 at, double reach, int ticks) {
            leave(at, reach, ticks, ParticleTypes.FLAME, victim -> {
                harm(victim, 0.2, 0, 0, at);
                victim.igniteForSeconds(2);
            });
        }

        private void breath(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.ENDER_DRAGON_GROWL, 2, 1.3F);
            if (t < 20) {
                fan(level, from, way, 9.5, 0.55);
                return;
            }
            if (t % 4 == 0) sound(SoundEvents.FIRECHARGE_USE, 1.4F, 0.6F);
            var mouth = lord.getEyePosition();
            for (int k = 0; k < 16; k++) {
                var go = way.yRot((random.nextFloat() - 0.5F) * 1.05F).add(0, -0.12 + random.nextFloat() * 0.1, 0);
                level.sendParticles(ParticleTypes.FLAME, mouth.x + go.x, mouth.y - 0.3, mouth.z + go.z, 0, go.x, go.y, go.z, 0.55 + random.nextDouble() * 0.25);
            }
            if (t % 7 == 0) for (var victim : foes(level, from, 9.5, 3)) {
                if (victim.position().subtract(from).multiply(1, 0, 1).normalize().dot(way) > Math.cos(0.6) && harm(victim, 0.3, 0.1, 0, from)) BURNS.accept(victim);
            }
        }

        private void meteors(ServerLevel level, LivingEntity target, int t, int count) {
            boolean many = count > 6;
            if (t == 0) {
                sound(SoundEvents.WITHER_SPAWN, 1.4F, 1.4F);
                for (int k = 0; k < count; k++) spots.add(k == 0 ? spot : many && k % 3 > 0 ? around(lord.position(), 2, 15) : around(target.position(), 1, 5));
            }
            rain(level, t, many ? 4 : 5, 30, 3, ParticleTypes.LAVA, at -> {
                level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 2, 0.6, 0.2, 0.6, 0);
                burst(level, at, 3, 0.9, 0.5, 0.4, ParticleTypes.FLAME, BURNS);
                sound(at, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 0.8F);
                if (random.nextInt(many ? 3 : 2) == 0) burn(at, 2.2, 100);
            });
        }

        /** Whoever it catches is dragged to his feet. */
        private void chain(ServerLevel level, LivingEntity target, int t) {
            if (t < 20) lane(level, from, way, 22, 0.8);
            if (t != 20) return;
            lord.strike();
            sound(SoundEvents.CHAIN_BREAK, 3, 0.5F);
            Renegade.trail(level, ParticleTypes.SMALL_FLAME, from.add(0, 1.4, 0), from.add(way.scale(22)).add(0, 1.4, 0));
            for (double far = 1; far <= 22; far += 0.7) for (var victim : foes(level, from.add(way.scale(far)), 0.8, 2.5)) {
                if (!hit.add(victim.getUUID()) || !harm(victim, 0.4, 0, 0, from)) continue;
                var to = from.subtract(victim.position());
                victim.push(to.x * 0.17, 0.35, to.z * 0.17);
                victim.hurtMarked = true;
            }
        }

        /** Eight paths of fire, and then the eight between them. */
        private void star(ServerLevel level, LivingEntity target, int t) {
            int moment = t % 33;
            float turn = t < 33 ? 0 : (float) (Math.PI / 8);
            if (moment == 0) {
                sound(SoundEvents.BLAZE_SHOOT, 3, 0.5F);
                hit.clear();
            }
            for (int k = 0; k < 8; k++) {
                var path = way.yRot((float) (k * Math.PI / 4) + turn);
                if (moment < 27) lane(level, from, path, 17, 0.9);
                if (moment != 27) continue;
                for (double far = 1; far <= 17; far += 0.8) {
                    var at = from.add(path.scale(far));
                    level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.4, at.z, 8, 0.4, 0.5, 0.4, 0.03);
                    for (var victim : foes(level, at, 0.9, 2.5)) if (hit.add(victim.getUUID()) && harm(victim, 1, 0.2, 0.4, from)) BURNS.accept(victim);
                }
            }
            if (moment == 27) {
                lord.strike();
                sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.6F);
            }
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            call(level, Faction.DEMON, Role.SOLDIER, phase - 1);
        }
    }

    // ---- the king of them all

    static final class DarkKing extends Fight {
        /** Where nothing falls while the rest of the hall burns. */
        private static final double REFUGE = 2.6;

        DarkKing(Lord lord) {
            super(lord);
            move("reave", 1, 66, 4, 0, 12, this::reave);
            move("swords", 1, 62, 7, 4, 28, this::swords);
            move("verdict", 1, 36, 8, 5, 24, leap(5.2, 16, 16, 0.95, ParticleTypes.WITCH, at -> {}));
            move("sceptre", 1, 40, 8, 5, 28, (level, target, t) -> sceptre(level, target, t, 4));
            move("tribute", 2, 54, 10, 0, 28, this::tribute);
            move("tremor", 2, 84, 13, 0, 20, waves(20, 4, 12, 28, 0.62, 0.75, ParticleTypes.WITCH, SoundEvents.WARDEN_SONIC_BOOM, NOTHING));
            move("summons", 2, 24, 28, 0, 30, this::summons);
            move("mercy", 3, 78, 18, 0, 30, this::mercy);
            move("execution", 3, 84, 13, 0, 28, this::execution);
            move("eclipse", 3, 70, 12, 0, 28, (level, target, t) -> sceptre(level, target, t, 9));
        }

        /** Three wide sweeps, each a step closer to whoever runs from it. */
        private void reave(ServerLevel level, LivingEntity target, int t) {
            int moment = t % 22;
            if (moment == 0) {
                way = target.position().subtract(lord.position()).multiply(1, 0, 1).normalize();
                sound(SoundEvents.PLAYER_ATTACK_STRONG, 2, 0.5F);
                lord.charge(true);
            }
            if (moment < 6 && flat(lord.position(), target.position()) > 3) carry(lord.position().add(way.scale(0.45)));
            if (moment < 16) fan(level, lord.position(), way, 6.5, 1.1);
            if (moment != 16) return;
            lord.strike();
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.5F);
            var at = lord.position().add(way.scale(3));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 1.2, at.z, 9, 1.8, 0.4, 1.8, 0);
            for (var victim : foes(level, lord.position(), 6.5, 3)) {
                if (victim.position().subtract(lord.position()).multiply(1, 0, 1).normalize().dot(way) > Math.cos(1.1)) harm(victim, 0.75, 0.5, 0.15, lord.position());
            }
        }

        /** The blades of those he has beaten fall in a row, towards the enemy and beyond. */
        private void swords(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.EVOKER_PREPARE_ATTACK, 2, 0.6F);
                for (int k = 0; k < 9; k++) spots.add(floor(from.add(way.scale(3 + k * 2.4))));
            }
            rain(level, t, 3, 24, 1.9, ParticleTypes.WITCH, at -> {
                burst(level, at, 1.9, 0.8, 0.2, 0.35, ParticleTypes.ENCHANTED_HIT, NOTHING);
                sound(at, SoundEvents.TRIDENT_HIT_GROUND, 1.6F, 0.6F);
            });
        }

        private void sceptre(ServerLevel level, LivingEntity target, int t, int count) {
            if (t == 0) sound(SoundEvents.WITHER_AMBIENT, 2, 0.7F);
            if (t < 16 || (t - 16) % 5 != 0 || (t - 16) / 5 >= count) return;
            lord.strike();
            sound(SoundEvents.WITHER_SHOOT, 1.2F, 0.7F);
            var all = foes(level, lord.position(), 26, 8);
            var after = all.isEmpty() ? target : all.get(random.nextInt(all.size()));
            var going = after.position().subtract(lord.position()).multiply(1, 0, 1).normalize();
            orb(going.yRot((random.nextFloat() - 0.5F) * 2.2F).add(0, 0.25, 0), after);
        }

        @Override
        protected void always(ServerLevel level, LivingEntity target, int phase) {
            fly(level, ParticleTypes.WITCH, 0.4, victim -> victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0)));
        }

        /** Everybody has a circle at their feet: who is still in it when it closes pays, and he is healed with that. */
        private void tribute(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.BELL_RESONATE, 3, 0.5F);
                for (var victim : foes(level, lord.position(), 26, 8)) if (spots.size() < 8) spots.add(floor(victim.position()));
            }
            if (t < 34) for (var at : spots) circle(level, at, 3.4, t / 34.0);
            if (t != 34) return;
            lord.strike();
            for (var at : spots) {
                level.sendParticles(ParticleTypes.SOUL, at.x, at.y + 0.4, at.z, 50, 1.6, 0.5, 1.6, 0.05);
                sound(at, SoundEvents.SOUL_ESCAPE.value(), 3, 0.6F);
                for (var victim : foes(level, at, 3.4, 3)) if (hit.add(victim.getUUID()) && harm(victim, 0.9, 0, 0, at)) {
                    lord.heal(lord.getMaxHealth() / 40);
                    Renegade.trail(level, ParticleTypes.SOUL, victim.getEyePosition(), lord.getEyePosition());
                }
            }
        }

        /** One of each of three of his peoples. */
        private void summons(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.RAID_HORN.value(), 4, 0.8F);
            if (t != 14) return;
            var peoples = new ArrayList<>(List.of(Faction.values()));
            for (int k = 0; k < 3; k++) call(level, peoples.remove(random.nextInt(peoples.size())), Role.SOLDIER, 1);
        }

        /** The whole hall burns with darkness, save three small circles. */
        private void mercy(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.WITHER_SPAWN, 2, 0.6F);
                spots.add(around(target.position(), 3, 6));
                for (int k = 0; k < 2; k++) spots.add(around(from, 5, 13));
            }
            if (t < 60) {
                if (t % 2 == 0) for (var at : spots) {
                    ring(level, ParticleTypes.END_ROD, at, REFUGE);
                    level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1 + t % 20 * 0.1, at.z, 1, 0.1, 0.2, 0.1, 0);
                }
                for (double reach = 4; reach <= 20; reach += 4) circle(level, from, reach, 0);
            }
            if (t != 60) return;
            lord.strike();
            sound(SoundEvents.WARDEN_SONIC_BOOM, 3, 0.6F);
            level.sendParticles(ParticleTypes.WITCH, from.x, from.y + 0.6, from.z, 700, 9, 0.6, 9, 0.1);
            for (var victim : foes(level, from, 22, 8)) {
                if (spots.stream().noneMatch(at -> flat(at, victim.position()) < REFUGE + 0.3)) harm(victim, 1.6, 0.2, 0.3, from);
            }
        }

        /** Gone from one side and back from another, four times, with a run through the enemy each. */
        private void execution(ServerLevel level, LivingEntity target, int t) {
            int each = 21, run = 6, moment = t % each;
            if (moment == 0) {
                var start = room(target.position(), 7, 10);
                if (start != null) vanish(level, start, ParticleTypes.WITCH);
                sound(SoundEvents.ENDERMAN_TELEPORT, 1.6F, 0.5F);
                from = lord.position();
                way = target.position().subtract(from).multiply(1, 0, 1).normalize();
                hit.clear();
                lord.charge(true);
            }
            if (moment < each - run) lane(level, from, way, 17, 1.3);
            else {
                if (moment == each - run) lord.strike();
                rush(level, from.add(way.scale(17.0 * (moment - (each - run) + 1) / run)), 1.3, 0.85, NOTHING);
            }
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            call(level, Faction.ORC, Role.GUARD, 1);
            call(level, Faction.DARK_ELF, Role.GUARD, 1);
            if (phase == 3) for (var victim : foes(level, lord.position(), 26, 8)) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0));
        }
    }
}
