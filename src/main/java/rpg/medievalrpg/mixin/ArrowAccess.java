package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** How many an arrow goes through, that only the enchantment could tell. */
@Mixin(AbstractArrow.class)
public interface ArrowAccess {
    @Invoker("setPierceLevel")
    void medievalrpg$pierce(byte level);
}
