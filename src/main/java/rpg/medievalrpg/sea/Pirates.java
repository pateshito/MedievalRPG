package rpg.medievalrpg.sea;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.NpcLifeSettings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Those who rob whoever sails the deep sea. A bell is heard, a black sail comes out of the mist and gives chase; they fire,
 * come alongside, throw their hooks and board. Without their captain they give up, and what they have in the hold is for the taking.
 */
public final class Pirates {
    private static final int SHIPS = 8, FAR = 175;
    /** Seconds each ship has been out at deep sea since it last met any, and when it will meet the next. */
    private static final Map<UUID, int[]> OUT = new HashMap<>();

    private Pirates() {}

    // ---- when they come

    static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) return;
        int minutes = NpcLifeSettings.PIRATE_MINUTES.get();
        if (minutes == 0 || level.getDifficulty() == Difficulty.PEACEFUL) return;
        for (var ship : Ships.all(level)) {
            if (ship.hull() == null || ship.pirate() || Math.abs(ship.pace()) < 0.05F || ship.sinking() >= 0 || !level.getBiome(ship.blockPosition()).is(BiomeTags.IS_DEEP_OCEAN)) continue;
            if (sailors(ship).isEmpty() || Ships.all(level).stream().anyMatch(other -> other.pirate() && other.position().distanceToSqr(ship.position()) < 400 * 400)) continue;
            var out = OUT.computeIfAbsent(ship.hull().id, key -> new int[]{0, (int) (minutes * 60 * (0.6 + level.random.nextDouble() * 0.8))});
            // At night they see without being seen.
            out[0] += level.isNight() ? 2 : 1;
            if (out[0] < out[1]) continue;
            if (come(level, ship, level.isNight() && level.random.nextInt(3) > 0) != null) OUT.remove(ship.hull().id);
            else out[0] -= 30;
        }
    }

    static void onStopped() {
        OUT.clear();
    }

    /** The players on {@code ship}. */
    static List<ServerPlayer> sailors(Ship ship) {
        var found = new ArrayList<ServerPlayer>();
        for (var player : ((ServerLevel) ship.level()).players()) if (player.isAlive() && !player.isSpectator() && Ships.under(player) == ship) found.add(player);
        return found;
    }

    /** Whether {@code player} has pirates after them. */
    public static boolean around(ServerPlayer player) {
        for (var ship : Ships.all(player.level())) if (ship.crew != null && !ship.crew.beaten && ship.sinking() < 0 && ship.position().distanceToSqr(player.position()) < 110 * 110 && ship.crew.prey != null) return true;
        return false;
    }

    /** How it goes for them, for those who try things out. */
    public static String tells(Ship ship) {
        var crew = ship.crew;
        if (crew == null) return "nobody";
        return crew.does + (crew.beaten ? " beaten" : "") + " " + (crew.prey == null ? "no prey" : BlockPos.containing(crew.prey.toLocal(ship.position())).toShortString() + " health " + (int) crew.prey.health()) + " hands " + crew.hands.size() + " volleys " + crew.volleys + " own " + (int) ship.health();
    }

    /** Pirates after {@code prey}, as many as it is worth; null if there is no water for them. */
    @Nullable
    public static Ship come(ServerLevel level, Ship prey, boolean cursed) {
        int chance = level.random.nextInt(100);
        var kind = switch (prey.kind()) {
            case SLOOP -> chance < 75 ? ShipKind.SLOOP : ShipKind.CARAVEL;
            case CARAVEL -> chance < 25 ? ShipKind.SLOOP : chance < 85 ? ShipKind.CARAVEL : ShipKind.GALLEON;
            case GALLEON -> chance < 50 ? ShipKind.CARAVEL : ShipKind.GALLEON;
        };
        return come(level, prey, kind, cursed);
    }

    @Nullable
    public static Ship come(ServerLevel level, Ship prey, ShipKind kind, boolean cursed) {
        var hull = new Hull(UUID.randomUUID(), null, kind);
        var trial = SeaThings.SHIP.get().create(level);
        if (trial == null) return null;
        trial.become(hull);
        for (int k = 0; k < 40; k++) {
            // From ahead more often than from behind.
            double turn = level.random.nextGaussian() * 75, far = 105 - k * 1.2 + level.random.nextInt(12);
            var at = prey.position().add(Ship.turn(new Vec3(0, 0, far), prey.getYRot() + (float) turn));
            var pos = BlockPos.containing(at);
            if (!level.isLoaded(pos)) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - 1;
            if (!level.getFluidState(pos.atY(top)).is(FluidTags.WATER)) continue;
            at = new Vec3(at.x, top + 1, at.z);
            float yaw = heading(prey.position().subtract(at));
            if (trial.fits(at, yaw)) return launch(level, hull, at, yaw, prey, cursed);
        }
        return null;
    }

    static float heading(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    /** Puts the ship and all its crew in the water. */
    static Ship launch(ServerLevel level, Hull hull, Vec3 at, float yaw, @Nullable Ship prey, boolean cursed) {
        var random = level.random;
        // Never slower than they have to be to get there.
        hull.better[Hull.CANVAS] = prey == null || prey.hull() == null ? 1 : Math.min(Hull.BEST, prey.hull().better[Hull.CANVAS] + (prey.kind().speed > hull.kind.speed ? 1 : 0));
        if (prey != null && prey.hull() != null) for (int what : new int[]{Hull.PLANKING, Hull.BATTERY}) hull.better[what] = random.nextInt(prey.hull().better[what] + 1);
        hull.health = hull.most();
        var ship = SeaThings.SHIP.get().create(level);
        var crew = new Crew(random.nextInt(SHIPS), prey, cursed);
        ship.crew = crew;
        ship.become(hull);
        ship.moveTo(at.x, at.y, at.z, yaw, 0);
        ship.turnTo(yaw);
        level.addFreshEntity(ship);
        fill(level, hull, at);
        var footing = ship.shape().footing();
        var spots = ship.shape().plan.crew();
        for (int k = 0; k < hull.kind.crew; k++) {
            boolean leads = k == 0;
            var one = (leads ? SeaThings.PIRATE_CAPTAIN : SeaThings.PIRATE).get().create(level);
            if (one == null) continue;
            one.enlist(random, cursed, k % 3 == 2);
            // The captain has the wheel; the others are wherever the plan says there is somebody, or by the guns.
            var spot = leads || spots.isEmpty() ? BlockPos.containing(ship.stand()) : k <= spots.size() ? spots.get(k - 1) : BlockPos.containing(footing.spot(random.nextInt(footing.size())));
            one.sign(ship, spot);
            var to = ship.toWorld(leads ? ship.stand() : Vec3.atLowerCornerOf(spot));
            one.moveTo(to.x, to.y + 0.05, to.z, yaw, 0);
            one.setYHeadRot(yaw);
            level.addFreshEntity(one);
            crew.hands.add(one);
            if (leads) crew.captain = one;
        }
        ship.setSails(3);
        return ship;
    }

    private static void fill(ServerLevel level, Hull hull, Vec3 at) {
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "chests/sea/pirate_" + hull.kind.getSerializedName())));
        table.fill(hull.hold, new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).create(LootContextParamSets.CHEST), level.random.nextLong());
    }

    /** A captain has fallen: those of their ship give up. */
    static void beaten(Pirate captain, DamageSource source) {
        var ship = captain.home();
        if (ship != null && ship.crew != null) ship.crew.surrender(ship);
        for (var player : ((ServerLevel) captain.level()).players()) if (player == source.getEntity() || player.distanceToSqr(captain) < 24 * 24) rpg.medievalrpg.player.Milestones.grant(player, "beat_pirates");
    }

    /** Whoever sails one of those ships, together. */
    static final class Crew {
        private enum Does {HUNT, CLOSE, FAST, LEAVE}

        private static final int VOLLEYS = 3, BESIDE = 26;
        final List<Pirate> hands = new ArrayList<>();
        @Nullable Pirate captain;
        @Nullable private Ship prey;
        private final int name;
        final boolean cursed;
        private Does does = Does.HUNT;
        private boolean beaten;
        /** Which side of the other they keep to: 1 is its left. */
        private int side = 1;
        private int ticks, since, lost, volleys, reload = 60, aiming, wave, strain, fate, empty;
        private boolean aimsLeft, seen, visited;
        private float wheel;
        /** Where they are made fast, as the other ship measures. */
        private Vec3 slot = Vec3.ZERO;
        private float turned;
        /** Where they were a while ago, and for how long they go back. */
        private Vec3 was = Vec3.ZERO;
        private int stuck;

        Crew(int name, @Nullable Ship prey, boolean cursed) {
            this.name = name;
            this.prey = prey;
            this.cursed = cursed;
        }

        Component title() {
            return Component.translatable("ship.medievalrpg.pirates.ship." + name);
        }

        boolean beaten() {
            return beaten;
        }

        /** Whether they have somebody to fight. */
        boolean engaged() {
            return !beaten && prey != null && does != Does.LEAVE;
        }

        // ---- each tick

        /** Looks around, does what is to be done, and says which way the wheel goes. */
        float wheel(Ship ship) {
            var level = (ServerLevel) ship.level();
            ticks++;
            since++;
            if (ticks % 20 == 0) look(level, ship);
            if (ship.isRemoved()) return 0;
            if (beaten) {
                ship.setSails(0);
                afterwards(level, ship);
                return 0;
            }
            if (reload > 0) reload--;
            switch (does) {
                case HUNT -> hunt(level, ship);
                case CLOSE -> close(level, ship);
                case FAST -> board(level, ship);
                case LEAVE -> {
                    ship.setSails(3);
                    if (ticks % 10 == 0) wheel = course(ship, prey == null ? ship.getYRot() : heading(ship.position().subtract(prey.position())));
                }
            }
            if (does != Does.FAST) unstick(level, ship);
            else ship.astern = false;
            return wheel;
        }

        private void turn(Does next) {
            does = next;
            since = 0;
            aiming = 0;
        }

        private void look(ServerLevel level, Ship ship) {
            hands.removeIf(one -> one.isRemoved() || !one.isAlive());
            if (level.getNearestPlayer(ship.getX(), ship.getY(), ship.getZ(), FAR, false) == null || level.getDifficulty() == Difficulty.PEACEFUL) {
                leave(ship);
                return;
            }
            boolean raided = !sailors(ship).isEmpty();
            visited |= raided;
            if (beaten) return;
            if (prey == null || prey.isRemoved() || !prey.solid() || prey.sinking() >= 0 || sailors(prey).isEmpty() && !raided) {
                // Another one, or whoever was thrown into the water and comes back.
                Ship next = null;
                for (var other : Ships.all(level)) if (!other.pirate() && other.solid() && other.sinking() < 0 && other.position().distanceToSqr(ship.position()) < 140 * 140 && !sailors(other).isEmpty()) next = other;
                if (next != null) {
                    prey = next;
                    lost = 0;
                } else if (++lost > 25) {
                    release(ship);
                    prey = null;
                    turn(Does.LEAVE);
                    if (lost > 80) leave(ship);
                }
            } else if (prey.position().distanceToSqr(ship.position()) > 150 * 150) {
                if (++lost > 15) turn(Does.LEAVE);
            } else {
                lost = 0;
                if (does == Does.LEAVE) turn(Does.HUNT);
            }
            // The bell is heard before anything is seen.
            if (does == Does.HUNT && prey != null && !seen) {
                seen = true;
                for (var player : sailors(prey)) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.sight" + (cursed ? ".cursed" : ""), title()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), false);
            }
            if (does == Does.HUNT && ticks % 100 < 60) sound(level, ship, SoundEvents.BELL_BLOCK, 7, cursed ? 0.45F : 0.6F);
        }

        private void leave(Ship ship) {
            for (var one : hands) if (one.home() == ship && Ships.under(one) == ship || one.crossing()) one.discard();
            else one.adrift();
            hands.clear();
            ship.discard();
        }

        private static void sound(ServerLevel level, Ship ship, SoundEvent sound, float loud, float pitch) {
            level.playSound(null, ship.getX(), ship.getY() + 3, ship.getZ(), sound, SoundSource.HOSTILE, loud, pitch);
        }

        // ---- the chase

        /** How far from the middle of the other its own is once they lie side by side. */
        private double gap(Ship ship) {
            return ship.shape().plan.beam() + prey.shape().plan.beam() + 3;
        }

        private void hunt(ServerLevel level, Ship ship) {
            if (prey == null) return;
            var at = prey.toLocal(ship.position());
            double far = at.horizontalDistance();
            if (far > 60) {
                side = at.x > 0 ? 1 : -1;
                ship.setSails(3);
// Wide of its bow if they come from ahead: they need room to turn.
                if (ticks % 5 == 0) wheel = course(ship, heading(prey.toWorld(new Vec3(side * (at.z > 15 ? 44 : 30), 0, at.z > 15 ? at.z * 0.5 : prey.pace() * 40)).subtract(ship.position())));
                return;
            }
            broadside(level, ship);
            float way;
            if (Math.abs(prey.pace()) < 0.06F) {
                // Around whoever does not move, always showing the guns.
                var out = ship.position().subtract(prey.position());
                double off = far - BESIDE;
                way = heading(out) + 180 - side * (float) Mth.clamp(90 - off * 3, 20, 150);
                ship.setSails(2);
            } else {
                double off = Math.abs(at.x) - BESIDE;
                way = prey.getYRot() + side * (float) Mth.clamp(off * (off < 0 ? 5 : 2.4), -85, 75);
                // Never under its bow.
                ship.setSails(Math.abs(at.x) < 16 && at.z > 0 && at.z < 24 ? 3 : at.z > 5 ? 1 : at.z > -2 ? 2 : 3);
            }
            if (ticks % 3 == 0) wheel = course(ship, way);
            // Enough of that: they did not come for firewood.
            if (volleys >= VOLLEYS || since > 900 || ship.health() < ship.most() * 0.55F || prey.health() < prey.most() * 0.4F) {
                turn(Does.CLOSE);
                sound(level, ship, SoundEvents.RAID_HORN.value(), 5, cursed ? 0.6F : 0.8F);
            }
        }

        /** First the shout and the matches, and a moment later the iron. */
        private void broadside(ServerLevel level, Ship ship) {
            if (captain == null || prey == null || prey.health() < prey.most() * 0.22F) return;
            if (aiming > 0) {
                for (var gun : ship.shape().plan.guns()) if (gun.left() == aimsLeft) {
                    var at = ship.toWorld(Vec3.atLowerCornerOf(gun.at()).add(0, 1, 0));
                    level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.01);
                }
                if (--aiming > 0) return;
                if (Gunnery.fire(captain, ship, aimsLeft, prey, captain.getLookAngle())) volleys++;
                reload = 110 + level.random.nextInt(60);
                return;
            }
            if (reload > 0 || ticks % 5 != 0) return;
            for (boolean left : new boolean[]{true, false}) {
                if (!ship.ready(left) || Gunnery.target(ship, left, prey.position().subtract(ship.position()).normalize()) != prey || ship.position().distanceTo(prey.position()) > 55) continue;
                aimsLeft = left;
                aiming = 24;
                sound(level, ship, SoundEvents.PILLAGER_CELEBRATE, 4, 0.7F);
                for (var player : sailors(prey)) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.fire").withStyle(ChatFormatting.RED), true);
                return;
            }
        }

        private void close(ServerLevel level, Ship ship) {
            if (prey == null) return;
            var at = prey.toLocal(ship.position());
            if (Math.abs(at.x) > 5) side = at.x > 0 ? 1 : -1;
            double gap = gap(ship), out = Math.abs(at.x) - gap;
            int reach = ship.shape().plan.length() + prey.shape().plan.length();
            if (ticks % 3 == 0) {
                // Next to it first, and then in, the same way as the other goes.
                if (at.horizontalDistance() > 45 || Math.abs(at.z) > reach && Math.abs(at.x) < gap + 4) wheel = course(ship, heading(prey.toWorld(new Vec3(side * (gap + 9), 0, prey.pace() * 20)).subtract(ship.position())));
                else {
                    float along = Math.abs(prey.pace()) < 0.06F && Math.abs(Mth.wrapDegrees(ship.getYRot() - prey.getYRot())) > 90 ? 180 : 0;
                    wheel = course(ship, prey.getYRot() + along + (along == 0 ? side : -side) * (float) Mth.clamp((out - 1) * 3.5, -70, 65));
                }
            }
            ship.setSails(at.z > 6 ? 1 : Math.abs(prey.pace()) < 0.06F && out < 14 ? 1 : 3);
            if (near(ship, at)) hook(level, ship);
            else if (since > 1000) {
                volleys = 0;
                turn(Does.HUNT);
            }
        }

        /** Whether the hooks reach the other. */
        private boolean near(Ship ship, Vec3 at) {
            int reach = ship.shape().plan.length() + prey.shape().plan.length();
            if (Math.abs(at.x) > gap(ship) + 7) return false;
            // By the bow or the stern if there is no better way: then they haul themselves around it.
            return Math.abs(at.x) > prey.shape().plan.beam() + 2 && Math.abs(at.z) < reach * 0.55 || does == Does.CLOSE && since > 160 && Math.abs(at.z) < reach + 4;
        }

        /** They have run into something: if it is what they were after, so much the better; if not, back and around. */
        private void unstick(ServerLevel level, Ship ship) {
            if (ticks % 40 == 0) {
                boolean still = ship.sails() > 0 && !ship.astern && ship.position().distanceToSqr(was) < 4;
                was = ship.position();
                if (still && prey != null && does != Does.LEAVE && near(ship, prey.toLocal(ship.position()))) {
                    hook(level, ship);
                    return;
                }
                if (still) stuck = 90;
            }
            ship.astern = stuck > 0;
            if (stuck <= 0) return;
            stuck--;
            ship.setSails(0);
            wheel = side;
        }

        /** The heading nearest to {@code wanted} with water enough, as a turn of the wheel. */
        private float course(Ship ship, float wanted) {
            float best = wanted;
            for (int turn : new int[]{0, 20, -20, 40, -40, 65, -65, 95, -95, 130, -130}) if (deep(ship, wanted + turn)) {
                best = wanted + turn;
                break;
            }
            return Mth.clamp(Mth.wrapDegrees(best - ship.getYRot()) / 14, -1, 1);
        }

        private static boolean deep(Ship ship, float yaw) {
            var plan = ship.shape().plan;
            var pos = new BlockPos.MutableBlockPos();
            int floor = Mth.floor(ship.getY()) - plan.draught() - 1;
            for (int far = 6; far <= plan.length() + 26; far += 5) for (int out = -1; out <= 1; out++) {
                var at = ship.position().add(Ship.turn(new Vec3(out * (plan.beam() + 2), 0, far), yaw));
                pos.set(at.x, 0, at.z);
                if (!ship.level().isLoaded(pos)) return false;
                if (ship.level().getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ()) > floor || !ship.level().getFluidState(pos.setY(Mth.floor(ship.getY() - 0.5))).is(FluidTags.WATER)) return false;
            }
            return true;
        }

        // ---- side by side

        private void hook(ServerLevel level, Ship ship) {
            ship.hook(prey);
            slot = prey.toLocal(ship.position());
            turned = Mth.wrapDegrees(ship.getYRot() - prey.getYRot());
            wheel = 0;
            wave = 35;
            strain = 0;
            turn(Does.FAST);
            sound(level, ship, SoundEvents.CHAIN_PLACE, 4, 0.5F);
            sound(level, ship, SoundEvents.TRIDENT_THROW.value(), 3, 0.6F);
            sound(level, ship, SoundEvents.RAID_HORN.value(), 5, cursed ? 0.7F : 1);
            for (var player : sailors(prey)) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.board").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
        }

        void release(Ship ship) {
            if (ship.hooked() == null) return;
            ship.hook(null);
            ship.playSound(SoundEvents.LEASH_KNOT_BREAK, 4, 0.6F);
        }

        /** Goes along with the ship it is made fast to, drawing nearer to it. */
        boolean fast(Ship ship) {
            if (does != Does.FAST || prey == null || prey.isRemoved() || prey.sinking() >= 0 || ship.hooked() != prey) return false;
            prey.dragged = 3;
            int way = Math.abs(turned) > 90 ? 180 : 0;
            // Out first, and only then along, or it would go through the other.
            boolean clear = slot.x * side > gap(ship) - 0.5;
            var goal = new Vec3(side * gap(ship), 0, clear ? Mth.clamp(slot.z, -5, 5) : slot.z);
            var step = goal.subtract(slot);
            var next = step.length() < 0.08 ? goal : slot.add(step.normalize().scale(0.08));
            float turn = turned + Mth.clamp(Mth.wrapDegrees(way - turned), -1.2F, 1.2F);
            for (int k = 0; k < 2; k++) {
                // If there is no room to come nearer, as they are.
                var at = prey.toWorld(k == 0 ? next : slot);
                float yaw = Mth.wrapDegrees(prey.getYRot() + (k == 0 ? turn : turned));
                at = new Vec3(at.x, prey.getY(), at.z);
                if (!ship.fits(at, yaw)) continue;
                if (k == 0) {
                    slot = next;
                    turned = turn;
                }
                ship.setPos(at);
                ship.setYRot(yaw);
                return true;
            }
            strain += 3;
            return true;
        }

        private void board(ServerLevel level, Ship ship) {
            if (prey == null || prey.isRemoved() || prey.sinking() >= 0 || ship.hooked() == null) {
                release(ship);
                turn(Does.HUNT);
                return;
            }
            ship.setSails(0);
            var sailors = sailors(prey);
            var over = hands.stream().filter(one -> one != captain && (one.crossing() || Ships.under(one) == prey)).count();
            boolean here = !sailors(ship).isEmpty();
            if (wave > 0) wave--;
            else if (!sailors.isEmpty()) {
                var ready = hands.stream().filter(one -> one != captain && !one.crossing() && Ships.under(one) == ship && one.getTarget() == null).toList();
                // Half of them at a time, one after another; the captain comes when there is hardly anybody left to send.
                int most = Math.max(1, Math.min(2 + sailors.size() * 2, (ship.kind().crew + 1) / 2));
                if (over < most && !ready.isEmpty() && !(here && ready.size() < 3)) {
                    cross(ready.get(level.random.nextInt(ready.size())), prey, sailors.getFirst());
                    wave = 12 + level.random.nextInt(14);
                } else if (hands.size() <= 1 + ship.kind().crew / 4 && !here && captain != null && captain.isAlive() && !captain.crossing() && Ships.under(captain) == ship && since > 200) {
                    cross(captain, prey, sailors.getFirst());
                    for (var player : sailors) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.captain", captain.getDisplayName()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
                    wave = 100;
                } else wave = 20;
            }
            // Whoever has cleared their own deck and hoists the sails gets away from the hooks.
            strain = prey.sails() > 0 && over == 0 && Ships.under(captain == null ? ship : captain) != prey ? strain + 1 : Math.max(0, strain - 2);
            if (strain > 160) {
                release(ship);
                volleys = 0;
                reload = 200;
                turn(Does.HUNT);
                for (var player : sailors) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.loose").withStyle(ChatFormatting.GOLD), false);
            }
        }

        private static void cross(Pirate one, Ship to, ServerPlayer near) {
            var footing = to.shape().footing();
            var from = to.toLocal(one.position());
            var goal = to.toLocal(near.position());
            // By the rail they come from, not too near.
            int best = -1;
            double least = Double.MAX_VALUE;
            for (int k = 0; k < 14; k++) {
                int spot = one.getRandom().nextInt(footing.size());
                var at = footing.spot(spot);
                if (at.y > to.shape().plan.deck() + 1.6 || footing.next(at, goal) == null) continue;
                double score = at.distanceTo(from) + Math.max(0, 4 - at.distanceTo(goal)) * 3;
                if (score < least) {
                    least = score;
                    best = spot;
                }
            }
            if (best >= 0) one.cross(to, footing.spot(best));
        }

        // ---- how it ends

        void hurt(Ship ship, @Nullable Entity by) {
            // Whoever fires at them is whom they go for.
            if (!beaten && by instanceof ServerPlayer player && prey == null && Ships.under(player) instanceof Ship other && !other.pirate()) {
                prey = other;
                turn(Does.HUNT);
            }
        }

        void surrender(Ship ship) {
            if (beaten) return;
            beaten = true;
            captain = null;
            fate = 0;
            aiming = 0;
            for (var one : hands) one.giveUp();
            for (var player : ((ServerLevel) ship.level()).players()) if (player.distanceToSqr(ship) < 80 * 80) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.yield").withStyle(ChatFormatting.GREEN), false);
            sound((ServerLevel) ship.level(), ship, SoundEvents.BELL_RESONATE, 4, 0.8F);
        }

        /** The ship stays for as long as anybody is busy with its hold, and then goes to the bottom. */
        private void afterwards(ServerLevel level, Ship ship) {
            var other = ship.hooked();
            if (other != null && (other.sails() > 0 || other.isRemoved() || other.sinking() >= 0)) release(ship);
            else if (other != null) ride(ship, other);
            if (ticks % 20 != 0) return;
            fate++;
            boolean raided = !sailors(ship).isEmpty();
            empty = raided ? 0 : empty + 1;
            if (raided && (fate == 220 || fate == 280)) for (var player : sailors(ship)) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.leaks").withStyle(ChatFormatting.RED), false);
            if (fate > 300 || empty > (visited || ship.hull().hold.isEmpty() ? 20 : 150)) ship.founder();
        }

        /** Still by the side of whoever beat them. */
        private void ride(Ship ship, Ship other) {
            var at = other.toWorld(slot);
            float yaw = Mth.wrapDegrees(other.getYRot() + turned);
            if (!ship.fits(new Vec3(at.x, other.getY(), at.z), yaw)) return;
            ship.setPos(at.x, other.getY(), at.z);
            ship.setYRot(yaw);
        }

        /** She goes down: what she carried floats, and those who can swim do. */
        void founders(Ship ship) {
            var level = (ServerLevel) ship.level();
            release(ship);
            var hold = ship.hull().hold;
            for (int k = 0; k < hold.getContainerSize(); k++) {
                var stack = hold.removeItemNoUpdate(k);
                if (stack.isEmpty()) continue;
                var at = ship.toWorld(new Vec3((level.random.nextDouble() - 0.5) * 9, 0.6, (level.random.nextDouble() - 0.5) * ship.shape().plan.length() * 1.6));
                var item = new ItemEntity(level, at.x, at.y + 1.5, at.z, stack, 0, 0.1, 0);
                item.setGlowingTag(true);
                level.addFreshEntity(item);
            }
            // The captain will not go alone.
            if (captain != null && captain.isAlive() && prey != null && prey.solid() && prey.sinking() < 0 && Ships.under(captain) == ship && prey.position().distanceToSqr(ship.position()) < 40 * 40 && !sailors(prey).isEmpty()) {
                cross(captain, prey, sailors(prey).getFirst());
                for (var player : sailors(prey)) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.captain", captain.getDisplayName()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            }
            for (var one : hands) one.adrift();
            hands.clear();
        }
    }
}
