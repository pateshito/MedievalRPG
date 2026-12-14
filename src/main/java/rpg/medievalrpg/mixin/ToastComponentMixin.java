package rpg.medievalrpg.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.client.CharacterCreationScreen;

@Mixin(ToastComponent.class)
abstract class ToastComponentMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$deferToastsDuringCharacterCreation(GuiGraphics graphics, CallbackInfo callback) {
        if (Minecraft.getInstance().screen instanceof CharacterCreationScreen) {
            callback.cancel();
        }
    }
}
