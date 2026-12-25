package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether somebody holds the key of jumping: that is how a dragon is told to rise. */
@Mixin(LivingEntity.class)
public interface JumpingAccess {
    @Accessor("jumping")
    boolean medievalrpg$jumping();
}
