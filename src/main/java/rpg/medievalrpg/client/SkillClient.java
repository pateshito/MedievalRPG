package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillState;
import rpg.medievalrpg.registry.ModAttachments;

/**
 * Z, X and C use the three equipped active skills and V the ultimate one, and slots beside the hotbar show them with their cooldown.
 * In vanilla, X and C only act while held together with a number key in creative mode to save and load hotbars, so
 * the skill keys get a conflict context of their own: they work in game and are not reported as clashing with those.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class SkillClient {
    private static final String CATEGORY = "key.categories.medievalrpg";
    /** In game like {@link KeyConflictContext#IN_GAME}, but only clashes with other skill keys. */
    static final IKeyConflictContext SKILL_KEYS = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this;
        }
    };
    static final KeyMapping[] KEYS = {
            key("key.medievalrpg.skill_1", GLFW.GLFW_KEY_Z),
            key("key.medievalrpg.skill_2", GLFW.GLFW_KEY_X),
            key("key.medievalrpg.skill_3", GLFW.GLFW_KEY_C),
            key("key.medievalrpg.ultimate", GLFW.GLFW_KEY_V)};
    static final int SLOT = 20;

    private SkillClient() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping(name, SKILL_KEYS, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        for (var key : KEYS) event.register(key);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        rpg.medievalrpg.networking.RoyalPackets.setScreenHandler(open -> {
            var game = Minecraft.getInstance();
            if (game.player != null) game.setScreen(new KingScreen(open));
        });
        SkillPackets.setScreenHandler(open -> {
            var game = Minecraft.getInstance();
            if (game.player != null && !(game.screen instanceof QuestScreen)) {
                game.setScreen(new QuestScreen(open.giver()));
            }
        });
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "skill_slots"),
                (graphics, delta) -> renderSlots(graphics));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        for (int slot = 0; slot < KEYS.length; slot++) {
            while (KEYS[slot].consumeClick()) {
                if (game.player != null && game.screen == null && game.getConnection() != null && !game.player.isSpectator()) {
                    PacketDistributor.sendToServer(new SkillPackets.Use(slot));
                }
            }
        }
    }

    static SkillPackets.Snapshot snapshot() {
        var game = Minecraft.getInstance();
        return game.player == null ? null : game.player.getData(ModAttachments.CLIENT_SKILLS).orElse(null);
    }

    /** The skill on key {@code index}: one of the slots, or the ultimate of the class once learned. */
    static java.util.Optional<ResourceLocation> skillOn(SkillPackets.Snapshot snapshot, int index) {
        if (index != SkillState.ULTIMATE) return snapshot.slot(index);
        return ultimate(snapshot).map(SkillCatalog.Skill::id).filter(snapshot.unlocked()::contains);
    }

    /** The ultimate skill of the player's class, learned or not. */
    static java.util.Optional<SkillCatalog.Skill> ultimate(SkillPackets.Snapshot snapshot) {
        var archetype = snapshot == null || snapshot.archetype().isEmpty() ? null : ResourceLocation.tryParse(snapshot.archetype());
        return archetype == null ? java.util.Optional.empty() : SkillCatalog.get().ultimate(archetype);
    }

    /** Fraction of the cooldown still to wait, 0 when ready. */
    static double cooling(SkillPackets.Snapshot snapshot, ResourceLocation skill) {
        var level = Minecraft.getInstance().level;
        if (level == null) return 0;
        return snapshot.cooldown(skill).map(cooldown -> {
            long left = cooldown.readyAt() - level.getGameTime();
            return left <= 0 || cooldown.duration() <= 0 ? 0.0 : Math.min(1.0, left / (double) cooldown.duration());
        }).orElse(0.0);
    }

    /** One skill slot: frame, icon, darkened cooldown sweep from the top and the key in the corner. */
    static void drawSlot(GuiGraphics graphics, SkillPackets.Snapshot snapshot, int index, int x, int y) {
        var game = Minecraft.getInstance();
        graphics.blitSprite(MedievalGui.SLOT, x, y, SLOT, SLOT);
        var skill = skillOn(snapshot, index).flatMap(id -> SkillCatalog.get().skill(id)).orElse(null);
        if (skill != null) {
            SkillIcons.draw(graphics, skill, x + 2, y + 2);
            double cooling = cooling(snapshot, skill.id());
            if (cooling > 0) {
                int shade = (int) Math.ceil((SLOT - 2) * cooling);
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(x + 1, y + SLOT - 1 - shade, x + SLOT - 1, y + SLOT - 1, 0xA0100A06);
                graphics.pose().popPose();
            }
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        var label = KEYS[index].getTranslatedKeyMessage().getString();
        if (label.length() > 2) label = label.substring(0, 2);
        graphics.drawString(game.font, label, x + SLOT - 1 - game.font.width(label), y + SLOT - 8, MedievalGui.CREAM, true);
        graphics.pose().popPose();
    }

    private static void renderSlots(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (game.options.hideGui || game.player == null || game.player.isSpectator()) return;
        var snapshot = snapshot();
        boolean any = snapshot != null && snapshot.unlocked().stream().anyMatch(id -> SkillCatalog.get().skill(id).filter(SkillCatalog.Skill::active).isPresent());
        // Right of the hotbar, leaving room for the off-hand slot vanilla draws there for left-handed players.
        int x = graphics.guiWidth() / 2 + 91 + 8;
        boolean leftHanded = game.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        if (leftHanded && !game.player.getOffhandItem().isEmpty()) {
            x += 29;
        } else if (!leftHanded && game.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR) {
            x += 22;
        }
        int y = graphics.guiHeight() - SLOT - 1;
        if (!any) {
            PowerHud.draw(graphics, x, y);
            return;
        }
        for (int index = 0; index < SkillState.SLOTS; index++) {
            drawSlot(graphics, snapshot, index, x + index * (SLOT + 1), y);
        }
        SpecialHud.draw(graphics, snapshot, x, y - 2);
        boolean ultimate = skillOn(snapshot, SkillState.ULTIMATE).isPresent();
        PowerHud.draw(graphics, x + (SkillState.ULTIMATE + (ultimate ? 1 : 0)) * (SLOT + 1) + (ultimate ? 6 : 3), y);
        if (ultimate) {
            drawSlot(graphics, snapshot, SkillState.ULTIMATE, x + SkillState.ULTIMATE * (SLOT + 1) + 3, y);
        }
    }
}
