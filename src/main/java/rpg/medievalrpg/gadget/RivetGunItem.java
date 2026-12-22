package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.ScrapShot;
import rpg.medievalrpg.robot.SteamRobot;

import java.util.List;

/** Shoots a piece of scrap from the inventory each time. */
public final class RivetGunItem extends Item {
    private static final double DAMAGE = 5;
    private static final int INTERVAL = 14;

    public RivetGunItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var gun = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) return InteractionResultHolder.consume(gun);
        if (Gadgets.refuses(player)) return InteractionResultHolder.fail(gun);
        if (!player.hasInfiniteMaterials() && !SteamRobot.takeScrap(player.getInventory())) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.no_rivets"), true);
            return InteractionResultHolder.fail(gun);
        }
        var shot = new ScrapShot(level, player, (float) Gnomes.craft(player, DAMAGE));
        shot.setPos(player.getEyePosition().add(player.getLookAngle().scale(0.4)).subtract(0, 0.1, 0));
        shot.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 2.4F, 0.8F);
        level.addFreshEntity(shot);
        level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 0.7F, 1.5F);
        level.playSound(null, player.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.4F, 1.9F);
        player.getCooldowns().addCooldown(this, INTERVAL);
        gun.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        return InteractionResultHolder.consume(gun);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack with) {
        return with.is(Robots.SCRAP.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gadget.medievalrpg.gnomes").withStyle(ChatFormatting.DARK_GRAY));
    }
}
