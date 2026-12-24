package rpg.medievalrpg.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.progression.XpRewards;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;

/**
 * What the arms do. Blows and shots belong to the rider, so that kills give experience and count for quests, but they
 * use the strength of the machine: its chassis, the rider's Intelligence and the skills of the engineer.
 */
public final class RobotArms {
    static final int CLAW_COST = 6;
    private static final int CLAW_INTERVAL = 16;
    private static final double REACH = 4;
    private static final double DIG_REACH = 5.5;
    /** Most logs one cut brings down. */
    private static final int TREE = 48;

    private RobotArms() {}

    /** Uses {@code module} (null for the bare claw) and returns the ticks until it can be used again. */
    static int use(ServerLevel level, SteamRobot robot, ServerPlayer rider, @Nullable RobotModule module) {
        if (module == null) {
            robot.spend(CLAW_COST);
            blow(level, robot, rider, 3, 0.4, 0);
            return CLAW_INTERVAL;
        }
        return switch (module) {
            case IRON_FIST -> {
                robot.spend(robot.cost(module));
                blow(level, robot, rider, 7, 1.1, 1.5);
                robot.playSound(SoundEvents.PISTON_EXTEND, 0.8F, 1.3F);
                yield robot.interval(module, module.interval());
            }
            case SAW -> {
                saw(level, robot, rider, module);
                yield robot.interval(module, module.interval());
            }
            case DRILL -> {
                drill(level, robot, rider, module);
                yield robot.interval(module, robot.chassis().drillInterval);
            }
            case BORER -> {
                drill(level, robot, rider, module);
                yield robot.interval(module, robot.chassis().drillInterval * 3 / 2);
            }
            case MORTAR -> {
                robot.spend(robot.cost(module));
                var shell = new ScrapShot(level, rider, (float) damage(rider, robot, 9));
                shell.load();
                var from = rider.getEyePosition().add(rider.getLookAngle().scale(1.1)).subtract(0, 0.25, 0);
                shell.setPos(from);
                shell.shootFromRotation(rider, rider.getXRot() - 12, rider.getYRot(), 0, 1.1F, 0.5F);
                level.addFreshEntity(shell);
                puff(level, ParticleTypes.LARGE_SMOKE, from, 12, 0.15);
                robot.playSound(SoundEvents.DISPENSER_LAUNCH, 1.2F, 0.4F);
                robot.playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 0.8F, 0.6F);
                yield robot.interval(module, module.interval());
            }
            case TOWER_SHIELD -> {
                robot.spend(robot.cost(module));
                yield module.interval();
            }
            case HARVESTER -> {
                harvest(level, robot, rider, module);
                yield robot.interval(module, module.interval());
            }
            case STEAM_CANNON -> {
                robot.spend(robot.cost(module));
                var shot = new ScrapShot(level, rider, (float) damage(rider, robot, 7));
                if (robot.rank(Specialty.ARTILLERY) >= 3) shot.splash = (float) Specialty.SPLASH;
                var from = rider.getEyePosition().add(rider.getLookAngle().scale(1.1)).subtract(0, 0.25, 0);
                shot.setPos(from);
                shot.shootFromRotation(rider, rider.getXRot(), rider.getYRot(), 0, 2.2F, 0.6F);
                level.addFreshEntity(shot);
                puff(level, ParticleTypes.CLOUD, from, 8, 0.12);
                robot.playSound(SoundEvents.DISPENSER_LAUNCH, 1, 0.6F);
                robot.playSound(SoundEvents.FIRE_EXTINGUISH, 0.4F, 1.3F);
                yield robot.interval(module, module.interval());
            }
            case STEAM_JET -> {
                robot.spend(robot.cost(module));
                jet(level, robot, rider);
                yield robot.interval(module, module.interval());
            }
            default -> CLAW_INTERVAL;
        };
    }

    // ---- fighting

    public static double damage(ServerPlayer rider, SteamRobot robot, double base) {
        double intelligence = Math.max(0, Medievalrpg.progression().effectivePoints(rider, RpgAttribute.INTELLIGENCE));
        return (base + robot.chassis().damage + intelligence * 0.2) * (1 + SkillService.bonus(rider, "robot_damage"))
                * (1 + robot.boost(SteamRobot.Boost.DAMAGE)) * robot.craftedFor();
    }

    /** Whether the machine may hurt {@code target}: not its rider's pets, nor players they could not attack. */
    public static boolean mayHurt(ServerPlayer rider, LivingEntity target) {
        if (target == rider || target == rider.getVehicle() || !target.isAlive() || target instanceof ArmorStand) return false;
        if (target instanceof Player other) return rider.canHarmPlayer(other);
        return !(target instanceof OwnableEntity pet && rider.getUUID().equals(pet.getOwnerUUID()));
    }

    /** A blow of the machine: {@code direct} is the robot or what it shot, and the kill is the rider's. */
    public static void strike(ServerPlayer rider, Entity direct, LivingEntity target, double damage, double knockback) {
        var type = rider.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.PLAYER_ATTACK);
        if (target.hurt(new DamageSource(type, direct, rider), (float) damage) && knockback > 0) {
            var away = target.position().subtract(rider.position()).multiply(1, 0, 1).normalize();
            target.knockback(knockback, -away.x, -away.z);
        }
        rider.setLastHurtMob(target);
    }

    /** Hits what the rider looks at, and the enemies within {@code sweep} of it. */
    private static LivingEntity blow(ServerLevel level, SteamRobot robot, ServerPlayer rider, double base, double knockback, double sweep) {
        var target = lookedAt(level, robot, rider, REACH);
        if (target == null) {
            robot.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 0.7F);
            return null;
        }
        double damage = damage(rider, robot, base);
        strike(rider, robot, target, damage, knockback);
        if (sweep > 0) {
            for (var other : enemies(level, rider, target.getBoundingBox().inflate(sweep, 0.5, sweep))) {
                if (other != target) strike(rider, robot, other, damage * 0.5, knockback * 0.7);
            }
        }
        puff(level, ParticleTypes.CRIT, target.getBoundingBox().getCenter(), 10, 0.3);
        robot.playSound(SoundEvents.IRON_GOLEM_ATTACK, 0.9F, 1);
        return target;
    }

    @Nullable
    private static LivingEntity lookedAt(ServerLevel level, SteamRobot robot, ServerPlayer rider, double range) {
        var eye = rider.getEyePosition();
        var end = eye.add(rider.getLookAngle().scale(range));
        var wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, rider));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        // The rider sits high: a wide margin lets the arms reach what stands at the feet of the machine.
        var hit = ProjectileUtil.getEntityHitResult(level, rider, eye, end, robot.getBoundingBox().inflate(range + 1),
                entity -> entity instanceof LivingEntity living && mayHurt(rider, living), 0.45F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    private static List<LivingEntity> enemies(ServerLevel level, ServerPlayer rider, AABB area) {
        return level.getEntitiesOfClass(LivingEntity.class, area, entity -> isEnemy(rider, entity));
    }

    /** Whether {@code target} is a monster, or something that is after {@code player}. */
    public static boolean isEnemy(ServerPlayer player, LivingEntity target) {
        return mayHurt(player, target) && !(target instanceof Player) && (target instanceof Enemy || target instanceof Mob mob && mob.getTarget() == player);
    }

    private static void jet(ServerLevel level, SteamRobot robot, ServerPlayer rider) {
        var eye = rider.getEyePosition();
        var look = rider.getLookAngle();
        double damage = damage(rider, robot, 2) * 0.5;
        for (var target : enemies(level, rider, robot.getBoundingBox().inflate(5.5))) {
            var to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > 6 || to.normalize().dot(look) < 0.75 || !rider.hasLineOfSight(target)) continue;
            strike(rider, robot, target, damage, 0.15);
            target.igniteForSeconds(3);
        }
        for (int i = 1; i <= 6; i++) {
            var at = eye.add(look.scale(0.9 * i)).subtract(0, 0.2, 0);
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 2, 0.08 * i, 0.06 * i, 0.08 * i, 0.02);
        }
        robot.playSound(SoundEvents.FIRE_EXTINGUISH, 0.35F, 1.5F);
    }

    private static void puff(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, 0.05);
    }

    // ---- working

    @Nullable
    private static BlockHitResult block(ServerLevel level, ServerPlayer rider) {
        var eye = rider.getEyePosition();
        var hit = level.clip(new ClipContext(eye, eye.add(rider.getLookAngle().scale(DIG_REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, rider));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    /**
     * Breaks a block as if the rider did it with {@code tool}, so protections, drops, experience and professions work as
     * always.
     */
    private static boolean dig(ServerPlayer rider, BlockPos pos, ItemStack tool) {
        var held = rider.getMainHandItem();
        rider.getInventory().items.set(rider.getInventory().selected, tool);
        try {
            return rider.gameMode.destroyBlock(pos);
        } finally {
            rider.getInventory().items.set(rider.getInventory().selected, held);
        }
    }

    private static void drill(ServerLevel level, SteamRobot robot, ServerPlayer rider, RobotModule module) {
        var hit = block(level, rider);
        if (hit == null) {
            if (lookedAt(level, robot, rider, REACH) != null) blow(level, robot, rider, 4, 0.2, 0);
            robot.spend(robot.cost(module));
            return;
        }
        var tool = new ItemStack(robot.chassis().drill);
        var face = hit.getDirection();
        int broken = 0, reach = module == RobotModule.BORER ? 2 : 1, depth = robot.rank(Specialty.EXCAVATION) >= 3 ? 2 : 1;
        for (int deep = 0; deep < depth; deep++) {
            var centre = hit.getBlockPos().relative(face, -deep);
            for (int a = -reach; a <= reach; a++) {
                for (int b = -reach; b <= reach; b++) {
                    var pos = switch (face.getAxis()) {
                        case X -> centre.offset(0, a, b);
                        case Y -> centre.offset(a, 0, b);
                        case Z -> centre.offset(a, b, 0);
                    };
                    if (!robot.affords(robot.cost(module))) return;
                    var state = level.getBlockState(pos);
                    if (!digs(level, state, pos, tool)) continue;
                    level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
                    if (dig(rider, pos, tool.copy())) {
                        robot.spend(robot.cost(module));
                        broken++;
                    }
                }
            }
        }
        if (broken == 0) robot.spend(robot.cost(module));
        robot.playSound(SoundEvents.GRINDSTONE_USE, 0.5F, 0.6F);
    }

    /** Stone, ore and earth its metal can dig; never what somebody made with planks, nor chests or machines. */
    private static boolean digs(ServerLevel level, BlockState state, BlockPos pos, ItemStack tool) {
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || state.hasBlockEntity()) return false;
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return true;
        return state.is(BlockTags.MINEABLE_WITH_PICKAXE) && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state));
    }

    private static void saw(ServerLevel level, SteamRobot robot, ServerPlayer rider, RobotModule module) {
        robot.playSound(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 0.7F, 0.6F);
        var target = lookedAt(level, robot, rider, REACH);
        if (target != null) {
            robot.spend(robot.cost(module));
            blow(level, robot, rider, 5, 0.1, 0);
            return;
        }
        var hit = block(level, rider);
        if (hit == null || !level.getBlockState(hit.getBlockPos()).is(BlockTags.LOGS)) {
            robot.spend(robot.cost(module));
            return;
        }
        var kind = level.getBlockState(hit.getBlockPos()).getBlock();
        var open = new ArrayDeque<BlockPos>(List.of(hit.getBlockPos()));
        var seen = new HashSet<BlockPos>(open);
        var tool = new ItemStack(Items.IRON_AXE);
        for (int cut = 0; !open.isEmpty() && cut < TREE && robot.affords(robot.cost(module)); cut++) {
            var pos = open.poll();
            // Never below the cut: the beams under a floor are not part of a tree.
            for (var next : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
                if (level.getBlockState(next).is(kind) && !seen.contains(next)) {
                    var found = next.immutable();
                    seen.add(found);
                    open.add(found);
                }
            }
            if (dig(rider, pos, tool.copy())) robot.spend(robot.cost(module));
        }
    }

    private static void harvest(ServerLevel level, SteamRobot robot, ServerPlayer rider, RobotModule module) {
        var hit = block(level, rider);
        var centre = hit == null ? robot.blockPosition().relative(Direction.fromYRot(robot.getYRot()), 2) : hit.getBlockPos();
        int gathered = 0;
        for (var each : BlockPos.betweenClosed(centre.offset(-2, -1, -2), centre.offset(2, 1, 2))) {
            var state = level.getBlockState(each);
            if (!XpRewards.matureCrop(state) || !level.mayInteract(rider, each)) continue;
            var pos = each.immutable();
            var young = state.getBlock() instanceof CropBlock crop ? crop.getStateForAge(0)
                    : state.getBlock() instanceof NetherWartBlock ? state.setValue(NetherWartBlock.AGE, 0)
                    : state.getBlock() instanceof CocoaBlock ? state.setValue(CocoaBlock.AGE, 0) : null;
            if (young == null || !dig(rider, pos, new ItemStack(Items.IRON_HOE))) continue;
            if (level.getBlockState(pos).isAir() && young.canSurvive(level, pos)) level.setBlockAndUpdate(pos, young);
            gathered++;
        }
        if (gathered > 0) {
            robot.spend(robot.cost(module));
            robot.playSound(SoundEvents.CROP_BREAK, 1, 0.8F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, centre.getX() + 0.5, centre.getY() + 0.6, centre.getZ() + 0.5, 12, 1.6, 0.3, 1.6, 0);
        } else {
            robot.spend(2);
            blow(level, robot, rider, 4, 0.2, 1);
        }
    }

    /** Several shots in a fan, for the skill of the engineer. */
    public static void volley(ServerLevel level, SteamRobot robot, ServerPlayer rider, int shots, double damage) {
        for (int i = 0; i < shots; i++) {
            var shot = new ScrapShot(level, rider, (float) damage);
            shot.setPos(rider.getEyePosition().add(rider.getLookAngle()).subtract(0, 0.25, 0));
            float angle = (i - (shots - 1) / 2F) * 7;
            shot.shootFromRotation(rider, Mth.clamp(rider.getXRot(), -60, 60), rider.getYRot() + angle, 0, 2, 1.5F);
            level.addFreshEntity(shot);
        }
        robot.playSound(SoundEvents.DISPENSER_LAUNCH, 1.2F, 0.5F);
        robot.playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 0.8F, 0.7F);
    }
}
