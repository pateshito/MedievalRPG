package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import rpg.medievalrpg.client.model.RaceArmorModel;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.player.character.CharacterAppearance;

/** Draws the mod's villagers with the low-poly model of their race and sex. */
public final class NpcRenderer extends MobRenderer<Villager, RaceModel<Villager>> {
    private final String key;

    public NpcRenderer(EntityRendererProvider.Context context, String key) {
        super(context, new RaceModel<>(context.bakeLayer(RaceModels.layer(key)), key), 0.45F);
        this.key = key;
        addLayer(new RaceArmorLayer<>(this, new RaceArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR), getModel(), true),
                new RaceArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR), getModel(), false), context.getModelManager(),
                (villager, slot) -> false));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public void render(Villager villager, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        getModel().setLook(look(villager), 0);
        getModel().wearing(!villager.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),
                !villager.getItemBySlot(EquipmentSlot.CHEST).isEmpty());
        super.render(villager, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Villager villager) {
        return RaceTextures.texture(key, look(villager));
    }

    /** Each villager's own look, picked from its UUID. Children have no beard; it grows when they come of age. */
    private CharacterAppearance look(Villager villager) {
        var look = RaceTextures.villager(villager.getUUID(), key);
        return villager.isBaby() ? look.withChoice(CharacterAppearance.BEARD, 0) : look;
    }

    @Override
    protected void scale(Villager villager, PoseStack pose, float partialTick) {
        super.scale(villager, pose, partialTick);
        float size = Looks.height(look(villager));
        pose.scale(size, size, size);
    }
}
