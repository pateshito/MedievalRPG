package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.stronghold.Renegade;

import java.util.Comparator;
import java.util.UUID;

/** The guards of a player's village who go along with one of its lords: they walk behind them, fight what they fight and go home when they are told to. */
public final class Escorts {
    private static final String LEADER = "medievalrpg:escorts";
    /** Beyond this they catch up at once, like a dog would. */
    private static final double FAR = 26, SIGHT = 13;

    private Escorts() {}

    @Nullable
    public static UUID leader(Villager guard) {
        var tag = guard.getPersistentData();
        return tag.hasUUID(LEADER) ? tag.getUUID(LEADER) : null;
    }

    public static void follow(ServerLevel level, Villager guard, ServerPlayer leader) {
        if (guard.isSleeping()) guard.stopSleeping();
        guard.stopRiding();
        GuardRobots.abandon(level, guard);
        guard.getPersistentData().putUUID(LEADER, leader.getUUID());
        Townsfolk.busy(guard.getUUID(), true);
    }

    /** They go back to their post, however far it is. */
    public static void home(ServerLevel level, Villager guard) {
        guard.getPersistentData().remove(LEADER);
        Townsfolk.busy(guard.getUUID(), false);
        guard.getNavigation().stop();
        var resident = NpcPopulation.get(level).residents.get(guard.getUUID());
        if (resident == null) return;
        var post = resident.work != null ? resident.work : resident.home != null ? resident.home : resident.village;
        if (post.closerThan(guard.blockPosition(), 48)) return;
        // Part of the world has to be there to receive them.
        var chunk = new ChunkPos(post);
        level.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, chunk, 1, guard.getId());
        level.getChunk(chunk.x, chunk.z);
        level.sendParticles(ParticleTypes.CLOUD, guard.getX(), guard.getY() + 0.8, guard.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        var spot = Kinfolk.spot(level, post, guard);
        guard.teleportTo(spot.x, spot.y, spot.z);
    }

    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager guard) || (guard.tickCount + guard.getId()) % 10 != 0 || !(guard.level() instanceof ServerLevel level) || !guard.getPersistentData().hasUUID(LEADER)) return;
        Townsfolk.busy(guard.getUUID(), true);
        var leader = level.getServer().getPlayerList().getPlayer(guard.getPersistentData().getUUID(LEADER));
        if (leader == null || leader.level() != level || !leader.isAlive() || !guard.getPersistentData().getString(NpcLife.ROLE).equals("barracks")) {
            home(level, guard);
            return;
        }
        var kit = GuardKit.of(guard);
        kit.issue(guard);
        if (guard.tickCount % 40 < 10) guard.heal(1);
        double far = guard.distanceTo(leader);
        if (far > FAR) {
            var at = catchUp(level, guard, leader);
            if (at != null) {
                guard.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                return;
            }
        }
        var threat = threat(level, guard, leader);
        if (threat != null) NpcGuards.defend(level, guard, kit, threat);
        else if (NpcSocial.talking(guard) || guard.isTrading()) return;
        else if (far > 4.5) GuardMarch.of(guard).go(level, guard, leader.blockPosition(), 3, far > 9 ? 0.85 : 0.65, true);
        else GuardMarch.of(guard).hold(level, guard);
        GuardMarch.of(guard).settle(level, guard);
    }

    @Nullable
    private static BlockPos catchUp(ServerLevel level, Villager guard, ServerPlayer leader) {
        // Not while they fly, swim or fall.
        if (!leader.onGround()) return null;
        for (int tries = 0; tries < 12; tries++) {
            var at = Conquest.ground(level, leader.blockPosition().offset(level.random.nextInt(7) - 3, 0, level.random.nextInt(7) - 3), 2);
            if (at != null && level.noCollision(guard, guard.getBoundingBox().move(at.getBottomCenter().subtract(guard.position())))) return at;
        }
        return null;
    }

    @Nullable
    private static LivingEntity threat(ServerLevel level, Villager guard, ServerPlayer leader) {
        for (var one : new LivingEntity[]{leader.tickCount - leader.getLastHurtByMobTimestamp() < 200 ? leader.getLastHurtByMob() : null, leader.tickCount - leader.getLastHurtMobTimestamp() < 200 ? leader.getLastHurtMob() : null}) {
            if (one != null && one.level() == level && one.distanceToSqr(guard) < 20 * 20 && mayHurt(guard, leader, one)) return one;
        }
        return level.getEntitiesOfClass(Mob.class, guard.getBoundingBox().inflate(SIGHT, 6, SIGHT), mob -> mob.isAlive() && (mob.getTarget() == leader || mob instanceof Enemy && !(mob instanceof NeutralMob) && !(mob instanceof Renegade soldier && soldier.isAlliedTo(leader)))
                && mayHurt(guard, leader, mob) && guard.hasLineOfSight(mob)).stream().min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
    }

    private static boolean mayHurt(Villager guard, ServerPlayer leader, LivingEntity one) {
        if (one == guard || !one.isAlive() || one instanceof net.minecraft.world.entity.decoration.ArmorStand || one instanceof net.minecraft.world.entity.player.Player) return false;
        if (one instanceof AbstractVillager) return one instanceof Villager other && Siege.defender(other);
        return !(one instanceof OwnableEntity pet && pet.getOwnerUUID() != null);
    }
}
