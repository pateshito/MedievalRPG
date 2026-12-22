package rpg.medievalrpg.village;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.npc.NpcLaw;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The tower of the capital is closed to players without the king's pass ({@link RoyalQuests#mayEnter}). Anyone else who
 * sets foot in it, by the door, over the walls, from the air or by a tunnel, is thrown out by its guards to where they
 * last stood outside; those who keep trying are fined like any other offender ({@link NpcLaw}). Its stones cannot be
 * broken nor built upon. Creative and spectator players pass.
 */
public final class CapitalTower {
    /** How far under the tower the ban reaches. */
    static final int BELOW = 24;
    static final int WARNINGS = 3;
    private static final int MEMORY_TICKS = 2_400, FINE_TICKS = 100;

    private static final class Trespass {
        Vec3 outside;
        int count;
        long last = Long.MIN_VALUE / 2, fined = Long.MIN_VALUE / 2;
    }

    private final Map<UUID, Trespass> players = new HashMap<>();

    /** Whether {@code x, y, z} lies in the tower of the capital centred at {@code c}. */
    static boolean forbidden(BlockPos c, double x, double y, double z) {
        double dx = x - c.getX() - 0.5, dz = z - c.getZ() - 0.5;
        return dx * dx + dz * dz < CapitalLayout.TOWER_ZONE * CapitalLayout.TOWER_ZONE
                && y >= c.getY() - BELOW && y <= c.getY() + CapitalLayout.TOWER_TOP;
    }

    private static boolean forbidden(ServerLevel level, BlockPos pos) {
        return level == level.getServer().overworld() && Settlements.get(level).capital()
                .filter(capital -> forbidden(capital.center, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)).isPresent();
    }

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || player.isCreative() || player.isSpectator()
                || !player.isAlive() || !(player.level() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        var capital = Settlements.get(level).capital().orElse(null);
        if (capital == null || capital.center.distToCenterSqr(player.getX(), capital.center.getY(), player.getZ()) > 80 * 80) {
            players.remove(player.getUUID());
            return;
        }
        var trespass = players.computeIfAbsent(player.getUUID(), id -> new Trespass());
        if (!forbidden(capital.center, player.getX(), player.getY(), player.getZ())) {
            if (player.onGround()) trespass.outside = player.position();
            return;
        }
        if (RoyalQuests.mayEnter(player, capital.center)) return;
        expel(level, capital, player, trespass);
    }

    private static void expel(ServerLevel level, Settlement capital, ServerPlayer player, Trespass trespass) {
        var c = capital.center;
        if (player.isPassenger()) player.stopRiding();
        // Without a place they came from (they logged in inside, or flew in), in front of the door.
        var out = trespass.outside != null ? trespass.outside : Vec3.atBottomCenterOf(c.offset(0, 0, 25));
        player.fallDistance = 0;
        player.teleportTo(out.x, out.y, out.z);
        var push = new Vec3(out.x - c.getX() - 0.5, 0, out.z - c.getZ() - 0.5).normalize().scale(0.45);
        player.setDeltaMovement(push.x, 0.2, push.z);
        player.hurtMarked = true;
        long now = level.getGameTime();
        if (now - trespass.last < 20) return;
        if (now - trespass.last > MEMORY_TICKS) trespass.count = 0;
        trespass.last = now;
        trespass.count++;
        var guard = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(16),
                        villager -> villager.isAlive() && NpcLaw.guard(villager)).stream()
                .min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (guard != null) {
            guard.getLookControl().setLookAt(player);
            guard.swing(InteractionHand.MAIN_HAND);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.NEUTRAL, 1, 0.7F);
        boolean suspended = RoyalQuests.state(player).pass();
        var words = Component.translatable("capital.medievalrpg.halt." + (suspended ? "suspended" : Math.min(trespass.count, WARNINGS + 1)))
                .withStyle(ChatFormatting.RED);
        player.displayClientMessage(guard == null ? words : Component.empty().append(guard.getDisplayName()).append(": ").append(words), false);
        if (trespass.count > WARNINGS && now - trespass.fined >= FINE_TICKS) {
            trespass.fined = now;
            NpcLaw.crime(level, player, c, NpcLaw.TRESPASS, "trespass");
        }
    }

    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        players.remove(event.getEntity().getUUID());
    }

    public void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer().isCreative() || !(event.getLevel() instanceof ServerLevel level) || !forbidden(level, event.getPos())) return;
        event.setCanceled(true);
        event.getPlayer().displayClientMessage(Component.translatable("capital.medievalrpg.stones").withStyle(ChatFormatting.RED), true);
    }

    public void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.player.Player player && player.isCreative()
                || !(event.getLevel() instanceof ServerLevel level) || !forbidden(level, event.getPos())) return;
        event.setCanceled(true);
    }

    /** Those with the pass may walk in, but not flood the tower or set it on fire. */
    public void onUse(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity().isCreative() || !(event.getLevel() instanceof ServerLevel level) || !forbidden(level, event.getEntity().blockPosition())
                || !(event.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem)) return;
        event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player) player.inventoryMenu.sendAllDataToRemote();
    }

    public void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) event.getAffectedBlocks().removeIf(pos -> forbidden(level, pos));
    }
}
