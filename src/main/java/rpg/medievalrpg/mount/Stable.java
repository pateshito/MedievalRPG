package rpg.medievalrpg.mount;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.networking.MountPackets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The mounts of every player, wherever they are. What is kept here is the truth: a copy of each as it was last seen and the
 * number of its body in the world. Calling one from afar gives it a new body, and the old one is gone when its chunk loads.
 */
public final class Stable extends SavedData {
    public static final int MOST = 12;
    /** How long one that has fallen takes to heal. */
    static final int HEALS = 5 * 60 * 20;
    private static final String NAME = "medievalrpg_mounts";
    private static final Factory<Stable> FACTORY = new Factory<>(Stable::new, Stable::load);

    private static final class Entry {
        final UUID id;
        MountKind kind = MountKind.WAR_HORSE;
        CompoundTag look = new CompoundTag();
        int body;
        long healed;
        /** In the stable and not in the world. */
        boolean home;

        Entry(UUID id) {
            this.id = id;
        }
    }

    private static final class Barn {
        final List<Entry> all = new ArrayList<>();
        @Nullable UUID chosen;

        @Nullable
        Entry find(@Nullable UUID id) {
            for (var one : all) if (one.id.equals(id)) return one;
            return null;
        }
    }

    private final Map<UUID, Barn> barns = new HashMap<>();
    /** Those in the loaded world. */
    private static final Map<UUID, Mount> LIVE = new HashMap<>();

    private static Stable get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    private Barn barn(UUID owner) {
        return barns.computeIfAbsent(owner, key -> new Barn());
    }

    private static Stable load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new Stable();
        for (var each : tag.getList("barns", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) each;
            var barn = data.barn(saved.getUUID("owner"));
            if (saved.hasUUID("chosen")) barn.chosen = saved.getUUID("chosen");
            for (var one : saved.getList("mounts", Tag.TAG_COMPOUND)) {
                var kept = (CompoundTag) one;
                var entry = new Entry(kept.getUUID("id"));
                for (var kind : MountKind.values()) if (kind.id().equals(kept.getString("kind"))) entry.kind = kind;
                entry.look = kept.getCompound("look");
                entry.body = kept.getInt("body");
                entry.healed = kept.getLong("healed");
                entry.home = kept.getBoolean("home");
                barn.all.add(entry);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var all = new ListTag();
        barns.forEach((owner, barn) -> {
            var saved = new CompoundTag();
            saved.putUUID("owner", owner);
            if (barn.chosen != null) saved.putUUID("chosen", barn.chosen);
            var mounts = new ListTag();
            for (var entry : barn.all) {
                var kept = new CompoundTag();
                kept.putUUID("id", entry.id);
                kept.putString("kind", entry.kind.id());
                kept.put("look", entry.look);
                kept.putInt("body", entry.body);
                kept.putLong("healed", entry.healed);
                kept.putBoolean("home", entry.home);
                mounts.add(kept);
            }
            saved.put("mounts", mounts);
            all.add(saved);
        });
        tag.put("barns", all);
        return tag;
    }

    // ---- what the mounts tell

    /** {@code owner} gets {@code mount}; false if there is no room for more. */
    static boolean take(ServerPlayer owner, Mount mount) {
        var data = get(owner.server);
        var barn = data.barn(owner.getUUID());
        if (barn.all.size() >= MOST) return false;
        var entry = new Entry(UUID.randomUUID());
        entry.kind = mount.kind();
        mount.stabled = entry.id;
        mount.body = entry.body = 1;
        mount.setPersistenceRequired();
        barn.all.add(entry);
        if (barn.chosen == null || !mount.isBaby()) barn.chosen = entry.id;
        if (mount.isAddedToLevel()) LIVE.put(entry.id, mount);
        data.setDirty();
        return true;
    }

    /** As if {@code owner} had never had any. */
    public static void forget(ServerPlayer owner) {
        var data = get(owner.server);
        data.barns.remove(owner.getUUID());
        data.setDirty();
    }

    public static boolean full(ServerPlayer owner) {
        return get(owner.server).barn(owner.getUUID()).all.size() >= MOST;
    }

    static void choose(ServerPlayer rider, Mount mount) {
        var data = get(rider.server);
        var barn = data.barns.get(rider.getUUID());
        if (barn == null || barn.find(mount.stabled) == null || mount.stabled.equals(barn.chosen)) return;
        barn.chosen = mount.stabled;
        data.setDirty();
    }

    @Nullable
    private static Entry entry(Mount mount) {
        if (mount.stabled == null || mount.getOwnerUUID() == null || mount.getServer() == null) return null;
        var barn = get(mount.getServer()).barns.get(mount.getOwnerUUID());
        return barn == null ? null : barn.find(mount.stabled);
    }

    /** Remembers {@code mount} as it is now. */
    static void keep(Mount mount) {
        var entry = entry(mount);
        if (entry == null || entry.body != mount.body) return;
        entry.look = mount.saveWithoutId(new CompoundTag());
        for (var gone : List.of("UUID", "Passengers", "Motion", "Fire", "FallDistance", "DeathTime", "HurtTime", "leash", "Leash")) entry.look.remove(gone);
        get(mount.getServer()).setDirty();
    }

    /** Out of the world with it, and nothing it carries stays. */
    private static void putAway(Mount mount, Entry entry) {
        mount.ejectPassengers();
        keep(mount);
        // No body is this one any more.
        entry.body++;
        entry.home = true;
        LIVE.remove(entry.id, mount);
        mount.discard();
        get(mount.getServer()).setDirty();
    }

    static void wounded(Mount mount) {
        var entry = entry(mount);
        var world = (ServerLevel) mount.level();
        if (entry == null) {
            mount.discard();
            return;
        }
        var owner = mount.owner();
        mount.removeAllEffects();
        mount.clearFire();
        mount.setHealth(mount.getMaxHealth());
        world.sendParticles(ParticleTypes.POOF, mount.getX(), mount.getY(0.5), mount.getZ(), 40, mount.getBbWidth() / 2, 0.5, mount.getBbWidth() / 2, 0.05);
        entry.healed = world.getServer().overworld().getGameTime() + HEALS;
        putAway(mount, entry);
        if (owner != null) owner.displayClientMessage(Component.translatable(mount.kind().made() ? "mount.medievalrpg.broken" : "mount.medievalrpg.wounded", mount.getDisplayName(), HEALS / 1200).withStyle(ChatFormatting.RED), false);
    }

    // ---- what the player asks

    /** Seconds until {@code entry} is well. */
    private static int heals(MinecraftServer server, Entry entry) {
        return (int) Math.max(0, (entry.healed - server.overworld().getGameTime() + 19) / 20);
    }

    /** The last one ridden comes, or none if there is none. */
    public static void call(ServerPlayer player) {
        var barn = get(player.server).barns.get(player.getUUID());
        if (barn == null || barn.all.isEmpty()) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.none"), true);
            return;
        }
        var chosen = barn.find(barn.chosen);
        call(player, chosen == null ? barn.all.getFirst() : chosen);
    }

    private static boolean call(ServerPlayer player, Entry entry) {
        if (!player.isAlive() || player.isSpectator()) return false;
        int left = heals(player.server, entry);
        if (left > 0) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.healing", name(entry, player), String.format("%d:%02d", left / 60, left % 60)), true);
            return false;
        }
        if (player.isPassenger()) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.riding"), true);
            return false;
        }
        var data = get(player.server);
        var world = player.serverLevel();
        var live = LIVE.get(entry.id);
        if (live != null && (live.isRemoved() || !live.isAlive())) live = null;
        if (live != null && live.isVehicle()) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.taken", live.getDisplayName()), true);
            return false;
        }
        boolean near = live != null && live.level() == world && live.distanceToSqr(player) < 20 * 20;
        if (!near) {
            var body = live == null ? create(world, entry) : live;
            if (body == null) return false;
            var at = place(player, body);
            if (at == null) {
                player.displayClientMessage(Component.translatable("mount.medievalrpg.no_room"), true);
                return false;
            }
            if (live != null) {
                // Its look must be as it is now, not as it was some seconds ago.
                putAway(live, entry);
                body = create(world, entry);
                if (body == null) return false;
            }
            entry.body++;
            entry.home = false;
            body.body = entry.body;
            body.stabled = entry.id;
            body.setOwnerUUID(player.getUUID());
            body.setTamed(true);
            var way = player.position().subtract(at);
            body.moveTo(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0);
            body.setYHeadRot(body.getYRot());
            body.setYBodyRot(body.getYRot());
            if (!world.addFreshEntity(body)) return false;
            world.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.5, at.z, 14, body.getBbWidth() / 2, 0.4, body.getBbWidth() / 2, 0.03);
            live = body;
        }
        data.barn(player.getUUID()).chosen = entry.id;
        data.setDirty();
        live.come();
        world.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1, 1.6F);
        live.playAmbientSound();
        return true;
    }

    @Nullable
    private static Mount create(ServerLevel world, Entry entry) {
        var body = entry.kind.type().create(world);
        if (body == null) return null;
        body.load(entry.look);
        body.setUUID(UUID.randomUUID());
        body.refresh();
        return body;
    }

    /** Somewhere near {@code player} with room for {@code mount}, rather out of sight. */
    @Nullable
    private static Vec3 place(ServerPlayer player, Mount mount) {
        var world = player.serverLevel();
        for (int far : mount.getBbWidth() > 2.5F ? new int[]{12, 9, 16, 22, 7} : new int[]{9, 6, 4, 3}) for (int turn : new int[]{180, 140, 220, 100, 260, 60, 300, 0}) {
            var column = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + turn).scale(far));
            for (int k = 0; k <= 10; k++) {
                var pos = BlockPos.containing(column).above(k % 2 == 0 ? k / 2 : -(k + 1) / 2);
                var at = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                if (world.isLoaded(pos) && world.getBlockState(pos.below()).isFaceSturdy(world, pos.below(), net.minecraft.core.Direction.UP) && Mount.room(mount, at)) return at;
            }
        }
        // In the middle of a lake or in a narrow place, right there.
        return Mount.room(mount, player.position()) || mount.canBreatheUnderwater() || player.isInWater() ? player.position() : null;
    }

    public static void act(ServerPlayer player, int action, UUID which) {
        var data = get(player.server);
        var barn = data.barn(player.getUUID());
        var entry = barn.find(which);
        if (action == MountPackets.CALL && entry != null) {
            if (call(player, entry)) return;
        } else if (action == MountPackets.SEND && entry != null) {
            var live = LIVE.get(entry.id);
            if (live != null && !live.isRemoved()) putAway(live, entry);
            else if (!entry.home) {
                entry.body++;
                entry.home = true;
                data.setDirty();
            }
        } else if (action == MountPackets.RELEASE && entry != null) {
            release(player, barn, entry);
        }
        show(player);
    }

    /** It is wild again where it is, or goes away if it is not near. What it wore is given back. */
    private static void release(ServerPlayer player, Barn barn, Entry entry) {
        var live = LIVE.remove(entry.id);
        if (live != null && !live.isRemoved()) live.ejectPassengers();
        else live = create(player.serverLevel(), entry);
        barn.all.remove(entry);
        if (entry.id.equals(barn.chosen)) barn.chosen = barn.all.isEmpty() ? null : barn.all.getFirst().id;
        get(player.server).setDirty();
        if (live == null) return;
        for (var worn : List.of(live.getInventory().getItem(0), live.getBodyArmorItem())) if (!worn.isEmpty()) player.getInventory().placeItemBackInInventory(worn.copy());
        live.getInventory().setItem(0, ItemStack.EMPTY);
        live.setBodyArmorItem(ItemStack.EMPTY);
        live.stabled = null;
        live.setTamed(false);
        live.setOwnerUUID(null);
        live.setTemper(0);
        live.clearRestriction();
    }

    private static Component name(Entry entry, ServerPlayer player) {
        if (entry.look.contains("CustomName", Tag.TAG_STRING)) {
            var name = Component.Serializer.fromJson(entry.look.getString("CustomName"), player.registryAccess());
            if (name != null) return name;
        }
        return entry.kind.title();
    }

    /** Sends {@code player} all of theirs. */
    public static void show(ServerPlayer player) {
        var barn = get(player.server).barn(player.getUUID());
        var all = new ArrayList<MountPackets.Info>();
        for (var entry : barn.all) {
            var live = LIVE.get(entry.id);
            if (live != null && !live.isRemoved()) keep(live);
            else live = null;
            var body = live == null ? create(player.serverLevel(), entry) : live;
            if (body == null) continue;
            int heals = heals(player.server, entry);
            int state = heals > 0 ? MountPackets.HEALING : entry.home ? MountPackets.HOME : live != null && live.level() == player.level() && live.distanceToSqr(player) < 48 * 48 ? MountPackets.HERE : MountPackets.AWAY;
            all.add(new MountPackets.Info(entry.id, entry.kind.ordinal(), name(entry, player), body.grade(), body.xp(), body.coat(), body.isBaby(), body.stage(), body.grown(), entry.id.equals(barn.chosen), state, heals,
                    (int) Math.ceil(body.getHealth()), (int) Math.ceil(body.getMaxHealth()), List.of(body.stars(0), body.stars(1), body.stars(2)), body.isSaddled(), body.getBodyArmorItem().copy()));
        }
        MountPackets.send(player, new MountPackets.State(all));
    }

    // ---- the world

    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Mount mount) || event.getLevel().isClientSide() || mount.stabled == null) return;
        var entry = entry(mount);
        // It has another body now, or was let go.
        if (entry == null || entry.body != mount.body) {
            event.setCanceled(true);
            return;
        }
        entry.home = false;
        LIVE.put(entry.id, mount);
    }

    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof Mount mount) || event.getLevel().isClientSide() || mount.stabled == null) return;
        if (!LIVE.remove(mount.stabled, mount)) return;
        var reason = mount.getRemovalReason();
        if (reason != Entity.RemovalReason.DISCARDED && reason != Entity.RemovalReason.KILLED) keep(mount);
    }

    /** What falls to who rides teaches the mount too. */
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer rider && rider.getVehicle() instanceof Mount mount && event.getEntity() != mount) {
            mount.grow(rider, 6 + event.getEntity().getMaxHealth() / 4);
        } else if (event.getSource().getEntity() instanceof Mount mount && mount.owner() != null) {
            mount.grow(mount.owner(), 6 + event.getEntity().getMaxHealth() / 4);
        }
    }

    public static void onStopped(ServerStoppedEvent event) {
        LIVE.clear();
        StableYards.onStopped();
    }
}
