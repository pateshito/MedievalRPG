package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What is thrown breaks against a ship as it would against a wall. */
@Mixin(Projectile.class)
public interface ProjectileAccess {
    @Invoker("onHit")
    void medievalrpg$strike(HitResult hit);
}
