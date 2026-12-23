package rpg.medievalrpg.gadget;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.RobotArms;

/** A canister of steam in the air: it bursts on whatever it touches and scalds those around, but breaks no blocks. */
public final class SteamBomb extends ThrowableItemProjectile {
    private static final double RADIUS = 3.5;
    private static final double DAMAGE = 6;

    public SteamBomb(EntityType<? extends SteamBomb> type, Level level) {
        super(type, level);
    }

    SteamBomb(Level level, LivingEntity thrower) {
        super(Gadgets.BOMB.get(), thrower, level);
    }

    @Override
    protected Item getDefaultItem() {
        return Gadgets.STEAM_BOMB.get();
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        // Hitting somebody only tells who: the place would be their feet.
        var at = hit instanceof EntityHitResult struck ? struck.getEntity().getBoundingBox().getCenter() : hit.getLocation();
        var thrower = getOwner() instanceof ServerPlayer player ? player : null;
        // From just before the wall it hit, not from inside it.
        Steam.burst(level, thrower, this, at, at.subtract(getDeltaMovement().normalize().scale(0.2)), RADIUS, thrower == null ? 0 : Gnomes.craft(thrower, DAMAGE), 0.5,
                target -> RobotArms.mayHurt(thrower, target));
        discard();
    }
}
