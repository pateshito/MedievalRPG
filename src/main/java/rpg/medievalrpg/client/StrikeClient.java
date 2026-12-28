package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.arsenal.Strikes;
import rpg.medievalrpg.arsenal.Style;
import rpg.medievalrpg.client.model.RaceModel;

/**
 * The click that strikes with a weapon. It gives a blow, also at the air, unless there is only a block ahead to break. A click a little
 * too early waits for its turn, and with the button held one blow follows the other.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class StrikeClient {
    /** Ticks a click waits, and those after which the blows start again from the first. */
    private static final int WAITS = 6, ROW = 14;
    private static boolean held;
    private static int asked, step, last;

    private StrikeClient() {}

    /** After ships and robots, which have uses of their own for a click. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (!event.isAttack() || player == null || player.isSpectator()) return;
        var style = Style.of(player.getMainHandItem());
        if (style == null || minecraft.hitResult == null) return;
        if (minecraft.hitResult.getType() == HitResult.Type.BLOCK && !held && (minecraft.gameMode.isDestroying() || !threatened(player, style))) return;
        event.setSwingHand(false);
        event.setCanceled(true);
        if (held && minecraft.options.keyAttack.isDown() && asked > 0) return;
        held = true;
        asked = WAITS;
        strike(player);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.screen != null || Style.of(player.getMainHandItem()) == null) {
            held = false;
            asked = 0;
            return;
        }
        if (held && !minecraft.options.keyAttack.isDown()) held = false;
        if (asked > 0) asked--;
        if (held || asked > 0) strike(player);
    }

    /** Whether there is an enemy to strike instead of the block ahead. */
    private static boolean threatened(LocalPlayer player, Style style) {
        return !Strikes.around(player, style, next(player, style), target -> target instanceof Enemy).isEmpty();
    }

    private static Style.Way next(LocalPlayer player, Style style) {
        return style.way(tired(player) ? 0 : step, Strikes.takeTurns(player));
    }

    private static boolean tired(LocalPlayer player) {
        return player.tickCount < last || player.tickCount - last > player.getCurrentItemAttackStrengthDelay() + ROW;
    }

    private static void strike(LocalPlayer player) {
        if (player.isHandsBusy() || player.isUsingItem() || player.getAttackStrengthScale(0) < 1) return;
        if (tired(player)) step = 0;
        PacketDistributor.sendToServer(new Strikes.Ask(step));
        give(player, step++);
        player.resetAttackStrengthTicker();
        last = player.tickCount;
        asked = 0;
    }

    /** The movement of the blow number {@code step}. */
    static void give(AbstractClientPlayer player, int step) {
        boolean turns = Strikes.takeTurns(player), second = turns && step % 2 != 0;
        move(player, Style.of(second ? player.getOffhandItem() : player.getMainHandItem()).way(step, turns), second, Style.lands(player));
    }

    private static void move(AbstractClientPlayer player, Style.Way way, boolean second, int ticks) {
        RaceModel.strikes(player, way, second, ticks, Mth.clamp((player.getCurrentItemAttackStrengthDelay() - 9) / 14, 0, 1));
        player.swinging = true;
        player.swingTime = -1;
        player.swingingArm = second ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** Somebody else strikes. */
    static void show(Strikes.Shown shown) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(shown.who()) instanceof AbstractClientPlayer player) move(player, Style.Way.values()[Mth.clamp(shown.way(), 0, 3)], shown.other(), shown.ticks());
    }
}
