package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import rpg.medievalrpg.village.StarterVillagePlan;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import rpg.medievalrpg.village.StarterSettlement;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Village guards: they patrol by day, fight monsters in the district and arrest wanted players ({@link NpcLaw}).
 * A guard that sees a threat, a resident hurt by a monster or a crime raises an alert for the whole village: every
 * guard within {@value #ALERT_RANGE} blocks of the target joins in, and the other residents run home until the alert
 * has been quiet for {@value #ALERT_TICKS} ticks.
 */
public final class NpcGuards {
    private static final String ISSUED_EQUIPMENT = "medievalrpg:guard_equipment_issued";
    private static final int PATROL_OFFSET = StarterVillagePlan.PARCEL / 2;
    static final int ALERT_TICKS = 600;
    static final int ALERT_RANGE = 48;
    /** Alerts by village, kept in memory: an alert that outlives a restart would only send people home for nothing. */
    private static final Map<Long, Alert> ALERTS = new HashMap<>();

    record Alert(UUID target, long until) {}

    private NpcGuards() {}

    /** Raises or renews the alert of {@code village} against {@code target}. */
    public static void alert(ServerLevel level, BlockPos village, net.minecraft.world.entity.LivingEntity target) {
        if (village == null || target == null) return;
        ALERTS.put(village.asLong(), new Alert(target.getUUID(), level.getGameTime() + ALERT_TICKS));
    }

    static void clearAlert(ServerLevel level, BlockPos village, UUID target) {
        var alert = ALERTS.get(village.asLong());
        if (alert != null && alert.target().equals(target)) ALERTS.remove(village.asLong());
    }

    /** The target of the village's alert while it lasts and is alive, or null. */
    static net.minecraft.world.entity.LivingEntity alertTarget(ServerLevel level, BlockPos village) {
        if (village == null) return null;
        var alert = ALERTS.get(village.asLong());
        if (alert == null) return null;
        if (level.getGameTime() > alert.until()
                || !(level.getEntity(alert.target()) instanceof net.minecraft.world.entity.LivingEntity target)
                || !target.isAlive() || target instanceof net.minecraft.server.level.ServerPlayer player
                && !NpcLaw.wanted(level, village, player)) {
            ALERTS.remove(village.asLong());
            return null;
        }
        return target;
    }

    /** Whether the residents of {@code village} should be indoors because of an alert. */
    public static boolean alerted(ServerLevel level, BlockPos village) {
        return alertTarget(level, village) != null;
    }

    /** The nearest monster in the district, or wanted player, that the guard can see; null if none. */
    static net.minecraft.world.entity.LivingEntity threat(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        var monster = level.getEntitiesOfClass(Mob.class, guard.getBoundingBox().inflate(14),
                mob -> mob.isAlive() && mob instanceof Enemy
                        && StarterSettlement.isWithinDistrict(level, resident.village, mob.blockPosition())
                        && mob.blockPosition().distSqr(resident.work) <= 64 * 64 && guard.hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
        var outlaw = level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class,
                        guard.getBoundingBox().inflate(14),
                        player -> player.isAlive() && NpcLaw.wanted(level, resident.village, player)
                                && guard.hasLineOfSight(player))
                .stream().min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
        if (monster == null) return outlaw;
        if (outlaw == null) return monster;
        return guard.distanceToSqr(monster) <= guard.distanceToSqr(outlaw) ? monster : outlaw;
    }

    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager guard) || !(guard.level() instanceof ServerLevel level)
                || guard.isBaby() || guard.tickCount % 10 != 0
                || !guard.getPersistentData().getString(NpcLife.ROLE).equals("barracks")) return;
        var resident = NpcPopulation.get(level).residents.get(guard.getUUID());
        if (resident == null || !resident.alive || !resident.adult() || resident.work == null) return;
        if (!guard.getPersistentData().getBoolean(ISSUED_EQUIPMENT)) {
            if (guard.getMainHandItem().isEmpty()) {
                guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                guard.setDropChance(EquipmentSlot.MAINHAND, 0);
            }
            guard.getPersistentData().putBoolean(ISSUED_EQUIPMENT, true);
        }
        var threat = threat(level, guard, resident);
        if (threat != null) {
            alert(level, resident.village, threat);
        } else {
            var called = alertTarget(level, resident.village);
            if (called != null && guard.distanceToSqr(called) <= ALERT_RANGE * ALERT_RANGE
                    && called.blockPosition().distSqr(resident.work) <= 64 * 64) {
                threat = called;
            }
        }
        if (threat != null) {
            defend(level, guard, threat);
        } else {
            patrol(level, guard, resident);
        }
    }

    private static void defend(ServerLevel level, Villager guard, net.minecraft.world.entity.LivingEntity threat) {
        guard.getLookControl().setLookAt(threat);
        if (guard.distanceToSqr(threat) > 5) {
            guard.getNavigation().moveTo(threat, 0.65);
        } else {
            guard.getNavigation().stop();
            if (guard.tickCount % 20 == 0) {
                var weapon = guard.getMainHandItem();
                guard.swing(InteractionHand.MAIN_HAND);
                if (threat.hurt(level.damageSources().mobAttack(guard), weapon.is(Items.IRON_SWORD) && !rpg.medievalrpg.item.Unusable.is(weapon) ? 6 : 2)) {
                    weapon.hurtAndBreak(1, guard, EquipmentSlot.MAINHAND);
                }
            }
        }
    }

    /** A sentry of the capital keeps to its post, looking away from the centre; true if the guard is one. */
    private static boolean keepPost(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        var village = rpg.medievalrpg.village.Settlements.get(level).at(resident.village).orElse(null);
        if (village == null || !village.sentry(resident.work)) return false;
        guard.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
        var post = resident.work;
        if (guard.distanceToSqr(post.getX() + 0.5, guard.getY(), post.getZ() + 0.5) > 1.2) {
            guard.getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.5);
            return true;
        }
        guard.getNavigation().stop();
        if (level.getNearestPlayer(guard, 8) == null) {
            double dx = post.getX() - village.center.getX(), dz = post.getZ() - village.center.getZ();
            guard.getLookControl().setLookAt(guard.getX() + dx, guard.getEyeY(), guard.getZ() + dz);
        } else guard.getLookControl().setLookAt(level.getNearestPlayer(guard, 8));
        return true;
    }

    private static void patrol(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        if (keepPost(level, guard, resident)) return;
        if (guard.tickCount % 40 != 0) return;
        long time = Math.floorMod(level.getDayTime(), 24_000L);
        boolean atBarracks = time < 3_000 || time >= 20_000;
        var circuit = StarterSettlement.patrolPoints(level, resident.village);
        int leg = (int) (time / 1_200);
        BlockPos target;
        if (atBarracks) {
            target = resident.work;
        } else if (!circuit.isEmpty()) {
            target = circuit.get(leg % circuit.size());
        } else {
            target = switch (leg % 4) {
            case 0 -> resident.village.offset(-PATROL_OFFSET, 0, -PATROL_OFFSET);
            case 1 -> resident.village.offset(PATROL_OFFSET, 0, -PATROL_OFFSET);
            case 2 -> resident.village.offset(PATROL_OFFSET, 0, PATROL_OFFSET);
            default -> resident.village.offset(-PATROL_OFFSET, 0, PATROL_OFFSET);
            };
        }
        if (!level.hasChunkAt(target)) return;
        if (!atBarracks) {
            target = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target);
        }
        if (target.distSqr(guard.blockPosition()) > 9) {
            guard.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.5);
        }
    }
}
