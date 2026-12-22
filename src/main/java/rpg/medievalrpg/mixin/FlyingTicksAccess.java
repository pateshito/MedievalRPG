package rpg.medievalrpg.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whoever flies with a jetpack is not cheating: a server that forbids flight must not throw them out. */
@Mixin(ServerGamePacketListenerImpl.class)
public interface FlyingTicksAccess {
    @Accessor("aboveGroundTickCount")
    void medievalrpg$setAboveGroundTicks(int ticks);
}
