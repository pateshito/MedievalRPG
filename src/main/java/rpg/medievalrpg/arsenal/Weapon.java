package rpg.medievalrpg.arsenal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;

import java.util.List;

/** A weapon to strike with. What its sort does when it strikes is in {@link Fighting}, and what it does by its name in {@link RelicPowers}. */
public final class Weapon extends TieredItem implements Armed {
    private static final int HELD = 72_000;
    private final Kind kind;
    private final Make make;
    @Nullable
    private final Relic relic;

    Weapon(Properties properties, Kind kind, Make make, @Nullable Relic relic) {
        super(make.tier, properties(properties, relic).attributes(attributes(kind, make))
                .component(DataComponents.TOOL, kind == Kind.BATTLEAXE ? make.tier.createToolProperties(BlockTags.MINEABLE_WITH_AXE) : SwordItem.createToolProperties()));
        this.kind = kind;
        this.make = make;
        this.relic = relic;
    }

    /** One with a name does not burn, and there is no other like it. */
    static Properties properties(Properties properties, @Nullable Relic relic) {
        return relic == null ? properties : properties.rarity(relic.rarity == Rarity.COMMON ? Rarity.UNCOMMON : relic.rarity).fireResistant();
    }

    static ItemAttributeModifiers attributes(Kind kind, Make make) {
        var all = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, kind.damage + make.tier.getAttackDamageBonus(), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, kind.speed + make.speed(), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (kind.reach != 0) {
            all.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "reach"), kind.reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
        if (kind == Kind.QUARTERSTAFF) {
            all.add(Attributes.ATTACK_KNOCKBACK, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "push"), 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
        return all.build();
    }

    @Override
    public Kind kind() {
        return kind;
    }

    @Override
    public Make make() {
        return make;
    }

    @Override
    @Nullable
    public Relic relic() {
        return relic;
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return kind == Kind.BATTLEAXE || !player.isCreative();
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return true;
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
    }

    /** Only the curved blades cut whoever is beside as a sword does; the great ones have an arc of their own. */
    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        if (kind == Kind.BATTLEAXE) return ability == ItemAbilities.AXE_DIG;
        return ability == ItemAbilities.SWORD_SWEEP ? kind == Kind.KATANA || kind == Kind.SCIMITAR : ability == ItemAbilities.SWORD_DIG;
    }

    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return kind == Kind.BATTLEAXE;
    }

    // ---- with the other button: the staff blocks, and some with a name do what only they do

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (relic != null && relic.active() && hand == InteractionHand.MAIN_HAND && !player.getCooldowns().isOnCooldown(this)) {
            if (!(player instanceof ServerPlayer user)) return InteractionResultHolder.consume(stack);
            if (RelicPowers.use(user, relic, stack)) {
                user.getCooldowns().addCooldown(this, relic.rest());
                stack.hurtAndBreak(2, user, LivingEntity.getSlotForHand(hand));
                return InteractionResultHolder.success(stack);
            }
        }
        if (kind != Kind.QUARTERSTAFF) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return kind == Kind.QUARTERSTAFF ? UseAnim.BLOCK : UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity holder) {
        return kind == Kind.QUARTERSTAFF ? HELD : 0;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (relic != null && holder instanceof ServerPlayer player && (selected || player.getOffhandItem() == stack)) RelicPowers.held(player, relic, stack);
    }

    // ---- what they are

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return relic == null ? super.getEntityLifespan(stack, level) : Integer.MAX_VALUE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        describe(stack, tooltip);
    }

    /** The plain sword and axe of the metals that Minecraft has not got. */
    static final class Sword extends SwordItem implements Make.Made {
        private final Make make;

        Sword(Properties properties, Make make) {
            super(make.tier, properties.attributes(createAttributes(make.tier, 3F, (float) (-2.4 + make.speed()))));
            this.make = make;
        }

        @Override
        public Make make() {
            return make;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Armed.describe(make, tooltip);
        }
    }

    static final class Axe extends AxeItem implements Make.Made {
        private final Make make;

        Axe(Properties properties, Make make) {
            super(make.tier, properties.attributes(createAttributes(make.tier, make.tier.getAttackDamageBonus() < 2 ? 7 : make.tier.getAttackDamageBonus() < 3 ? 6 : 5, (float) (-3.1 + make.speed()))));
            this.make = make;
        }

        @Override
        public Make make() {
            return make;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Armed.describe(make, tooltip);
        }
    }
}
