package rpg.medievalrpg.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import rpg.medievalrpg.client.skin.NpcSkinCache;
import rpg.medievalrpg.npc.MedievalVillagers;

public final class NpcRenderer extends MobRenderer<Villager, PlayerModel<Villager>> {
    private final NpcSkinCache skins;
    private final boolean slim;

    public NpcRenderer(EntityRendererProvider.Context context, NpcSkinCache skins, boolean slim) {
        super(context, new PlayerModel<Villager>(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim) {
            @Override
            public void setupAnim(Villager villager, float swing, float intensity, float age, float yaw, float pitch) {
                young = false; // The synchronized scale attribute already accounts for the life stage.
                super.setupAnim(villager, swing, intensity, age, yaw, pitch);
            }
        }, 0.45F);
        this.skins = skins;
        this.slim = slim;
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(Villager villager) {
        var identity = MedievalVillagers.identity(villager).orElse(null);
        String fallback = identity == null ? "steve" : switch (identity.race().getPath()) {
            case "dwarf" -> identity.female() ? "efe" : "sunny";
            case "elf", "dark_elf" -> identity.female() ? "alex" : "kai";
            case "orc", "beastfolk" -> identity.female() ? "makena" : "noor";
            default -> identity.female() ? "ari" : "steve";
        };
        ResourceLocation local = ResourceLocation.withDefaultNamespace("textures/entity/player/" + (slim ? "slim/" : "wide/") + fallback + ".png");
        return skins.texture(identity == null ? null : identity.skinUrl().orElse(null), local);
    }
}
