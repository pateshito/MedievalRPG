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
 * guard of the village joins in (in the capital, those within {@value #CAPITAL_RANGE} blocks), and the other residents
 * run home until the alert has been quiet for {@value #ALERT_TICKS} ticks. {@link GuardMarch} gets them there. They stand in for the iron golems, and each race fights its own way
 * ({@link GuardKit}).
 */
public final class NpcGuards {
    private static final String NEXT_BLOW = "medievalrpg:guard_next_blow";
    /** On a shot, whom it is meant for. */
    private static final String AIMED = "medievalrpg:aimed";
    private static final double ROBOT_REACH = 1.6, ARROW_SPEED = 1.8;
    /** Ticks until somebody takes the place of a guard who fell. */
    static final int RECRUIT_TICKS = 24_000;
    /** Ticks more the guards go on after a quiet alert: from the far end of a village it takes a while to come. */
    private static final int PURSUIT_TICKS = 600;
    private static final int PATROL_OFFSET = StarterVillagePlan.PARCEL / 2;
    /** How long a guard stays at each stop of the round, up to twice as much. */
    private static final int REST_TICKS = 60;
    static final int ALERT_TICKS = 600;
    static final int CAPITAL_RANGE = 48;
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

    /** The target of the village's alert while the guards look for it and it is alive, or null. */
    static net.minecraft.world.entity.LivingEntity alertTarget(ServerLevel level, BlockPos village) {
        if (village == null) return null;
        var alert = ALERTS.get(village.asLong());
        if (alert == null) return null;
        if (level.getGameTime() > alert.until() + PURSUIT_TICKS
                || !(level.getEntity(alert.target()) instanceof net.minecraft.world.entity.LivingEntity target)
                || !target.isAlive() || target instanceof net.minecraft.server.level.ServerPlayer player
                && (!NpcLaw.wanted(level, village, player) || rpg.medievalrpg.story.StoryThings.nobody(player))) {
            ALERTS.remove(village.asLong());
            return null;
        }
        return target;
    }

    /** Whether the residents of {@code village} should be indoors because of an alert. */
    public static boolean alerted(ServerLevel level, BlockPos village) {
        return alertTarget(level, village) != null && level.getGameTime() <= ALERTS.get(village.asLong()).until();
    }

    /** The nearest monster in the district, or wanted player, that the guard can see; null if none. */
    static net.minecraft.world.entity.LivingEntity threat(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        var monster = level.getEntitiesOfClass(Mob.class, guard.getBoundingBox().inflate(14),
                mob -> mob.isAlive() && mob instanceof Enemy
                        && StarterSettlement.isWithinDistrict(level, resident.village, mob.blockPosition())
                        && (nearPost(resident, mob) || wholeVillage(level, resident)) && guard.hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
        var outlaw = level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class,
                        guard.getBoundingBox().inflate(14),
                        player -> player.isAlive() && !rpg.medievalrpg.story.StoryThings.nobody(player) && NpcLaw.wanted(level, resident.village, player)
                                && guard.hasLineOfSight(player))
                .stream().min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
        if (monster == null) return outlaw;
        if (outlaw == null) return monster;
        return guard.distanceToSqr(monster) <= guard.distanceToSqr(outlaw) ? monster : outlaw;
    }

    private static boolean nearPost(NpcPopulation.Resident resident, LivingEntity target) {
        return target.blockPosition().distSqr(resident.work) <= 64 * 64;
    }

    /** Whether the guard answers for all of the village. The capital is too large: there each keeps to their part. */
    private static boolean wholeVillage(ServerLevel level, NpcPopulation.Resident resident) {
        return Settlements.get(level).at(resident.village).filter(village -> !village.great()).isPresent();
    }

    /** Whether a guard goes where the alert calls. */
    static boolean answers(ServerLevel level, Villager guard, NpcPopulation.Resident resident, LivingEntity called) {
        if (wholeVillage(level, resident)) {
            return nearPost(resident, called) || StarterSettlement.isWithinDistrict(level, resident.village, called.blockPosition());
        }
        return nearPost(resident, called) && guard.distanceToSqr(called) <= CAPITAL_RANGE * CAPITAL_RANGE;
    }

    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager guard) || !(guard.level() instanceof ServerLevel level)
                || guard.isBaby() || guard.tickCount % 10 != 0
                || !guard.getPersistentData().getString(NpcLife.ROLE).equals("barracks")) return;
        var resident = NpcPopulation.get(level).residents.get(guard.getUUID());
        if (Townsfolk.busy(guard.getUUID())) return;
        if (resident == null || !resident.alive || !resident.adult() || resident.work == null || Townsfolk.resting(level, resident.id)) return;
        act(level, guard, resident);
        GuardMarch.of(guard).settle(level, guard);
    }

    private static void act(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        var kit = GuardKit.of(guard);
        kit.issue(guard);
        var threat = threat(level, guard, resident);
        if (threat != null) {
            alert(level, resident.village, threat);
        } else {
            var called = alertTarget(level, resident.village);
            if (called != null && answers(level, guard, resident, called)) threat = called;
        }
        if (threat != null) {
            defend(level, guard, kit, threat);
            return;
        }
        if (guard.tickCount % 40 == 0) guard.heal(1);
        // Whoever talks to a guard has them standing there; NpcSocial sees to it.
        if (NpcSocial.talking(guard) || guard.isTrading()) return;
        var noise = GuardMarch.of(guard).noise(level);
        if (noise != null) {
            GuardMarch.of(guard).go(level, guard, noise, 3, 0.5, true);
            return;
        }
        if (GuardRobots.rider(guard) && GuardRobots.tend(level, guard, resident)) return;
        patrol(level, guard, resident);
    }

    static void defend(ServerLevel level, Villager guard, GuardKit kit, LivingEntity threat) {
        var march = GuardMarch.of(guard);
        guard.getLookControl().setLookAt(threat);
        var robot = GuardRobots.ridden(guard);
        var body = robot == null ? guard : robot;
        double gap = body.distanceTo(threat) - (body.getBbWidth() + threat.getBbWidth()) / 2;
        boolean sees = guard.hasLineOfSight(threat);
        double chase = 0.65 * (robot == null ? kit.speed : 1);
        if (robot != null) {
            // Fists up close; scrap from the cannon on the way there.
            if (gap <= ROBOT_REACH && sees) {
                march.hold(level, guard);
                if (ready(level, guard, 20)) robot.guardBlow(guard, threat);
                return;
            }
            // Out of reach of the fists but not of the cannon: it shoots from as near as it gets.
            boolean closest = march.atDeadEnd(guard);
            if (sees && closest && gap < 16) march.busy(level);
            march.go(level, guard, threat.blockPosition(), 0, chase, true);
            if (sees && (gap > 5 || closest) && gap < 16 && ready(level, guard, 50)) robot.guardShot(guard, threat);
            return;
        }
        if (gap > kit.reach || !sees) {
            march.go(level, guard, threat.blockPosition(), 0, chase, true);
            return;
        }
        march.hold(level, guard);
        if (!ready(level, guard, kit.interval)) return;
        guard.swing(InteractionHand.MAIN_HAND);
        if (kit == GuardKit.ELF) {
            var arrow = ProjectileUtil.getMobArrow(guard, new ItemStack(Items.ARROW), 1, bow(guard.getMainHandItem()));
            // An arrow hurts its base times its speed.
            arrow.setBaseDamage(kit.damage * might(guard) / ARROW_SPEED);
            shoot(level, guard, threat, arrow, (float) ARROW_SPEED);
            guard.playSound(SoundEvents.ARROW_SHOOT, 1, 0.9F + level.random.nextFloat() * 0.3F);
        } else if (kit == GuardKit.GNOME) {
            shoot(level, guard, threat, new ScrapShot(level, guard, kit.damage * might(guard)), 2.2F);
            guard.playSound(SoundEvents.DISPENSER_LAUNCH, 0.7F, 1.5F);
        } else if (threat.hurt(level.damageSources().mobAttack(guard), kit.damage * might(guard))) {
            if (kit.knockback > 0) threat.knockback(kit.knockback, guard.getX() - threat.getX(), guard.getZ() - threat.getZ());
            if (kit == GuardKit.DARK_ELF && level.random.nextInt(4) == 0) threat.addEffect(new MobEffectInstance(MobEffects.POISON, 60), guard);
        }
    }

    /** The game stops if an arrow comes out of anything but a weapon that shoots. */
    public static ItemStack bow(ItemStack held) {
        return held.getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem ? held : new ItemStack(Items.BOW);
    }

    /** The champion of a village hits half as hard again. */
    private static float might(Villager guard) {
        return guard.getPersistentData().getBoolean(rpg.medievalrpg.stronghold.Foes.CHAMPION_TAG) ? 1.5F : 1;
    }

    /** Aims {@code shot} at the body of {@code target}, a little over it for the fall. */
    static void shoot(ServerLevel level, Villager guard, LivingEntity target, Projectile shot, float speed) {
        double x = target.getX() - guard.getX(), z = target.getZ() - guard.getZ(), y = target.getY(0.5) - shot.getY();
        shot.shoot(x, y + Math.sqrt(x * x + z * z) * (shot instanceof ScrapShot ? 0.03 : 0.08), z, speed, 3);
        shot.getPersistentData().putUUID(AIMED, target.getUUID());
        level.addFreshEntity(shot);
    }

    /** Whether {@code shot}, from a villager, goes past {@code other}: a person or somebody's animal it was not aimed at. */
    public static boolean spares(Projectile shot, net.minecraft.world.entity.Entity other) {
        if (!(shot.getOwner() instanceof Villager) || !shot.getPersistentData().hasUUID(AIMED) || shot.getPersistentData().getUUID(AIMED).equals(other.getUUID())) return false;
        return other instanceof net.minecraft.world.entity.player.Player || other instanceof net.minecraft.world.entity.npc.AbstractVillager
                || other instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID() != null;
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
                && (event.getEntity() instanceof Villager other && (!Siege.defender(other) || Siege.defender(guard)) && !(Siege.defender(guard) && Townsfolk.theirs(other)) || event.getEntity() instanceof SteamRobot robot && robot.guarded())) {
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
            if (resident.present()) inhabited.add(resident.village);
            if (!resident.role.equals("barracks") || resident.work == null) continue;
            guarded.add(resident.village);
            posts.putIfAbsent(resident.work, new Garrison(resident.village, resident.work, resident.workArea, resident.identity.race()));
            if (resident.present()) holders.merge(resident.work, 1, Integer::sum);
        }
        // A village whose barracks found no room, or no guard, posts them at its door or in the square.
        for (var village : Settlements.get(level).all()) {
            if (village.great() || guarded.contains(village.center) || !inhabited.contains(village.center) || Conquest.fallen(level, village.center)) continue;
            var work = village.landmarks().stream().filter(landmark -> landmark.role().equals("barracks")).findFirst()
                    .map(landmark -> landmark.pos()).orElse(village.center);
            posts.putIfAbsent(work, new Garrison(village.center, work, null, village.race));
        }
        long now = level.getGameTime();
        posts.forEach((work, garrison) -> {
            var village = Settlements.get(level).at(garrison.village).orElse(null);
            if (village == null || village.owned() || village.sentry(work) || Conquest.fallen(level, village.center) || !level.isPositionEntityTicking(work)) return;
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
        var post = resident.work;
        if (guard.distanceToSqr(post.getX() + 0.5, guard.getY(), post.getZ() + 0.5) > 1.2) {
            GuardMarch.of(guard).go(level, guard, post, 0, 0.5, true);
            return true;
        }
        GuardMarch.of(guard).hold(level, guard);
        if (level.getNearestPlayer(guard, 8) == null) {
            double dx = post.getX() - village.center.getX(), dz = post.getZ() - village.center.getZ();
            guard.getLookControl().setLookAt(guard.getX() + dx, guard.getEyeY(), guard.getZ() + dz);
        } else guard.getLookControl().setLookAt(level.getNearestPlayer(guard, 8));
        return true;
    }

    private static void patrol(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        if (keepPost(level, guard, resident)) return;
        // Half of them keep the night, and each is at another point of the round.
        int number = Math.floorMod(guard.getUUID().hashCode(), 1_024);
        long time = Math.floorMod(level.getDayTime() + (number % 2 == 0 ? 0 : 12_000), 24_000L);
        var march = GuardMarch.of(guard);
        // A robot does not go through the door of the barracks.
        if ((time < 3_000 || time >= 20_000) && GuardRobots.ridden(guard) == null) {
            march.stop = null;
            // Off duty: to bed if they have one and it is time, or else to the barracks.
            var brain = guard.getBrain();
            if (guard.isSleeping() || brain.isActive(net.minecraft.world.entity.schedule.Activity.REST)
                    && brain.hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME)) return;
            if (level.hasChunkAt(resident.work) && resident.work.distSqr(guard.blockPosition()) > 9) {
                march.go(level, guard, resident.work, 2, 0.5, true);
            }
            return;
        }
        if (level.getGameTime() < march.restUntil) return;
        if (march.stop == null) {
            var round = GuardMarch.round(level, resident.village);
            march.leg = march.leg < 0 ? number : march.leg + 1;
            march.stop = round.isEmpty() ? switch (march.leg % 4) {
                case 0 -> resident.village.offset(-PATROL_OFFSET, 0, -PATROL_OFFSET);
                case 1 -> resident.village.offset(PATROL_OFFSET, 0, -PATROL_OFFSET);
                case 2 -> resident.village.offset(PATROL_OFFSET, 0, PATROL_OFFSET);
                default -> resident.village.offset(-PATROL_OFFSET, 0, PATROL_OFFSET);
            } : round.get(march.leg % round.size());
            if (!level.hasChunkAt(march.stop)) {
                march.stop = null;
                return;
            }
            var surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, march.stop);
            // Under a mountain or in a cavern the round is at its own height, not at that of the land above; nor does it
            // go over the roof of a door.
            int apart = march.leg % Math.max(1, round.size()) < StarterSettlement.patrolPoints(level, resident.village).size() ? 8 : 2;
            if (round.isEmpty() || Math.abs(surface.getY() - march.stop.getY()) <= apart) march.stop = surface;
        }
        if (!level.hasChunkAt(march.stop)) {
            march.stop = null;
        } else {
            var step = march.go(level, guard, march.stop, 3, 0.5, false);
            if (step == GuardMarch.Step.WALKING) return;
            march.stop = null;
            // A look around, and on to the next.
            if (step != GuardMarch.Step.ASTRAY) march.restUntil = level.getGameTime() + REST_TICKS + level.random.nextInt(REST_TICKS);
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
