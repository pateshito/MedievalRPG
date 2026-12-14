package rpg.medievalrpg.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import rpg.medievalrpg.npc.MedievalVillagers;

public final class MedievalVillagerToken extends Item {
    private final MedievalVillagers villagers;

    public MedievalVillagerToken(Properties properties, MedievalVillagers villagers) {
        super(properties);
        this.villagers = villagers;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var pos = context.getClickedPos().relative(context.getClickedFace());
        if (player == null || !player.isCreative() || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            return villagers.spawn(level, pos, player.isShiftKeyDown()) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }
}
