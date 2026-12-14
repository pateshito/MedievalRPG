package rpg.medievalrpg.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.HttpTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(HttpTexture.class)
public interface LegacySkinAccess {
    @Invoker("processLegacySkin")
    NativeImage medievalrpg$normalizeSkin(NativeImage image);
}
