package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.robot.Gnomes;

/** Heals the gnome, or the hurt companion they point at, and needs a while to fill again. */
public final class TonicInjectorItem extends GnomeTool {
    private static final double HEALS = 4;
    private static final double MOST = 10;
    static final int INTERVAL = 400;

    public TonicInjectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var injector = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) return InteractionResultHolder.consume(injector);
        if (Gadgets.refuses(player)) return InteractionResultHolder.fail(injector);
        if (player.getHealth() >= player.getMaxHealth()) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.healthy"), true);
            return InteractionResultHolder.fail(injector);
        }
        inject(player, player, injector, hand);
        return InteractionResultHolder.consume(injector);
    }

    /** Whoever is pointed at, if hurt: before they answer to the click in their own way, as the villagers that talk. */
    static void onPointed(PlayerInteractEvent.EntityInteract event) {
        var injector = event.getItemStack();
        var user = event.getEntity();
        if (!(injector.getItem() instanceof TonicInjectorItem) || Unusable.is(injector) || user.isSpectator()
                || !(event.getTarget() instanceof LivingEntity target) || !friend(target)
                || !target.isAlive() || target.getHealth() >= target.getMaxHealth() || user.getCooldowns().isOnCooldown(injector.getItem())) return;
        if (user instanceof ServerPlayer player) {
            if (Gadgets.refuses(player)) return;
            inject(player, target, injector, event.getHand());
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        event.setCanceled(true);
    }

    private static boolean friend(LivingEntity target) {
        return target instanceof Player || target instanceof AbstractVillager || target instanceof net.minecraft.world.entity.animal.Animal && !(target instanceof Enemy);
    }

    private static void inject(ServerPlayer player, LivingEntity target, ItemStack injector, InteractionHand hand) {
        target.heal((float) Math.min(MOST, Gnomes.craft(player, HEALS)));
        player.serverLevel().sendParticles(ParticleTypes.HEART, target.getX(), target.getY(0.8), target.getZ(), 5, 0.3, 0.3, 0.3, 0);
        player.level().playSound(null, target.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.8F, 1.6F);
        player.level().playSound(null, target.blockPosition(), SoundEvents.PISTON_CONTRACT, SoundSource.PLAYERS, 0.3F, 2);
        player.getCooldowns().addCooldown(injector.getItem(), INTERVAL);
        injector.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
    }
}
