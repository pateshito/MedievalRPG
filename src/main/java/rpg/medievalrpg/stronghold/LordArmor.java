package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The armour of each lord, as strong as netherite and with a gift for whoever wears the four pieces. Only they have it. Its
 * textures and icons are drawn by {@code tools/lord_art.py} and what it looks like on them by {@code tools/armor_looks.py}.
 */
public final class LordArmor {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Medievalrpg.MODID);
    private static final Map<LordKind, Map<EquipmentSlot, DeferredItem<ArmorItem>>> PIECES = new EnumMap<>(LordKind.class);
    private static final int EVERY = 40;

    static {
        for (var kind : LordKind.values()) {
            var material = MATERIALS.register(kind.id(), () -> new ArmorMaterial(
                    Map.of(ArmorItem.Type.HELMET, 3, ArmorItem.Type.CHESTPLATE, 8, ArmorItem.Type.LEGGINGS, 6, ArmorItem.Type.BOOTS, 3, ArmorItem.Type.BODY, 11),
                    15, SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(Items.NETHERITE_INGOT),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, kind.id()))), 3, 0.1F));
            var pieces = new EnumMap<EquipmentSlot, DeferredItem<ArmorItem>>(EquipmentSlot.class);
            for (var type : List.of(ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS)) {
                pieces.put(type.getSlot(), ITEMS.registerItem(kind.id() + "_" + type.getName(), properties -> new Piece(kind, material, type, properties),
                        new Item.Properties().durability(type.getDurability(40)).fireResistant().rarity(Rarity.EPIC)));
            }
            PIECES.put(kind, pieces);
        }
    }

    private LordArmor() {}

    private static final class Piece extends ArmorItem {
        private final LordKind kind;

        Piece(LordKind kind, Holder<ArmorMaterial> material, Type type, Properties properties) {
            super(material, type, properties);
            this.kind = kind;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.medievalrpg.lord_set").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.medievalrpg.lord_set." + kind.id()).withStyle(ChatFormatting.GOLD));
        }
    }

    public static List<Item> of(LordKind kind) {
        return PIECES.get(kind).values().stream().<Item>map(DeferredItem::get).toList();
    }

    public static Item piece(LordKind kind, EquipmentSlot slot) {
        return PIECES.get(kind).get(slot).get();
    }

    public static List<Item> items() {
        return Stream.of(LordKind.values()).flatMap(kind -> of(kind).stream()).toList();
    }

    /** The lord whose four pieces {@code wearer} has on, or null. */
    @Nullable
    public static LordKind worn(LivingEntity wearer) {
        if (!(wearer.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof Piece chest)) return null;
        for (var slot : PIECES.get(chest.kind).keySet()) {
            if (!(wearer.getItemBySlot(slot).getItem() instanceof Piece piece) || piece.kind != chest.kind) return null;
        }
        return chest.kind;
    }

    private static void gift(Player player, LordKind kind) {
        switch (kind) {
            case WARLORD -> give(player, MobEffects.DAMAGE_BOOST, 60);
            case BOMB_KING -> give(player, MobEffects.DIG_SPEED, 60);
            case NIGHT_MATRON -> {
                give(player, MobEffects.MOVEMENT_SPEED, 60);
                give(player, MobEffects.NIGHT_VISION, 300);
            }
            case MOUNTAIN_EATER -> {
                if (!player.isOnFire() && player.tickCount % (EVERY * 2) == 0) player.heal(1);
            }
            case TIDE_LORD -> {
                give(player, MobEffects.WATER_BREATHING, 60);
                if (player.isInWaterOrBubble()) give(player, MobEffects.DOLPHINS_GRACE, 60);
                if (player.isInWaterOrRain() && player.tickCount % (EVERY * 2) == 0) player.heal(1);
            }
            case ARCHDEMON -> give(player, MobEffects.FIRE_RESISTANCE, 60);
            case DARK_KING -> {
                give(player, MobEffects.DAMAGE_BOOST, 60);
                give(player, MobEffects.DAMAGE_RESISTANCE, 60);
            }
            case FALLEN_CHAMPION -> {
                give(player, MobEffects.DAMAGE_RESISTANCE, 60);
                if (player.getHealth() < player.getMaxHealth() * 0.4F) player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, true, false, true));
            }
            case SMUGGLER_QUEEN -> {
                give(player, MobEffects.MOVEMENT_SPEED, 60);
                give(player, MobEffects.LUCK, 60);
                // Whoever crouches in her clothes is lost from sight.
                if (player.isCrouching()) for (var mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), mob -> mob.getTarget() == player && !(mob instanceof Lord))) {
                    mob.setTarget(null);
                    mob.setLastHurtByMob(null);
                }
            }
            case FORGE_MASTER -> {
                give(player, MobEffects.FIRE_RESISTANCE, 60);
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 1, true, false, true));
            }
            // What he looks at is badly written: those who come at one are slow and weak.
            case CORRECTOR -> {
                for (var mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(9), mob -> mob.getTarget() == player)) {
                    mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, true, true), player);
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, true, true), player);
                }
            }
            // That of the archmage is in VitalsService: her mana comes back twice as fast.
            case LICH, PLAGUE_KING, LOST_ARCHMAGE -> {}
        }
    }

    private static void give(Player player, Holder<MobEffect> effect, int ticks) {
        player.addEffect(new MobEffectInstance(effect, ticks, 0, true, false, true));
    }

    static void register(IEventBus bus) {
        MATERIALS.register(bus);
        ITEMS.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            var player = event.getEntity();
            if (player.level().isClientSide || player.tickCount % EVERY != 0) return;
            var kind = worn(player);
            if (kind != null) gift(player, kind);
        });
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Applicable event) -> {
            var effect = event.getEffectInstance();
            if (effect == null || !(effect.is(MobEffects.POISON) || effect.is(MobEffects.WITHER) || effect.is(MobEffects.HUNGER))) return;
            var kind = worn(event.getEntity());
            if (kind == LordKind.LICH && effect.is(MobEffects.WITHER) || kind == LordKind.PLAGUE_KING && !effect.is(MobEffects.WITHER)) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        });
        NeoForge.EVENT_BUS.addListener(BossPowers::strike);
        NeoForge.EVENT_BUS.addListener(BossPowers::soften);
    }
}
