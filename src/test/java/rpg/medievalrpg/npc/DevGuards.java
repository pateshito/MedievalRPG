package rpg.medievalrpg.npc;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.StarterSettlement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * With MEDIEVALRPG_BENCH_GUARDS=race a dedicated server builds the starting village of that race, follows its guards on
 * their round and then raises the alert at the doors of its buildings, one after another. It logs how far they walked, how long they
 * stood still and how long they took to come, as lines with GUARDS, and stops.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID)
public final class DevGuards {
    private static final String RACE = System.getenv("MEDIEVALRPG_BENCH_GUARDS");
    private static final int SETTLE = 600, ROUND = 3_600, PATIENCE = 1_200, ALARMS = 10;

    private static final class Trail {
        Vec3 at;
        double walked;
        int still, longest, jumps;
    }

    private static final Map<UUID, Trail> TRAILS = new HashMap<>();
    private static final List<BlockPos> DOORS = new ArrayList<>();
    private static Settlement village;
    private static Husk enemy;
    private static int ticks = -100, alarm, waited, came;
    private static long begun;

    private DevGuards() {}

    private static void say(String line, Object... values) {
        LogUtils.getLogger().info("GUARDS {}", line.formatted(values));
    }

    @SubscribeEvent
    static void after(ServerTickEvent.Post event) {
        if (RACE == null || !event.getServer().isDedicatedServer()) return;
        var level = event.getServer().overworld();
        var race = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, RACE);
        if (ticks < 0) {
            if (++ticks == 0) StarterSettlement.requestStarter(level, race);
            return;
        }
        if (village == null) {
            if (StarterSettlement.preparing(level, race)) return;
            village = Settlements.get(level).starter(race).orElseThrow();
            int reach = (village.radius() >> 4) + 1;
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) level.setChunkForced((village.center.getX() >> 4) + x, (village.center.getZ() >> 4) + z, true);
            }
            var marks = village.landmarks();
            for (int i = 0; i < Math.min(ALARMS, marks.size()); i++) DOORS.add(marks.get(i * marks.size() / Math.min(ALARMS, marks.size())).pos());
            level.setDayTime(3_500);
            event.getServer().tickRateManager().requestGameToSprint(10_000_000);
            begun = System.nanoTime();
            return;
        }
        ticks++;
        if (ticks < SETTLE) return;
        if (ticks == SETTLE) say("%d guards in a village of radius %d", guards(level).size(), village.radius());
        if (ticks <= SETTLE + ROUND) {
            for (var guard : guards(level)) follow(guard);
            if (ticks == SETTLE + ROUND) {
                TRAILS.values().forEach(trail -> say("round: walked %.0f blocks, longest still %d ticks, %d jumps", trail.walked, trail.longest, trail.jumps));
                say("%.1f ms a tick", (System.nanoTime() - begun) / 1e6 / ticks);
            }
            return;
        }
        if (enemy == null) {
            if (alarm == DOORS.size()) {
                say("came to %d of %d alarms; %.1f ms a tick", came, alarm, (System.nanoTime() - begun) / 1e6 / ticks);
                event.getServer().halt(false);
                alarm++;
                return;
            }
            if (alarm > DOORS.size()) return;
            enemy = EntityType.HUSK.create(level);
            enemy.setNoAi(true);
            enemy.setPersistenceRequired();
            enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1_000);
            enemy.setHealth(1_000);
            enemy.moveTo(inside(level, DOORS.get(alarm)));
            level.addFreshEntity(enemy);
            // Called once, as by a neighbour who saw a thief.
            NpcGuards.alert(level, village.center, enemy);
            waited = 0;
            return;
        }
        waited++;
        boolean hit = enemy.getHealth() < 1_000;
        if (!hit && waited < PATIENCE) return;
        if (hit) came++;
        say("alarm %d at %s: %s after %d ticks; guards at %s", alarm, enemy.blockPosition().toShortString(), hit ? "came" : "NOBODY", waited,
                guards(level).stream().map(guard -> "%.0f%s at %s".formatted(guard.distanceTo(enemy), guard.isPassenger() ? " riding" : " on foot", guard.blockPosition().toShortString())).toList());
        NpcGuards.clearAlert(level, village.center, enemy.getUUID());
        enemy.discard();
        enemy = null;
        alarm++;
    }

    /** What befell a guard or its robot, which nobody should have hurt here. */
    @SubscribeEvent
    static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (RACE == null || !(event.getEntity() instanceof Villager guard) || !NpcLaw.guard(guard)) return;
        say("a guard died of %s at %s, tick %d%s", event.getSource().getMsgId(), guard.blockPosition().toShortString(), ticks, guard.isPassenger() ? " riding" : "");
    }

    /** Behind the door, where the bed or the chest would be: the free spot under a roof that is farthest from the street. */
    private static Vec3 inside(ServerLevel level, BlockPos door) {
        BlockPos best = door;
        double far = -1;
        for (var pos : BlockPos.withinManhattan(door, 3, 0, 3)) {
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()
                    || !level.getBlockState(pos.below()).isSolid()) continue;
            double distance = pos.distSqr(village.center);
            if (distance > far) {
                far = distance;
                best = pos.immutable();
            }
        }
        return Vec3.atBottomCenterOf(best);
    }

    private static List<Villager> guards(ServerLevel level) {
        var guards = new ArrayList<Villager>();
        for (var resident : NpcPopulation.get(level).living) {
            if (resident.role.equals("barracks") && resident.village.equals(village.center)
                    && level.getEntity(resident.id) instanceof Villager guard) guards.add(guard);
        }
        return guards;
    }

    private static void follow(Villager guard) {
        Entity body = guard.getVehicle() == null ? guard : guard.getVehicle();
        var trail = TRAILS.computeIfAbsent(guard.getUUID(), key -> new Trail());
        if (trail.at != null) {
            double moved = body.position().distanceTo(trail.at);
            if (moved > 3) trail.jumps++;
            else trail.walked += moved;
            trail.still = moved < 0.01 ? trail.still + 1 : 0;
            if (trail.still % 200 == 199) say("still %d at %s (%s), ground %s", trail.still, body.position(), body.getType().toShortString(), body.onGround());
            trail.longest = Math.max(trail.longest, trail.still);
        }
        trail.at = body.position();
    }
}
