package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.RobotArms;

import java.util.List;

/** Breathes fire on everybody in front, close by, while the button is held. It burns coal and sets no block alight. */
public final class BlowtorchItem extends GnomeTool {
    private static final double DAMAGE = 2.5;
    private static final double REACH = 4.5;
    private static final int INTERVAL = 10;
    /** Puffs in a piece of coal: six seconds. */
    static final int COAL = 12;

    public BlowtorchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var torch = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) return InteractionResultHolder.consume(torch);
        if (Gadgets.refuses(player)) return InteractionResultHolder.fail(torch);
        if (!Gadgets.burn(player, torch, COAL)) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.no_coal"), true);
            return InteractionResultHolder.fail(torch);
        }
        breathe(player.serverLevel(), player);
        player.getCooldowns().addCooldown(this, INTERVAL);
        torch.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        return InteractionResultHolder.consume(torch);
    }

    private static void breathe(ServerLevel level, ServerPlayer player) {
        var eye = player.getEyePosition();
        var look = player.getLookAngle();
        double damage = Gnomes.craft(player, DAMAGE);
        for (var target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(REACH),
                target -> RobotArms.mayHurt(player, target) && !(target instanceof AbstractVillager))) {
            var to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > REACH + target.getBbWidth() / 2 || to.normalize().dot(look) < 0.75 || !player.hasLineOfSight(target)) continue;
            RobotArms.strike(player, player, target, damage, 0);
            target.igniteForSeconds(3);
        }
        for (int i = 1; i <= 5; i++) {
            var at = eye.add(look.scale(0.85 * i)).subtract(0, 0.2, 0);
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 3 + i, 0.09 * i, 0.07 * i, 0.09 * i, 0.02);
        }
        var end = eye.add(look.scale(REACH));
        level.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 5, 0.3, 0.2, 0.3, 0.02);
        level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.4F, 1.5F);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !now.is(before.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(1, Component.translatable("gadget.medievalrpg.fuel", (stack.getOrDefault(Gadgets.FUEL.get(), 0) * INTERVAL + 19) / 20).withStyle(ChatFormatting.GOLD));
    }
}
