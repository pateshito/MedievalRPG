package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.networking.DialoguePackets;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.player.Milestones;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Those who hear of the village of a player and come to see it. They walk in from outside, wait by the table for a day
 * and stay if somebody of the village asks them to and there is a bed for them. The more content the people, the sooner
 * others come and the better they are at their trade.
 */
public final class Strangers {
    /** How long they wait, and how long they have to get there on foot. */
    private static final int WAIT = 24_000, WALK = 1_000;
    /** When each began to walk. */
    private static final Map<UUID, Long> WALKING = new HashMap<>();

    private Strangers() {}

    static void onStopped() {
        WALKING.clear();
    }

    static void tick(ServerLevel level, Hold hold, long now) {
        for (var guest : List.copyOf(hold.guests)) {
            if (!(level.getEntity(guest.id()) instanceof Villager one)) {
                if (now > guest.until()) hold.guests.remove(guest);
                continue;
            }
            if (now > guest.until()) {
                goodbye(level, hold, guest, one);
                continue;
            }
            wait(level, hold, one, now);
        }
        // The villages that are asked for more than a day behind start again.
        if (hold.stranger == 0 || hold.stranger - now > 3 * Steward.DAY) hold.stranger = now + 1_200;
        if (now >= hold.stranger && ready(level, hold)) arrive(level, hold, now);
    }

    private static boolean ready(ServerLevel level, Hold hold) {
        long time = Math.floorMod(level.getDayTime(), Steward.DAY);
        if (time > 11_000 || !hold.guests.isEmpty() || level.getGameTime() < hold.weary || hold.people >= hold.rank.most || !hold.has(Kind.HALL)) return false;
        // The first comes to see what there is; the others when there is where to sleep.
        return hold.people == 0 || Steward.free(level, hold) > 0;
    }

    /** What is missing for somebody to come, as a key, or empty. */
    static String waits(ServerLevel level, Hold hold) {
        if (hold.people >= hold.rank.most) return "full";
        if (!hold.has(Kind.HALL)) return "hall";
        if (level.getGameTime() < hold.weary) return "weary";
        return Steward.free(level, hold) == 0 ? "bed" : "";
    }

    static void arrive(ServerLevel level, Hold hold, long now) {
        double soon = 1;
        if (hold.mood >= 60) soon *= 0.75;
        if (hold.mood >= 75) soon *= 0.75;
        if (Steward.staffed(level, hold, Kind.INN)) soon *= 0.6;
        // The first few come one after another.
        if (hold.people < 4) soon *= 0.35;
        hold.stranger = now + (long) (Steward.DAY * soon * (0.8 + level.random.nextDouble() * 0.4));
        var one = send(level, hold, calling(level, hold), skill(level, hold));
        if (one == null) {
            hold.stranger = now + 600;
            return;
        }
        var guest = hold.guests.getLast();
        var text = Component.translatable("hold.medievalrpg.stranger", one.getDisplayName().copy().withStyle(ChatFormatting.WHITE), Component.translatable("character.medievalrpg.races." + MedievalVillagers.identity(one).orElseThrow().race().getPath()),
                Steward.role(guest.calling()), Component.literal(hold.name).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.YELLOW);
        for (var player : Holds.members(level, hold)) {
            player.sendSystemMessage(text);
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 0.7F, 1.2F);
        }
    }

    private static String calling(ServerLevel level, Hold hold) {
        var wanted = new ArrayList<>(Steward.wanted(level, hold));
        if (!wanted.isEmpty() && level.random.nextInt(3) > 0) return wanted.get(level.random.nextInt(wanted.size())).role;
        var all = java.util.Arrays.stream(Kind.values()).filter(kind -> !kind.role.isEmpty() && (kind != Kind.HARBOUR || hold.has(Kind.HARBOUR))).toList();
        return all.get(level.random.nextInt(all.size())).role;
    }

    private static int skill(ServerLevel level, Hold hold) {
        // The better it is spoken of, the better those who come.
        int luck = Math.max(0, level.random.nextInt(100) - Math.min(20, hold.fame / 4));
        if (hold.mood >= 70 && luck < hold.mood - 55) return 3;
        return luck < 10 + Math.max(0, hold.mood - 40) ? 2 : 1;
    }

    /** Somebody sets out for the village; null if there is nowhere to come from. */
    @Nullable
    static Villager send(ServerLevel level, Hold hold, String calling, int skill) {
        var peoples = Townsfolk.peoples(hold.side);
        // Their own people hear of it first.
        peoples.merge(hold.race, 45.0, Double::sum);
        double draw = level.random.nextDouble() * peoples.values().stream().mapToDouble(Double::doubleValue).sum();
        var race = hold.race;
        for (var entry : peoples.entrySet()) {
            draw -= entry.getValue();
            if (draw < 0) {
                race = entry.getKey();
                break;
            }
        }
        return send(level, hold, race, calling, skill);
    }

    @Nullable
    static Villager send(ServerLevel level, Hold hold, net.minecraft.resources.ResourceLocation race, String calling, int skill) {
        var one = Townsfolk.traveller(level, race, hold.center, calling);
        if (one == null) return null;
        var from = road(level, hold, one);
        if (from == null) return null;
        one.moveTo(from.x, from.y, from.z, level.random.nextFloat() * 360, 0);
        long now = level.getGameTime();
        hold.guests.add(new Hold.Guest(one.getUUID(), calling, skill, now + WAIT));
        WALKING.put(one.getUUID(), now);
        if (!level.addFreshEntity(one)) {
            hold.guests.removeLast();
            return null;
        }
        Holds.get(level.getServer()).setDirty();
        return one;
    }

    /** A place at the edge of the village to come from, on the land; or right by the table if there is none. */
    @Nullable
    private static Vec3 road(ServerLevel level, Hold hold, Villager one) {
        for (int tries = 0; tries < 40; tries++) {
            double angle = level.random.nextDouble() * Math.PI * 2, far = 22 + level.random.nextInt(16);
            var column = hold.table.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far));
            if (!level.isPositionEntityTicking(column)) continue;
            var at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (Math.abs(at.getY() - hold.table.getY()) > 14 || !level.getFluidState(at.below()).isEmpty() || !fits(level, at, one)) continue;
            return Vec3.atBottomCenterOf(at);
        }
        return beside(level, hold.table, one);
    }

    private static boolean fits(ServerLevel level, BlockPos at, Villager one) {
        var spot = Vec3.atBottomCenterOf(at);
        return !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.getFluidState(at).isEmpty() && level.noCollision(one, one.getDimensions(one.getPose()).makeBoundingBox(spot));
    }

    /** Somewhere to stand by {@code pos}, under the same roof or, for one too tall for it, outside; or null. */
    @Nullable
    static Vec3 beside(ServerLevel level, BlockPos pos, Villager one) {
        boolean inside = Rooms.roof(level, pos) > 0;
        for (var at : BlockPos.withinManhattan(pos, 4, 2, 4)) if (level.isLoaded(at) && Rooms.roof(level, at) > 0 == inside && fits(level, at, one)) return Vec3.atBottomCenterOf(at);
        if (inside) for (var column : BlockPos.withinManhattan(pos, 10, 0, 10)) {
            if (!level.isLoaded(column)) continue;
            var at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            // Not on top of the house.
            if (at.getY() <= pos.getY() + 1 && pos.getY() - at.getY() <= 14 && fits(level, at, one)) return Vec3.atBottomCenterOf(at);
        }
        return null;
    }

    private static void wait(ServerLevel level, Hold hold, Villager one, long now) {
        if (Townsfolk.talking(one) || one.isSleeping()) return;
        var hall = Holds.village(level, hold).spawn();
        boolean there = one.blockPosition().closerThan(hold.table, 7) || one.blockPosition().closerThan(hall, 5);
        var since = WALKING.get(one.getUUID());
        if (there) {
            WALKING.remove(one.getUUID());
            return;
        }
        Townsfolk.walk(one, one.blockPosition().closerThan(hall, 12) ? hold.table : hall, 0.55F, 2);
        if (since == null) WALKING.put(one.getUUID(), now);
        else if (now - since > WALK) {
            // They have found another way in.
            var spot = beside(level, hold.table, one);
            if (spot != null) one.teleportTo(spot.x, spot.y, spot.z);
            WALKING.remove(one.getUUID());
        }
    }

    private static void goodbye(ServerLevel level, Hold hold, Hold.Guest guest, Villager one) {
        hold.guests.remove(guest);
        Holds.tell(level, hold, Component.translatable("hold.medievalrpg.stranger_left", one.getDisplayName()).withStyle(ChatFormatting.GRAY));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, one.getX(), one.getY() + 0.8, one.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        one.discard();
        Holds.get(level.getServer()).setDirty();
    }

    static void sendAway(ServerLevel level, Hold hold) {
        for (var guest : hold.guests) if (level.getEntity(guest.id()) instanceof Villager one) one.discard();
        hold.guests.clear();
    }

    // ---- talking to them

    /** What {@code player} may ask of {@code one}, besides what may be asked of anybody. */
    public static int offers(ServerPlayer player, Villager one) {
        var host = Townsfolk.host(one);
        if (host != null) return Holds.member(player.serverLevel(), host, player.getUUID()) ? DialoguePackets.SETTLE : 0;
        return Escort.may(player, one) ? DialoguePackets.ESCORT : 0;
    }

    /** What they say, if it is not what anybody would. */
    @Nullable
    public static String lines(Villager one) {
        if (!(one.level() instanceof ServerLevel level)) return null;
        var host = Townsfolk.host(one);
        if (host == null) return Townsfolk.resting(level, one.getUUID()) ? "wounded" : null;
        var hold = Holds.get(level.getServer()).at(host);
        if (hold == null) return null;
        for (var guest : hold.guests) if (guest.id().equals(one.getUUID())) return "guest." + guest.calling();
        return null;
    }

    public static void answer(ServerPlayer player, Villager one, int action) {
        if (action == DialoguePackets.ESCORT) {
            Escort.ask(player, one);
            return;
        }
        var level = player.serverLevel();
        var host = Townsfolk.host(one);
        var hold = Holds.get(player.server).at(host);
        if (hold == null || !hold.member(player.getUUID())) return;
        String why = settle(level, hold, one);
        if (!why.isEmpty()) {
            player.displayClientMessage(Component.translatable("hold.medievalrpg.settle." + why, one.getDisplayName()).withStyle(ChatFormatting.RED), false);
            return;
        }
        Milestones.grant(player, "first_neighbour");
    }

    /** {@code one} stays to live there; the key of why not, or empty. */
    static String settle(ServerLevel level, Hold hold, Villager one) {
        var guest = hold.guests.stream().filter(found -> found.id().equals(one.getUUID())).findFirst().orElse(null);
        if (guest == null) return "gone";
        if (Townsfolk.of(level, hold.center).size() >= hold.rank.most) return "full";
        var beds = Steward.beds(hold, Kind.HOUSE);
        for (var other : Townsfolk.of(level, hold.center)) beds.remove(other.home());
        if (beds.isEmpty()) {
            // The bed may be newer than the last look around.
            Holds.look(level, hold, Integer.MAX_VALUE);
            beds = Steward.beds(hold, Kind.HOUSE);
            for (var other : Townsfolk.of(level, hold.center)) beds.remove(other.home());
            if (beds.isEmpty()) return "bed";
        }
        var bed = beds.entrySet().iterator().next();
        hold.guests.remove(guest);
        WALKING.remove(one.getUUID());
        Townsfolk.welcome(level, one, hold.center, bed.getKey(), bed.getValue());
        var folk = hold.folk(one.getUUID());
        folk.calling = guest.calling();
        folk.skill = guest.skill();
        Steward.arrange(level, hold);
        var text = Component.translatable("hold.medievalrpg.settled", one.getDisplayName(), Component.literal(hold.name).withStyle(ChatFormatting.GOLD));
        hold.tell(level.getDayTime() / Steward.DAY, text);
        Holds.tell(level, hold, text.copy().withStyle(ChatFormatting.GREEN));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, one.getX(), one.getY() + 1, one.getZ(), 16, 0.5, 0.6, 0.5, 0);
        level.playSound(null, one, SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1, 1);
        Holds.get(level.getServer()).setDirty();
        return "";
    }

    /** One saved with the world whom nobody expects any more does not come back; the others go on as they were. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.loadedFromDisk() || !(event.getEntity() instanceof Villager one) || !Townsfolk.guest(one)) return;
        var hold = Holds.get(level.getServer()).at(Townsfolk.host(one));
        if (hold == null || hold.guests.stream().noneMatch(guest -> guest.id().equals(one.getUUID()))) event.setCanceled(true);
        else one.refreshBrain(level);
    }
}
