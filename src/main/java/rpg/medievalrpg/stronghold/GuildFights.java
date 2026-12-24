package rpg.medievalrpg.stronghold;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The way the founders of the guilds fight, under their halls ({@link GuildHalls}). The numbers are those of {@link Fights}. */
final class GuildFights {
    private static final Consumer<LivingEntity> BURNS = victim -> victim.igniteForSeconds(4);

    private GuildFights() {}

    private static ParticleOptions dust(Block block) {
        return new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState());
    }

    private static Consumer<LivingEntity> slows(int ticks, int strength) {
        return victim -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, strength));
    }

    // ---- the adventurers: he taught them all, and he is still teaching

    static final class Champion extends Fight {
        Champion(Lord lord) {
            super(lord);
            move("lesson", 1, 66, 5, 0, 12, this::lesson);
            move("shield_rush", 1, 40, 8, 6, 22, charge(17, 1.4, 22, 13, 0.85, slows(40, 2)));
            move("javelins", 1, 56, 6, 6, 26, this::javelins);
            move("near_and_far", 2, 70, 12, 0, 18, this::nearAndFar);
            move("leap", 2, 34, 9, 6, 22, leap(4.8, 14, 16, 0.95, dust(Blocks.STONE_BRICKS), at -> {}));
            move("echoes", 3, 112, 15, 0, 28, this::echoes);
        }

        /** A thrust, a sweep and a turn: always the same three, so that the pupil learns. */
        private void lesson(ServerLevel level, LivingEntity target, int t) {
            int moment = t % 22, part = t / 22;
            if (moment == 0) {
                from = lord.position();
                way = target.position().subtract(from).multiply(1, 0, 1).normalize();
                hit.clear();
                lord.charge(true);
                sound(SoundEvents.PLAYER_ATTACK_STRONG, 1.6F, 0.8F + part * 0.15F);
            }
            switch (part) {
                case 0 -> {
                    if (moment < 15) lane(level, from, way, 9, 1);
                    else if (moment < 20) {
                        if (moment == 15) lord.strike();
                        rush(level, from.add(way.scale(9.0 * (moment - 14) / 5)), 1, 0.8, NOTHING);
                    }
                }
                case 1 -> {
                    if (moment < 15) fan(level, from, way, 6.5, 1.2);
                    if (moment != 15) return;
                    lord.strike();
                    sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.8F, 0.7F);
                    var at = from.add(way.scale(3));
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 1.2, at.z, 9, 1.8, 0.4, 1.8, 0);
                    for (var victim : foes(level, from, 6.5, 3)) {
                        if (victim.position().subtract(from).multiply(1, 0, 1).normalize().dot(way) > Math.cos(1.2)) harm(victim, 0.8, 0.5, 0.15, from);
                    }
                }
                default -> {
                    if (moment < 16) circle(level, from, 5, moment / 16.0);
                    if (moment != 16) return;
                    lord.strike();
                    burst(level, from, 5, 0.95, 0.9, 0.4, ParticleTypes.CRIT, NOTHING);
                    sound(SoundEvents.ANVIL_LAND, 1.2F, 0.7F);
                }
            }
        }

        private void javelins(ServerLevel level, LivingEntity target, int t) {
            int moment = t % 14;
            if (moment == 0) {
                from = lord.position();
                way = target.position().add(target.getDeltaMovement().multiply(8, 0, 8)).subtract(from).multiply(1, 0, 1).normalize();
                hit.clear();
            }
            if (moment < 11) lane(level, from, way, 24, 0.7);
            if (moment != 11) return;
            lord.strike();
            sound(SoundEvents.TRIDENT_THROW.value(), 2, 0.7F);
            for (double far = 1; far <= 24; far += 0.6) {
                var at = from.add(way.scale(far));
                level.sendParticles(ParticleTypes.CRIT, at.x, at.y + 1.2, at.z, 3, 0.05, 0.05, 0.05, 0.02);
                for (var victim : foes(level, at, 0.7, 2.5)) if (hit.add(victim.getUUID())) harm(victim, 0.7, 0.5, 0.1, from);
            }
        }

        /** First only those at his side are safe; then only those who are not. */
        private void nearAndFar(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.BELL_BLOCK, 3, 0.5F);
            if (t < 34) for (double reach : new double[] {4.5, 8, 11.5, 15}) circle(level, from, reach, 0);
            if (t == 34) {
                lord.strike();
                sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.8F);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, from.x, from.y + 0.8, from.z, 90, 7, 0.3, 7, 0);
                for (var victim : foes(level, from, 15, 4)) if (flat(victim.position(), from) > 4.5) harm(victim, 1.1, 0.2, 0.3, from);
                lord.charge(true);
            }
            if (t > 38 && t < 62) circle(level, from, 5.5, (t - 38) / 24.0);
            if (t != 62) return;
            lord.strike();
            burst(level, from, 5.5, 1.1, 1, 0.5, dust(Blocks.STONE_BRICKS), NOTHING);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.6F);
        }

        /** Those he taught, long gone, run through the hall once more. */
        private void echoes(ServerLevel level, LivingEntity target, int t) {
            if (t % 9 == 0 && t < 90) {
                var course = new Vec3(1, 0, 0).yRot(random.nextFloat() * (float) Math.PI * 2);
                spots.add(target.position().subtract(course.scale(10)));
                spots.add(course);
                sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.4F, 0.7F);
            }
            for (int k = 0; k + 1 < spots.size(); k += 2) {
                int age = t - k / 2 * 9;
                var start = spots.get(k);
                var course = spots.get(k + 1);
                if (age >= 0 && age < 16) lane(level, start, course, 20, 1);
                if (age < 16 || age > 21) continue;
                if (age == 16) sound(start, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 1.2F);
                for (double far = (age - 16) * 3.4; far < (age - 15) * 3.4; far += 0.7) {
                    var at = floor(start.add(course.scale(far)));
                    level.sendParticles(ParticleTypes.SOUL, at.x, at.y + 1, at.z, 5, 0.3, 0.7, 0.3, 0.01);
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 1, at.z, 1, 0.2, 0.2, 0.2, 0);
                    for (var victim : foes(level, at, 1, 2.5)) if (victim.invulnerableTime <= 10) harm(victim, 0.65, 0.4, 0.2, start);
                }
            }
        }

        /** Half of what flies at him ends in his shield. */
        @Override
        protected float wound(DamageSource source, float amount) {
            if (!(source.getDirectEntity() instanceof Projectile) || random.nextBoolean()) return amount;
            sound(SoundEvents.SHIELD_BLOCK, 1.4F, 0.8F);
            return 0;
        }

        @Override
        protected void shift(ServerLevel level, int phase) {
            sound(rpg.medievalrpg.sound.ModSounds.horn(false), 5, 1.1F);
        }
    }

    // ---- the merchants: she never lost anything that was hers

    static final class SmugglerQueen extends Fight {
        private static final ParticleOptions COINS = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.GOLD_NUGGET));

        SmugglerQueen(Lord lord) {
            super(lord);
            move("coins", 1, 54, 5, 3, 26, this::coins);
            move("behind_you", 1, 30, 6, 3, 24, this::behind);
            move("net", 1, 34, 9, 5, 22, this::net);
            move("crates", 2, 84, 12, 0, 26, this::crates);
            move("wager", 2, 52, 11, 0, 15, this::wager);
            move("settling", 3, 90, 14, 0, 26, this::settling);
        }

        private void coins(ServerLevel level, LivingEntity target, int t) {
            if (t % 4 == 0 && t < 28) {
                var to = t % 12 == 0 ? floor(target.position().add(target.getDeltaMovement().multiply(10, 0, 10))) : around(target.position(), 1, 5);
                spots.add(to);
                lord.strike();
                sound(SoundEvents.CHAIN_PLACE, 1.6F, 1.7F);
                lob(level, Items.GOLD_NUGGET, to, 22, at -> {
                    burst(level, floor(at), 1.9, 0.6, 0.2, 0.1, COINS, NOTHING);
                    sound(at, SoundEvents.CHAIN_BREAK, 1.4F, 1.6F);
                });
            }
            for (int k = 0; k < spots.size(); k++) if (t - k * 4 < 22) circle(level, spots.get(k), 1.9, (t - k * 4) / 22.0);
        }

        private void behind(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.4F, 0.6F);
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, lord.getX(), lord.getY() + 1, lord.getZ(), 30, 0.6, 0.8, 0.6, 0.02);
                lord.setInvisible(true);
            }
            if (t == 10) {
                var to = room(target.position().subtract(target.getForward().multiply(1, 0, 1).normalize().scale(2.4)), 0, 1.5);
                if (to != null) vanish(level, to, ParticleTypes.LARGE_SMOKE);
                lord.setInvisible(false);
                from = lord.position();
                way = target.position().subtract(from).multiply(1, 0, 1).normalize();
            }
            if (t > 10 && t < 23) fan(level, from, way, 4.6, 0.9);
            if (t != 23) return;
            lord.strike();
            sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 1.2F);
            var at = from.add(way.scale(2));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 1, at.z, 5, 1, 0.3, 1, 0);
            for (var victim : foes(level, from, 4.6, 2.5)) {
                if (victim.position().subtract(from).multiply(1, 0, 1).normalize().dot(way) > Math.cos(0.9)) harm(victim, 1, 0.3, 0.1, from);
            }
        }

        /** Whoever is under it stays there for a while. */
        private void net(ServerLevel level, LivingEntity target, int t) {
            if (t == 4) {
                spot = floor(target.position().add(target.getDeltaMovement().multiply(12, 0, 12)));
                lord.strike();
                sound(SoundEvents.FISHING_BOBBER_THROW, 2, 0.6F);
                lob(level, Items.COBWEB, spot, 26, at -> {
                    burst(level, floor(at), 3.2, 0.4, 0, 0, dust(Blocks.COBWEB), slows(60, 4));
                    sound(at, SoundEvents.WOOL_PLACE, 2, 0.6F);
                });
            }
            if (t >= 4 && t < 30) circle(level, spot, 3.2, (t - 4) / 26.0);
        }

        private void crates(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.BARREL_OPEN, 3, 0.5F);
                for (int k = 0; k < 13; k++) spots.add(k % 3 == 0 ? around(target.position(), 0, 3) : around(lord.position(), 2, 12));
            }
            rain(level, t, 4, 28, 2.7, dust(Blocks.BARREL), at -> {
                burst(level, at, 2.7, 0.8, 0.4, 0.3, dust(Blocks.BARREL), NOTHING);
                sound(at, SoundEvents.WOOD_BREAK, 2.4F, 0.5F);
            });
        }

        /** The hall is cut in four and one of the parts wins: the one she has not marked. */
        private void wager(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.NOTE_BLOCK_BELL.value(), 3, 0.7F);
                way = way.yRot((float) (random.nextInt(4) * Math.PI / 2));
            }
            if (t < 42) for (int k = 1; k < 4; k++) fan(level, from, way.yRot((float) (k * Math.PI / 2)), 13, Math.PI / 4 - 0.04);
            if (t < 42 && t % 6 == 0) {
                var safe = from.add(way.scale(6));
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, safe.x, safe.y + 0.6, safe.z, 14, 2.2, 0.3, 2.2, 0);
            }
            if (t != 42) return;
            lord.strike();
            sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 1.1F);
            level.sendParticles(COINS, from.x, from.y + 0.6, from.z, 260, 6, 0.4, 6, 0.1);
            for (var victim : foes(level, from, 13, 4)) {
                if (victim.position().subtract(from).multiply(1, 0, 1).normalize().dot(way) < Math.cos(Math.PI / 4)) harm(victim, 1.2, 0.3, 0.4, from);
            }
        }

        /** Five debts, five runs, each from another side. */
        private void settling(ServerLevel level, LivingEntity target, int t) {
            int each = 18, run = 6, moment = t % each;
            if (moment == 0) {
                var start = room(target.position(), 6, 9);
                if (start != null) vanish(level, start, ParticleTypes.LARGE_SMOKE);
                sound(SoundEvents.CHAIN_HIT, 2, 0.8F + t / 120F);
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

        @Override
        protected void shift(ServerLevel level, int phase) {
            for (int k = 0; k < 3; k++) {
                leave(around(lord.position(), 3, 8), 3, 140, ParticleTypes.CAMPFIRE_COSY_SMOKE, victim -> victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0)));
            }
        }
    }

    // ---- the smiths: the fire never went out

    static final class ForgeMaster extends Fight {
        ForgeMaster(Lord lord) {
            super(lord);
            move("hammer", 1, 34, 6, 0, 7, this::hammer);
            move("anvils", 1, 56, 6, 5, 26, (level, target, t) -> anvils(level, target, t, 4));
            move("pour", 1, 32, 9, 4, 20, this::pour);
            move("bellows", 2, 58, 9, 0, 11, this::bellows);
            move("red_hot", 2, 74, 13, 0, 18, waves(20, 3, 14, 26, 0.6, 0.75, ParticleTypes.FLAME, SoundEvents.ANVIL_LAND, BURNS));
            move("foundry", 3, 84, 16, 0, 26, this::foundry);
            move("anvil_storm", 3, 104, 15, 0, 26, (level, target, t) -> anvils(level, target, t, 17));
        }

        private void burn(Vec3 at, double reach, int ticks) {
            leave(at, reach, ticks, ParticleTypes.FLAME, victim -> {
                harm(victim, 0.2, 0, 0, at);
                victim.igniteForSeconds(2);
            });
        }

        private void hammer(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.SMITHING_TABLE_USE, 2, 0.5F);
            if (t < 26) circle(level, from, 6, t / 26.0);
            if (t != 26) return;
            lord.strike();
            burst(level, from, 6, 0.95, 1, 0.45, ParticleTypes.LAVA, BURNS);
            sound(SoundEvents.ANVIL_LAND, 2.4F, 0.5F);
            for (int k = 0; k < 4; k++) burn(from.add(way.yRot((float) (k * Math.PI / 2 + Math.PI / 4)).scale(4.4)), 1.5, 80);
        }

        private void anvils(ServerLevel level, LivingEntity target, int t, int count) {
            boolean many = count > 6;
            if (t == 0) {
                sound(SoundEvents.CHAIN_PLACE, 3, 0.5F);
                for (int k = 0; k < count; k++) spots.add(many && k % 3 > 0 ? around(lord.position(), 2, 13) : around(target.position(), k == 0 ? 0 : 1, k == 0 ? 1 : 4));
            }
            rain(level, t, many ? 4 : 6, 28, 2.6, dust(Blocks.ANVIL), at -> {
                burst(level, at, 2.6, 0.9, 0.4, 0.3, dust(Blocks.ANVIL), slows(30, 1));
                sound(at, SoundEvents.ANVIL_LAND, 1.8F, 0.7F);
            });
        }

        /** Three gutters of melted iron, which stays on the floor. */
        private void pour(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.LAVA_POP, 3, 0.5F);
            for (int k = -1; k <= 1; k++) {
                var path = way.yRot(k * 0.6F);
                if (t < 24) lane(level, from, path, 14, 1.1);
                if (t != 24) continue;
                for (double far = 2; far <= 14; far += 2.4) {
                    var at = floor(from.add(path.scale(far)));
                    level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.2, at.z, 5, 0.6, 0, 0.6, 0);
                    for (var victim : foes(level, at, 1.3, 2)) if (hit.add(victim.getUUID()) && harm(victim, 0.8, 0.2, 0.3, from)) BURNS.accept(victim);
                    burn(at, 1.3, 110);
                }
            }
            if (t == 24) {
                lord.strike();
                sound(SoundEvents.BUCKET_EMPTY_LAVA, 3, 0.6F);
            }
        }

        private void bellows(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.BLAZE_AMBIENT, 2.4F, 0.5F);
            if (t < 22) {
                fan(level, from, way, 11, 0.6);
                return;
            }
            if (t % 5 == 0) sound(SoundEvents.FIRECHARGE_USE, 1.6F, 0.5F);
            for (int k = 0; k < 18; k++) {
                var go = way.yRot((random.nextFloat() - 0.5F) * 1.15F);
                level.sendParticles(ParticleTypes.FLAME, from.x + go.x, from.y + 1 + random.nextDouble() * 0.6, from.z + go.z, 0, go.x, 0, go.z, 0.6 + random.nextDouble() * 0.25);
            }
            if (t % 7 == 0) for (var victim : foes(level, from, 11, 3)) {
                if (victim.position().subtract(from).multiply(1, 0, 1).normalize().dot(way) > Math.cos(0.65) && harm(victim, 0.3, 0.7, 0.05, from)) BURNS.accept(victim);
            }
        }

        /** Most of the floor melts, a piece at a time. */
        private void foundry(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.WARDEN_DIG, 2.4F, 0.5F);
                for (int k = 0; k < 9; k++) spots.add(k == 0 ? floor(target.position()) : around(from, 3, 12));
            }
            rain(level, t, 5, 34, 3.8, null, at -> {
                burst(level, at, 3.8, 0.75, 0.2, 0.5, ParticleTypes.LAVA, BURNS);
                sound(at, SoundEvents.BUCKET_EMPTY_LAVA, 2, 0.6F);
                burn(at, 3.4, 100);
            });
        }
    }

    // ---- the mages: she went to look for something down there, and found it

    static final class Archmage extends Fight {
        private static final double REFUGE = 2.8;

        Archmage(Lord lord) {
            super(lord);
            move("stars", 1, 46, 6, 4, 28, this::stars);
            move("blink", 1, 26, 6, 0, 8, this::blink);
            move("frost", 1, 74, 10, 0, 18, waves(18, 3, 15, 28, 0.55, 0.7, ParticleTypes.SNOWFLAKE, SoundEvents.PLAYER_HURT_FREEZE, slows(60, 2)));
            move("well", 2, 62, 12, 4, 24, this::well);
            move("constellation", 2, 60, 9, 0, 26, this::constellation);
            move("night_sky", 3, 84, 17, 0, 28, this::nightSky);
            move("falling_sky", 3, 104, 14, 0, 28, this::fallingSky);
        }

        private void stars(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) sound(SoundEvents.ILLUSIONER_PREPARE_MIRROR, 2, 1.2F);
            if (t < 16 || (t - 16) % 5 != 0) return;
            lord.strike();
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 3, 0.8F + t / 60F);
            var all = foes(level, lord.position(), 26, 8);
            var after = all.isEmpty() ? target : all.get(random.nextInt(all.size()));
            var going = after.position().subtract(lord.position()).multiply(1, 0, 1).normalize();
            orb(going.yRot((random.nextFloat() - 0.5F) * 2.4F).add(0, 0.3, 0), after);
        }

        @Override
        protected void always(ServerLevel level, LivingEntity target, int phase) {
            fly(level, ParticleTypes.END_ROD, 0.42, victim -> victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0)));
        }

        /** Gone, and what she leaves behind goes off. */
        private void blink(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                var to = room(lord.position().subtract(way.scale(9)), 0, 5);
                if (to != null) vanish(level, to, ParticleTypes.REVERSE_PORTAL);
                sound(SoundEvents.ENDERMAN_TELEPORT, 1.6F, 1.4F);
            }
            circle(level, from, 4.6, t / 20.0);
            if (t != 20) return;
            burst(level, from, 4.6, 0.85, 0.7, 0.5, ParticleTypes.REVERSE_PORTAL, NOTHING);
            sound(from, SoundEvents.AMETHYST_CLUSTER_BREAK, 3, 0.5F);
        }

        private void well(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                spot = floor(target.position());
                sound(spot, SoundEvents.PORTAL_TRIGGER, 1.2F, 1.4F);
            }
            if (t >= 12 && t < 52) pull(level, spot, 13, 0.07, ParticleTypes.PORTAL);
            level.sendParticles(ParticleTypes.SQUID_INK, spot.x, spot.y + 1, spot.z, 3, 0.2, 0.2, 0.2, 0.01);
            circle(level, spot, 4.4, t / 54.0);
            if (t != 54) return;
            lord.strike();
            burst(level, spot, 4.4, 1.2, 0.6, 0.6, ParticleTypes.REVERSE_PORTAL, NOTHING);
            sound(spot, SoundEvents.WARDEN_SONIC_BOOM, 2, 1.2F);
        }

        /** Six stars, and the lines between them. */
        private void constellation(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) for (int k = 0; k < 7; k++) {
                spots.add(floor(from.add(new Vec3(1, 0, 0).yRot(k * 2.4F + random.nextFloat() * 0.5F).scale(5 + random.nextDouble() * 7))));
                if (k == 3) spots.set(3, floor(target.position()));
            }
            int shown = Math.min(spots.size() - 1, t / 5);
            if (t % 5 == 0 && t / 5 <= shown) sound(spots.get(shown), SoundEvents.NOTE_BLOCK_CHIME.value(), 2.4F, 0.7F + shown * 0.15F);
            for (int k = 0; k + 1 <= shown; k++) {
                var way = spots.get(k + 1).subtract(spots.get(k)).multiply(1, 0, 1);
                double length = way.length();
                if (length < 0.5) continue;
                way = way.normalize();
                if (t < 48) lane(level, spots.get(k), way, length, 0.9);
                if (t != 48) continue;
                for (double far = 0; far <= length; far += 0.7) {
                    var at = floor(spots.get(k).add(way.scale(far)));
                    level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.6, at.z, 5, 0.3, 0.6, 0.3, 0.05);
                    for (var victim : foes(level, at, 0.9, 3)) if (hit.add(victim.getUUID())) harm(victim, 1.05, 0.2, 0.5, at);
                }
            }
            if (t == 48) {
                lord.strike();
                sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 3, 0.7F);
            }
        }

        /** Only the light of three lamps keeps the night away. */
        private void nightSky(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.BEACON_DEACTIVATE, 3, 0.5F);
                spots.add(around(target.position(), 3, 6));
                for (int k = 0; k < 2; k++) spots.add(around(from, 4, 11));
                for (var victim : foes(level, from, 24, 8)) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 90, 0));
            }
            if (t < 66 && t % 2 == 0) for (var at : spots) {
                ring(level, ParticleTypes.END_ROD, at, REFUGE);
                level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1 + t % 20 * 0.1, at.z, 1, 0.1, 0.2, 0.1, 0);
            }
            if (t < 66) for (double reach = 4; reach <= 16; reach += 4) circle(level, from, reach, 0);
            if (t != 66) return;
            lord.strike();
            sound(SoundEvents.WITHER_SHOOT, 3, 0.5F);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 0.6, from.z, 600, 8, 0.6, 8, 0.1);
            for (var victim : foes(level, from, 20, 8)) {
                if (spots.stream().noneMatch(at -> flat(at, victim.position()) < REFUGE + 0.3)) harm(victim, 1.5, 0.2, 0.3, from);
            }
        }

        private void fallingSky(ServerLevel level, LivingEntity target, int t) {
            if (t == 0) {
                sound(SoundEvents.EVOKER_PREPARE_SUMMON, 3, 1.2F);
                for (int k = 0; k < 18; k++) spots.add(k % 3 == 0 ? around(target.position(), 0, 3) : around(from, 2, 13));
            }
            rain(level, t, 4, 28, 2.5, ParticleTypes.END_ROD, at -> {
                burst(level, at, 2.5, 0.75, 0.3, 0.4, ParticleTypes.FIREWORK, NOTHING);
                sound(at, SoundEvents.AMETHYST_BLOCK_BREAK, 2.4F, 0.6F);
            });
        }
    }
}
