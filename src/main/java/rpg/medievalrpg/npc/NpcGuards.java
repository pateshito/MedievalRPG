package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import rpg.medievalrpg.robot.ScrapShot;
import rpg.medievalrpg.robot.SteamRobot;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.StarterSettlement;
import rpg.medievalrpg.village.StarterVillagePlan;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Village guards: they patrol by day, fight monsters in the district and arrest wanted players ({@link NpcLaw}).
 * A guard that sees a threat, a resident hurt by a monster or a crime raises an alert for the whole village: every
 * guard within {@value #ALERT_RANGE} blocks of the target joins in, and the other residents run home until the alert
 * has been quiet for {@value #ALERT_TICKS} ticks. They stand in for the iron golems, and each race fights its own way
 * ({@link GuardKit}).
 */
public final class NpcGuards {
    private static final String NEXT_BLOW = "medievalrpg:guard_next_blow";
    private static final double ROBOT_REACH = 1.6, ARROW_SPEED = 1.8;
    /** Ticks until somebody takes the place of a guard who fell. */
    static final int RECRUIT_TICKS = 24_000;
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
        var kit = GuardKit.of(guard);
        kit.issue(guard);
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
            defend(level, guard, kit, threat);
            return;
        }
        if (guard.tickCount % 40 == 0) guard.heal(1);
        if (GuardRobots.rider(guard) && GuardRobots.tend(level, guard, resident)) return;
        patrol(level, guard, resident);
    }

    static void defend(ServerLevel level, Villager guard, GuardKit kit, LivingEntity threat) {
        guard.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
        guard.getLookControl().setLookAt(threat);
        var robot = GuardRobots.ridden(guard);
        var body = robot == null ? guard : robot;
        double gap = body.distanceTo(threat) - (body.getBbWidth() + threat.getBbWidth()) / 2;
        boolean sees = guard.hasLineOfSight(threat);
        double chase = 0.65 * (robot == null ? kit.speed : 1);
        if (robot != null) {
            // Fists up close; scrap from the cannon on the way there.
            if (gap <= ROBOT_REACH && sees) {
                guard.getNavigation().stop();
                if (ready(level, guard, 20)) robot.guardBlow(guard, threat);
                return;
            }
            guard.getNavigation().moveTo(threat, chase);
            if (sees && gap > 5 && gap < 16 && ready(level, guard, 50)) robot.guardShot(guard, threat);
            return;
        }
        if (gap > kit.reach || !sees) {
            guard.getNavigation().moveTo(threat, chase);
            return;
        }
        guard.getNavigation().stop();
        if (!ready(level, guard, kit.interval)) return;
        guard.swing(InteractionHand.MAIN_HAND);
        if (kit == GuardKit.ELF) {
            var arrow = ProjectileUtil.getMobArrow(guard, new ItemStack(Items.ARROW), 1, guard.getMainHandItem());
            // An arrow hurts its base times its speed.
            arrow.setBaseDamage(kit.damage / ARROW_SPEED);
            shoot(level, guard, threat, arrow, (float) ARROW_SPEED);
            guard.playSound(SoundEvents.ARROW_SHOOT, 1, 0.9F + level.random.nextFloat() * 0.3F);
        } else if (kit == GuardKit.GNOME) {
            shoot(level, guard, threat, new ScrapShot(level, guard, kit.damage), 2.2F);
            guard.playSound(SoundEvents.DISPENSER_LAUNCH, 0.7F, 1.5F);
        } else if (threat.hurt(level.damageSources().mobAttack(guard), kit.damage)) {
            if (kit.knockback > 0) threat.knockback(kit.knockback, guard.getX() - threat.getX(), guard.getZ() - threat.getZ());
            if (kit == GuardKit.DARK_ELF && level.random.nextInt(4) == 0) threat.addEffect(new MobEffectInstance(MobEffects.POISON, 60), guard);
        }
    }

    /** Aims {@code shot} at the body of {@code target}, a little over it for the fall. */
    static void shoot(ServerLevel level, Villager guard, LivingEntity target, Projectile shot, float speed) {
        double x = target.getX() - guard.getX(), z = target.getZ() - guard.getZ(), y = target.getY(0.5) - shot.getY();
        shot.shoot(x, y + Math.sqrt(x * x + z * z) * (shot instanceof ScrapShot ? 0.03 : 0.08), z, speed, 3);
        level.addFreshEntity(shot);
    }

    /** Whether enough ticks went by since the last blow; if so, this one counts. */
    private static boolean ready(ServerLevel level, Villager guard, int interval) {
        long now = level.getGameTime();
        if (now < guard.getPersistentData().getLong(NEXT_BLOW)) return false;
        guard.getPersistentData().putLong(NEXT_BLOW, now + interval);
        return true;
    }

    // ---- harm to and by the guards

    /** Golems the villagers called before their guards took over leave the world; those a player built stay. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level && level == level.getServer().overworld()
                && event.getEntity() instanceof IronGolem golem && !golem.isPlayerCreated()
                && Settlements.get(level).containing(golem.blockPosition()).isPresent()) {
            event.setCanceled(true);
        }
    }

    /** An arrow or a blow of a guard never hurts their own people. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof Villager guard && NpcLaw.guard(guard)
                && (event.getEntity() instanceof Villager || event.getEntity() instanceof SteamRobot robot && robot.guarded())) {
            event.setCanceled(true);
        }
    }

    /** Hitting the robot of a guard is hitting the guard. */
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof SteamRobot robot) || !(robot.level() instanceof ServerLevel level) || event.getNewDamage() <= 0
                || robot.guard() == null) return;
        var resident = NpcPopulation.get(level).residents.get(robot.guard().getUUID());
        if (resident == null || !resident.alive) return;
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            NpcLife.changeRelation(level, robot.guard(), player, -8, 20);
            NpcLaw.crime(level, player, resident.village, NpcLaw.ASSAULT, "assault");
        } else if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker instanceof Enemy) {
            alert(level, resident.village, attacker);
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager guard) || !(guard.level() instanceof ServerLevel level) || !NpcLaw.guard(guard)) return;
        GuardRobots.abandon(level, guard);
        var resident = NpcPopulation.get(level).residents.get(guard.getUUID());
        if (resident != null && resident.work != null) NpcPopulation.get(level).recruit(resident.work, level.getGameTime() + RECRUIT_TICKS);
    }

    // ---- the garrison

    /**
     * Brings the barracks of the villages up to the guards its race keeps: all at once the first time, also in villages
     * from before, and from then on one a day in place of those who fall.
     */
    static void recruit(ServerLevel level, NpcPopulation population, Enlister enlister) {
        if (level != level.getServer().overworld()) return;
        var posts = new LinkedHashMap<BlockPos, Garrison>();
        var holders = new HashMap<BlockPos, Integer>();
        var guarded = new HashSet<BlockPos>();
        var inhabited = new HashSet<BlockPos>();
        for (var resident : population.residents.values()) {
            if (resident.alive) inhabited.add(resident.village);
            if (!resident.role.equals("barracks") || resident.work == null) continue;
            guarded.add(resident.village);
            posts.putIfAbsent(resident.work, new Garrison(resident.village, resident.work, resident.workArea, resident.identity.race()));
            if (resident.alive) holders.merge(resident.work, 1, Integer::sum);
        }
        // A village whose barracks found no room, or no guard, posts them at its door or in the square.
        for (var village : Settlements.get(level).all()) {
            if (village.capital() || guarded.contains(village.center) || !inhabited.contains(village.center)) continue;
            var work = village.landmarks().stream().filter(landmark -> landmark.role().equals("barracks")).findFirst()
                    .map(landmark -> landmark.pos()).orElse(village.center);
            posts.putIfAbsent(work, new Garrison(village.center, work, null, village.race));
        }
        long now = level.getGameTime();
        posts.forEach((work, garrison) -> {
            var village = Settlements.get(level).at(garrison.village).orElse(null);
            if (village == null || village.sentry(work) || !level.isPositionEntityTicking(work)) return;
            int missing = GuardKit.of(garrison.race).garrison - holders.getOrDefault(work, 0);
            Long next = population.recruits.get(work.asLong());
            if (missing <= 0) {
                if (next == null) population.recruit(work, now);
                return;
            }
            if (next != null && now < next) return;
            boolean any = false;
            for (int i = 0; i < (next == null ? missing : 1); i++) any |= enlister.enlist(level, garrison);
            if (any) population.recruit(work, now + RECRUIT_TICKS);
        });
    }

    /** Where the guards of a village are posted, and their race. */
    record Garrison(BlockPos village, BlockPos work, int[] workArea, net.minecraft.resources.ResourceLocation race) {}

    /** Brings one more guard for a post into the world; false if there was no room. */
    interface Enlister {
        boolean enlist(ServerLevel level, Garrison garrison);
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
        // Half of them keep the night, and each is at another point of the round.
        int number = Math.floorMod(guard.getUUID().hashCode(), 1_024);
        long time = Math.floorMod(level.getDayTime() + (number % 2 == 0 ? 0 : 12_000), 24_000L);
        // A robot does not go through the door of the barracks.
        boolean atBarracks = (time < 3_000 || time >= 20_000) && GuardRobots.ridden(guard) == null;
        var circuit = StarterSettlement.patrolPoints(level, resident.village);
        int leg = (int) (time / 1_200) + number / 2;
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
            var surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target);
            // Under a mountain or in a cavern the round is at its own height, not at that of the land above.
            if (circuit.isEmpty() || Math.abs(surface.getY() - target.getY()) <= 8) target = surface;
        }
        if (target.distSqr(guard.blockPosition()) > 9) {
            guard.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.5);
        }
    }

    /** For the development aids: a guard of every race in a row to the east, with their work where they stand. */
    public static void parade(ServerLevel level, BlockPos from) {
        for (var kit : GuardKit.values()) {
            var guard = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
            if (guard == null) return;
            var at = from.east(kit.ordinal() * 3);
            var identity = new NpcIdentity("Guard", net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("medievalrpg",
                    kit.name().toLowerCase(java.util.Locale.ROOT)), "curious", false, 30, java.util.Optional.empty());
            guard.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            guard.setData(rpg.medievalrpg.registry.ModAttachments.NPC_IDENTITY, java.util.Optional.of(identity));
            guard.getPersistentData().putString(NpcLife.ROLE, "barracks");
            var resident = new NpcPopulation.Resident(guard.getUUID(), identity, "Parade", true, Long.MAX_VALUE);
            resident.role = "barracks";
            resident.village = from;
            resident.work = at;
            NpcPopulation.get(level).add(resident);
            level.addFreshEntity(guard);
        }
    }
}
