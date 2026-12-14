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

public final class NpcGuards {
    private static final String ISSUED_EQUIPMENT = "medievalrpg:guard_equipment_issued";
    private static final int PATROL_OFFSET = StarterVillagePlan.PARCEL / 2;

    private NpcGuards() {}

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
        var threat = level.getEntitiesOfClass(Mob.class, guard.getBoundingBox().inflate(14),
                mob -> mob.isAlive() && mob instanceof Enemy
                        && StarterSettlement.isWithinDistrict(level, resident.village, mob.blockPosition())
                        && mob.blockPosition().distSqr(resident.work) <= 64 * 64 && guard.hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
        if (threat != null) {
            defend(level, guard, threat);
        } else {
            patrol(level, guard, resident);
        }
    }

    private static void defend(ServerLevel level, Villager guard, Mob threat) {
        guard.getLookControl().setLookAt(threat);
        if (guard.distanceToSqr(threat) > 5) {
            guard.getNavigation().moveTo(threat, 0.65);
        } else {
            guard.getNavigation().stop();
            if (guard.tickCount % 20 == 0) {
                var weapon = guard.getMainHandItem();
                guard.swing(InteractionHand.MAIN_HAND);
                if (threat.hurt(level.damageSources().mobAttack(guard), weapon.is(Items.IRON_SWORD) ? 6 : 2)) {
                    weapon.hurtAndBreak(1, guard, EquipmentSlot.MAINHAND);
                }
            }
        }
    }

    private static void patrol(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        if (guard.tickCount % 40 != 0) return;
        long time = Math.floorMod(level.getDayTime(), 24_000L);
        boolean atBarracks = time < 3_000 || time >= 20_000;
        var circuit = StarterSettlement.patrolPoints(level);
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
