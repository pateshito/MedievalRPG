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
import rpg.medievalrpg.client.model.MixedModels;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.npc.NpcIdentity;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Draws the mod's villagers with the low-poly model of their race and sex. */
public final class NpcRenderer extends MobRenderer<Villager, RaceModel<Villager>> {
    /** Above this many remembered villagers the looks are forgotten and worked out again. */
    private static final int REMEMBERED = 1_024;
    private final String key;
    private final Map<UUID, Outward> adults = new HashMap<>(), children = new HashMap<>();

    /** What never changes in how a villager looks, worked out from its UUID once instead of several times a frame. */
    private record Outward(CharacterAppearance look, String skin) {}

    /** For those with parts of several races, how each looks; null in the renderers of a single race. */
    private final Map<UUID, Known> mixed;

    private record Known(Genes genes, boolean child, MixedModels.Mix mix) {}

    public NpcRenderer(EntityRendererProvider.Context context, String key) {
        this(context, key, new RaceModel<Villager>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), false);
    }

    /** For everybody whose body is put together like {@code mix}. */
    NpcRenderer(EntityRendererProvider.Context context, MixedModels.Mix mix) {
        this(context, mix.keys().getFirst(), MixedModels.model(mix, key -> context.bakeLayer(RaceModels.layer(key))), true);
    }

    private NpcRenderer(EntityRendererProvider.Context context, String key, RaceModel<Villager> model, boolean mixed) {
        super(context, model, 0.45F);
        this.key = key;
        this.mixed = mixed ? new HashMap<>() : null;
        addLayer(new RaceArmorLayer<>(this, new RaceArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR), getModel(), true),
                new RaceArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR), getModel(), false), context.getModelManager(),
                (villager, slot) -> false));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public void render(Villager villager, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (mixed != null) MixedModels.dress(getModel(), mix(villager));
        else getModel().setLook(look(villager), 0);
        getModel().wearing(!villager.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),
                !villager.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), !villager.getItemBySlot(EquipmentSlot.LEGS).isEmpty());
        super.render(villager, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Villager villager) {
        if (mixed != null) return mix(villager).texture();
        var outward = outward(villager);
        return RaceTextures.texture(key, outward.look(), outward.skin());
    }

    private MixedModels.Mix mix(Villager villager) {
        var genes = villager.getData(ModAttachments.NPC_IDENTITY).flatMap(NpcIdentity::genes).orElseThrow();
        var known = mixed.get(villager.getUUID());
        if (known == null || known.child() != villager.isBaby() || known.genes() != genes) {
            known = new Known(genes, villager.isBaby(), MixedModels.of(genes, villager.getData(ModAttachments.NPC_IDENTITY).orElseThrow().female(), villager.isBaby()));
            if (mixed.size() >= REMEMBERED) mixed.clear();
            mixed.put(villager.getUUID(), known);
        }
        return known.mix();
    }

    /** Each villager's own look, picked from its UUID. Children have no beard; it grows when they come of age. */
    private Outward outward(Villager villager) {
        boolean child = villager.isBaby();
        var known = child ? children : adults;
        var found = known.get(villager.getUUID());
        if (found == null) {
            var identity = villager.getData(ModAttachments.NPC_IDENTITY);
            // Those born of known parents look like them.
            var look = identity.flatMap(NpcIdentity::genes).map(genes -> genes.part(Genes.HEAD).look()).orElseGet(() -> RaceTextures.villager(villager.getUUID(), key,
                    identity.map(one -> one.breed(villager.getUUID())).orElseGet(() -> Breed.of(villager.getUUID()))));
            if (child && !look.breed().bare()) look = look.withChoice(CharacterAppearance.BEARD, 0);
            found = new Outward(look, RaceTextures.id(key, look));
            if (known.size() >= REMEMBERED) known.clear();
            known.put(villager.getUUID(), found);
        }
        return found;
    }

    private CharacterAppearance look(Villager villager) {
        return outward(villager).look();
    }

    @Override
    protected void scale(Villager villager, PoseStack pose, float partialTick) {
        super.scale(villager, pose, partialTick);
        float size = mixed != null ? mix(villager).height() : Looks.height(key, look(villager));
        pose.scale(size, size, size);
    }
}
