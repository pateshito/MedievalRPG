package rpg.medievalrpg.player.character;

import com.mojang.math.Transformation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Blocks and items seen for a moment while a power lasts. They touch nothing, and one left behind by a crash is dropped on loading. */
public final class Props {
    private static final String TAG = "medievalrpg:prop";

    private Props() {}

    /** A block of that size, centred on {@code at}. */
    public static Display block(ServerLevel level, BlockState state, Vec3 at, float wide, float high) {
        var body = EntityType.BLOCK_DISPLAY.create(level);
        var tag = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(state));
        return place(level, body, tag, at, new Transformation(new Vector3f(-wide / 2, -high / 2, -wide / 2), new Quaternionf(), new Vector3f(wide, high, wide), new Quaternionf()));
    }

    /** An item of that size turned by {@code turn}, centred on {@code at}. */
    public static Display item(ServerLevel level, ItemStack stack, Vec3 at, float size, Quaternionf turn) {
        var body = EntityType.ITEM_DISPLAY.create(level);
        var tag = new CompoundTag();
        tag.put("item", stack.save(level.registryAccess()));
        return place(level, body, tag, at, new Transformation(new Vector3f(), turn, new Vector3f(size, size, size), new Quaternionf()));
    }

    private static Display place(ServerLevel level, Display body, CompoundTag looks, Vec3 at, Transformation shape) {
        var tag = body.saveWithoutId(new CompoundTag()).merge(looks);
        Transformation.EXTENDED_CODEC.encodeStart(NbtOps.INSTANCE, shape).ifSuccess(written -> tag.put("transformation", written));
        // Between two ticks it glides.
        tag.putInt("teleport_duration", 2);
        body.load(tag);
        body.getPersistentData().putBoolean(TAG, true);
        body.setPos(at);
        level.addFreshEntity(body);
        return body;
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof Display && event.getEntity().getPersistentData().getBoolean(TAG)) event.setCanceled(true);
    }
}
