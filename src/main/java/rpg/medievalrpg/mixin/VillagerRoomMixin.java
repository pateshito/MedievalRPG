package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.npc.AbstractVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** A workshop needs more room than the eight places of the game: what it sells would leave none for what it is made of. */
@Mixin(AbstractVillager.class)
abstract class VillagerRoomMixin {
    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 8))
    private int medievalrpg$moreRoom(int places) {
        return Math.max(places, 12);
    }
}
