package rpg.medievalrpg.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.LockPackets;
import rpg.medievalrpg.registry.ModItems;

/**
 * Picking the lock of a village chest. The mouse, or the arrow keys, tilt the pick; a click or the space bar turn the
 * lock, which goes further the nearer the pick is to the right angle. The world goes on meanwhile, so the background is
 * left clear to see who comes.
 */
final class LockpickScreen extends MedievalScreen {
    private static final int WIDTH = 212, HEIGHT = 196;
    private static final ResourceLocation PLATE = texture("plate"), CYLINDER = texture("cylinder"), PICK = texture("pick"), WRENCH = texture("wrench");
    /** Ticks the lock takes to go as far as it can and to come back. */
    private static final int TURN = 5, BACK = 4;

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void setup(FMLClientSetupEvent event) {
            LockPackets.setScreenHandler(LockpickScreen::receive);
        }
    }

    private final int tier;
    private int picks;
    private float pick = 1;
    private float suspicion, shownSuspicion;
    /** 0 with the pick lying to the left, 180 to the right. */
    private float angle = 90;
    /** How far the last turn went, and ticks since it. */
    private float reached;
    private int since = 1_000;
    private boolean waiting, snapped;

    private LockpickScreen(LockPackets.Open open) {
        super(Component.translatable("lock.medievalrpg.title"));
        tier = open.tier();
        picks = open.picks();
        suspicion = shownSuspicion = open.suspicion();
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/gui/lock/" + name + ".png");
    }

    private static void receive(CustomPacketPayload packet) {
        var game = Minecraft.getInstance();
        if (packet instanceof LockPackets.Open open) {
            game.setScreen(new LockpickScreen(open));
        } else if (game.screen instanceof LockpickScreen screen) {
            switch (packet) {
                case LockPackets.Turned turned -> screen.turned(turned);
                case LockPackets.Watched watched -> screen.suspicion = watched.suspicion();
                case LockPackets.Close ignored -> game.setScreen(null);
                default -> {}
            }
        }
    }

    private void turned(LockPackets.Turned packet) {
        waiting = false;
        reached = packet.turned();
        since = 0;
        snapped = packet.broke();
        picks = packet.picks();
        pick = packet.pick();
        suspicion = packet.suspicion();
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
    }

    /** No veil over the world: the thief has to keep an eye on it. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        MedievalGui.window(graphics, font, heading(), left, top, panelWidth, panelHeight);
    }

    private int middleX() {
        return left + panelWidth / 2;
    }

    private int middleY() {
        return top + 78;
    }

    /** Whether the lock is on its way or open, so that the pick cannot be moved. */
    private boolean moving() {
        return waiting || since < TURN + BACK || reached >= 1;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (moving()) return;
        double dx = x - middleX(), dy = middleY() - y;
        if (dx * dx + dy * dy < 16) return;
        // Under the lock, the pick stays at the nearest end.
        angle = dy < 0 ? dx < 0 ? 0 : 180 : 180 - (float) Math.toDegrees(Math.atan2(dy, dx));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if (button != 0) return false;
        mouseMoved(x, y);
        turn();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            turn();
            return true;
        }
        int way = key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A ? -1 : key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D ? 1 : 0;
        if (way != 0) {
            if (!moving()) angle = Mth.clamp(angle + way * (hasShiftDown() ? 1 : 4), 0, 180);
            return true;
        }
        if (minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void turn() {
        if (moving() || picks <= 0) return;
        waiting = true;
        PacketDistributor.sendToServer(new LockPackets.Turn(angle));
    }

    @Override
    public void onClose() {
        PacketDistributor.sendToServer(LockPackets.Leave.INSTANCE);
        super.onClose();
    }

    @Override
    public void tick() {
        since = Math.min(since + 1, 1_000);
        // An answer that never came does not leave the lock stuck.
        if (waiting && since > 40 && since < 1_000) waiting = false;
        shownSuspicion += (suspicion - shownSuspicion) * 0.35F;
    }

    /** How far the cylinder is turned now, 0 to 1. */
    private float turning(float partial) {
        if (waiting) return 0;
        float time = since + partial;
        if (time < TURN || reached >= 1) return reached * Mth.clamp(time / TURN, 0, 1);
        return reached * Mth.clamp(1 - (time - TURN) / BACK, 0, 1);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        int x = middleX(), y = middleY();
        graphics.blit(PLATE, x - 56, y - 56, 0, 0, 112, 112, 112, 112);
        // It trembles where it can go no further.
        float turning = turning(partial), time = since + partial;
        float shake = reached < 1 && !waiting && time > TURN - 2 && time < TURN + 1.5F ? Mth.sin(time * 9) * 2.5F : 0;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(turning * 90 + shake));
        graphics.blit(CYLINDER, -24, -24, 0, 0, 48, 48, 48, 48);
        graphics.blit(WRENCH, -4, 8, 0, 0, 8, 52, 8, 52);
        pose.popPose();
        boolean gone = snapped && time < TURN + BACK;
        if (picks > 0 || gone) {
            pose.pushPose();
            pose.translate(x, y - 5, 10);
            pose.mulPose(Axis.ZP.rotationDegrees(180 + angle + shake));
            if (gone && time > TURN) {
                // The half with the handle falls off.
                pose.translate(0, (time - TURN) * -3, 0);
                graphics.blit(PICK, 24, -3, 24, 0, 50, 7, 74, 7);
            } else {
                graphics.blit(PICK, 0, -3, 0, 0, 74, 7, 74, 7);
            }
            pose.popPose();
        }

        int row = top + 142;
        graphics.renderItem(new ItemStack(ModItems.lockpick()), left + 16, row - 5);
        MedievalGui.ink(graphics, font, Component.literal("× " + picks), left + 34, row);
        MedievalGui.meter(graphics, MedievalGui.BAR_STAMINA, left + 58, row - 1, 44, 9, pick);
        var name = Component.translatable("lock.medievalrpg.tier." + Mth.clamp(tier, 0, 2));
        MedievalGui.ink(graphics, font, name, left + panelWidth - 16 - font.width(name), row, MedievalGui.INK_SOFT);

        row += 14;
        boolean seen = shownSuspicion >= 34;
        var label = Component.translatable("lock.medievalrpg.suspicion");
        MedievalGui.ink(graphics, font, label, left + 16, row, seen ? MedievalGui.CRIMSON : MedievalGui.INK);
        int bar = left + 22 + font.width(label);
        MedievalGui.meter(graphics, MedievalGui.STATUS_SPRITES.get(1), bar, row - 1, left + panelWidth - 16 - bar, 9, shownSuspicion / 100);
        MedievalGui.centered(graphics, font, Component.translatable("lock.medievalrpg.help"), x, row + 16, MedievalGui.INK_SOFT);
    }
}
