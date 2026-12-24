package rpg.medievalrpg.hunter;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.progression.Vitals;

import java.util.List;

/** Gear that improves with the materials of monsters and takes their essences: a sword, a bow, a staff and armour. */
public interface HunterGear {
    /** Whether it is something to fight with and not something to wear: each essence does one thing in each. */
    default boolean weapon() {
        return true;
    }

    static GearState of(ItemStack stack) {
        return stack.getItem() instanceof HunterGear ? stack.getOrDefault(HunterItems.GEAR.get(), GearState.EMPTY) : GearState.EMPTY;
    }

    private static Component name(ItemStack stack, Component name) {
        int improvements = of(stack).improvements().size();
        return improvements == 0 ? name : name.copy().append(" +" + improvements);
    }

    private static void describe(ItemStack stack, boolean weapon, List<Component> tooltip) {
        var gear = of(stack);
        for (var essence : gear.essences()) {
            tooltip.add(Component.literal("◆ ").append(essence.title()).append(Component.translatable("hunter.medievalrpg.cost", essence.cost()))
                    .withStyle(style -> style.withColor(essence.color())));
            tooltip.add(Component.literal("  ").append(essence.effect(weapon)).withStyle(ChatFormatting.GRAY));
        }
        for (var mix : Mix.in(gear.essences())) {
            tooltip.add(Component.literal("✦ ").append(mix.title()).withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.literal("  ").append(mix.effect(weapon)).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable(gear.essences().isEmpty() ? "hunter.medievalrpg.gear.empty" : "hunter.medievalrpg.gear.humans")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Two worn out pieces joined come out as a new one: not if something would be lost with them. */
    private static boolean plain(ItemStack stack) {
        return of(stack).equals(GearState.EMPTY);
    }

    final class Sword extends SwordItem implements HunterGear {
        public Sword(Tier tier, Properties properties) {
            super(tier, properties);
        }

        @Override
        public Component getName(ItemStack stack) {
            return name(stack, super.getName(stack));
        }

        @Override
        public boolean isRepairable(ItemStack stack) {
            return super.isRepairable(stack) && plain(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            describe(stack, true, tooltip);
        }
    }

    final class Bow extends BowItem implements HunterGear {
        public Bow(Properties properties) {
            super(properties);
        }

        @Override
        public Component getName(ItemStack stack) {
            return name(stack, super.getName(stack));
        }

        @Override
        public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
            return repair.is(HunterItems.material(Prey.SKELETON));
        }

        @Override
        public boolean isRepairable(ItemStack stack) {
            return super.isRepairable(stack) && plain(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            describe(stack, true, tooltip);
        }
    }

    /** Shoots a straight bolt of magic for a little mana. */
    final class Staff extends Item implements HunterGear {
        static final double MANA = 3, DAMAGE = 5;
        static final int INTERVAL = 14;

        public Staff(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var staff = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer caster)) return InteractionResultHolder.consume(staff);
            if (!caster.hasInfiniteMaterials() && !Medievalrpg.vitals().spend(caster, Vitals.Resource.MANA, MANA)) {
                caster.displayClientMessage(Component.translatable("hunter.medievalrpg.no_mana"), true);
                return InteractionResultHolder.fail(staff);
            }
            caster.getCooldowns().addCooldown(this, INTERVAL);
            HunterPowers.bolt(caster, staff);
            staff.hurtAndBreak(1, caster, LivingEntity.getSlotForHand(hand));
            level.playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.6F, 1.5F);
            return InteractionResultHolder.success(staff);
        }

        @Override
        public Component getName(ItemStack stack) {
            return name(stack, super.getName(stack));
        }

        @Override
        public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
            return repair.is(HunterItems.material(Prey.CREEPER));
        }

        @Override
        public boolean isRepairable(ItemStack stack) {
            return super.isRepairable(stack) && plain(stack);
        }

        @Override
        public int getEnchantmentValue() {
            return 12;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.medievalrpg.hunter_staff.tooltip", (int) DAMAGE + of(stack).improvements().size(), (int) MANA)
                    .withStyle(ChatFormatting.GRAY));
            describe(stack, true, tooltip);
        }
    }

    final class Armor extends ArmorItem implements HunterGear {
        public Armor(Holder<ArmorMaterial> material, Type type, Properties properties) {
            super(material, type, properties);
        }

        @Override
        public boolean weapon() {
            return false;
        }

        /** The second layer looks like the monster whose essence was grafted first. HunterClient leaves out the empty ones. */
        @Override
        public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean inner) {
            var essences = of(stack).essences();
            if (essences.isEmpty() || layer != getMaterial().value().layers().get(1)) return null;
            return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/models/armor/hunter_" + essences.getFirst().getSerializedName()
                    + "_layer_" + (inner ? 2 : 1) + ".png");
        }

        @Override
        public Component getName(ItemStack stack) {
            return name(stack, super.getName(stack));
        }

        @Override
        public boolean isRepairable(ItemStack stack) {
            return super.isRepairable(stack) && plain(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            describe(stack, false, tooltip);
        }
    }
}
