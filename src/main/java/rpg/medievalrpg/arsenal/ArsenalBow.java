package rpg.medievalrpg.arsenal;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The longbow takes its time and hits hard and far; the short one is drawn at once. */
public final class ArsenalBow extends BowItem implements Armed {
    /** What a bow of the weakest material lasts besides its material. */
    static final int USES = 134;
    private final Kind kind;
    private final Make make;
    @Nullable
    private final Relic relic;

    ArsenalBow(Properties properties, Kind kind, Make make, @Nullable Relic relic) {
        super(Weapon.properties(properties, relic).durability(USES + make.tier.getUses()));
        this.kind = kind;
        this.make = make;
        this.relic = relic;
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

    /** Ticks it takes to draw it in full: 20 a plain bow. */
    public int draw() {
        int ticks = kind == Kind.LONGBOW ? 30 : 12;
        return make == Make.MITHRIL ? ticks * 4 / 5 : ticks;
    }

    float force() {
        return kind == Kind.LONGBOW ? 1.3F : 0.85F;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity holder, int left) {
        int all = getUseDuration(stack, holder);
        super.releaseUsing(stack, level, holder, all - (all - left) * MAX_DRAW_DURATION / draw());
    }

    @Override
    protected void shoot(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, List<ItemStack> arrows, float velocity, float inaccuracy, boolean crit, @Nullable LivingEntity target) {
        super.shoot(level, shooter, hand, weapon, arrows, velocity * force(), kind == Kind.LONGBOW ? inaccuracy * 0.4F : inaccuracy, crit, target);
    }

    @Override
    public AbstractArrow customArrow(AbstractArrow arrow, ItemStack projectile, ItemStack weapon) {
        arrow.setBaseDamage(arrow.getBaseDamage() + make.tier.getAttackDamageBonus() * 0.25);
        if (relic != null) RelicPowers.loosed(arrow, relic);
        return arrow;
    }

    @Override
    public int getEnchantmentValue() {
        return make.tier.getEnchantmentValue();
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return make.tier.getRepairIngredient().test(repair);
    }

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return relic == null ? super.getEntityLifespan(stack, level) : Integer.MAX_VALUE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        describe(stack, tooltip);
    }
}
