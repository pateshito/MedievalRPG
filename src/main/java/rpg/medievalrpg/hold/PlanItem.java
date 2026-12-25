package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import rpg.medievalrpg.village.Culture;
import rpg.medievalrpg.village.HouseBuilder;

import java.util.List;

/** The drawing of a building: held over the ground it shows where it would stand, and there it is ordered. */
public final class PlanItem extends Item {
    private static final double REACH = 24;
    private static final DustParticleOptions GOOD = new DustParticleOptions(new Vector3f(0.35F, 0.9F, 0.35F), 1.1F), BAD = new DustParticleOptions(new Vector3f(0.95F, 0.25F, 0.2F), 1.1F), DOOR = new DustParticleOptions(new Vector3f(1, 0.85F, 0.3F), 1.4F);

    PlanItem(Properties properties) {
        super(properties);
    }

    static ItemStack of(Hold hold, Kind kind, Culture.Habitat style) {
        var stack = HoldThings.PLAN.toStack();
        var tag = new CompoundTag();
        tag.putLong("hold", hold.center.asLong());
        tag.putString("kind", kind.getSerializedName());
        tag.putString("style", style.getSerializedName());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    @Nullable
    private static Kind kind(ItemStack stack) {
        var name = tag(stack).getString("kind");
        for (var kind : Masons.WORKS) if (kind.getSerializedName().equals(name)) return kind;
        return null;
    }

    private static Culture.Habitat style(ItemStack stack) {
        var name = tag(stack).getString("style");
        for (var style : Culture.Habitat.values()) if (style.getSerializedName().equals(name)) return style;
        return Culture.Habitat.TOWNS;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player) || !selected || player.tickCount % 8 != 0) return;
        var hit = aim(player);
        if (hit == null) return;
        var kind = kind(stack);
        var hold = kind == null ? null : Holds.get(player.server).at(BlockPos.of(tag(stack).getLong("hold")));
        if (hold == null) return;
        var door = hit;
        var front = player.getDirection().getOpposite();
        String why = Masons.why(player.serverLevel(), hold, kind, style(stack), door, front);
        var dust = why.isEmpty() ? GOOD : BAD;
        var ground = HouseBuilder.ground(style(stack), door, front, kind != Kind.HOUSE);
        for (int x = ground[0]; x <= ground[2]; x++) for (int z : new int[]{ground[1], ground[3]}) dot(player, dust, x, door.getY(), z);
        for (int z = ground[1] + 1; z < ground[3]; z++) for (int x : new int[]{ground[0], ground[2]}) dot(player, dust, x, door.getY(), z);
        for (int x = ground[0]; x <= ground[2]; x++) for (int z : new int[]{ground[1], ground[3]}) dot(player, dust, x, door.getY() + 5, z);
        for (int z = ground[1] + 1; z < ground[3]; z++) for (int x : new int[]{ground[0], ground[2]}) dot(player, dust, x, door.getY() + 5, z);
        for (int y = 1; y <= 4; y++) for (int x : new int[]{ground[0], ground[2]}) for (int z : new int[]{ground[1], ground[3]}) dot(player, dust, x, door.getY() + y, z);
        dot(player, DOOR, door.getX(), door.getY(), door.getZ());
        dot(player, DOOR, door.getX(), door.getY() + 1, door.getZ());
        player.displayClientMessage(why.isEmpty() ? Component.translatable("hold.medievalrpg.works.here").withStyle(ChatFormatting.GREEN) : Component.translatable("hold.medievalrpg.no.works." + why).withStyle(ChatFormatting.RED), true);
    }

    private static void dot(ServerPlayer player, DustParticleOptions dust, int x, int y, int z) {
        player.serverLevel().sendParticles(player, dust, true, x + 0.5, y + 0.3, z + 0.5, 1, 0, 0, 0, 0);
    }

    /** Where the door would be: on the ground they look at. */
    @Nullable
    private static BlockPos aim(Player player) {
        var eye = player.getEyePosition();
        var hit = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? null : over(hit);
    }

    private static BlockPos over(BlockHitResult hit) {
        return hit.getDirection() == Direction.UP ? hit.getBlockPos().above() : hit.getBlockPos().relative(hit.getDirection());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return context.getPlayer() == null ? InteractionResult.PASS : use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player who, InteractionHand hand) {
        var stack = who.getItemInHand(hand);
        if (!(who instanceof ServerPlayer player)) return InteractionResultHolder.sidedSuccess(stack, true);
        var at = aim(player);
        var kind = kind(stack);
        var hold = kind == null ? null : Holds.get(player.server).at(BlockPos.of(tag(stack).getLong("hold")));
        if (at == null || hold == null || player.level() != player.server.overworld()) return InteractionResultHolder.fail(stack);
        String why = Masons.order(player, hold, kind, style(stack), at, player.getDirection().getOpposite());
        if (why.isEmpty()) stack.shrink(1);
        else player.displayClientMessage(Component.translatable("hold.medievalrpg.no." + why).withStyle(ChatFormatting.RED), true);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        var kind = kind(stack);
        return kind == null ? super.getName(stack) : Component.translatable("item.medievalrpg.building_plan.of", Component.translatable("hold.medievalrpg.kind." + kind.getSerializedName()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (kind(stack) != null) lines.add(Component.translatable("hold.medievalrpg.style." + style(stack).getSerializedName()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.medievalrpg.building_plan.about").withStyle(ChatFormatting.GRAY));
    }
}
