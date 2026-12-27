package rpg.medievalrpg.arsenal;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mixin.ArrowAccess;
import rpg.medievalrpg.special.Later;

import java.util.List;

/** Its bolts go through one enemy and into the next; it has to rest between two shots. */
public final class ArsenalCrossbow extends CrossbowItem implements Armed {
    private static final int USES = 331, REST = 24;
    private final Make make;
    @Nullable
    private final Relic relic;

    ArsenalCrossbow(Properties properties, Make make, @Nullable Relic relic) {
        super(Weapon.properties(properties, relic).durability(USES + make.tier.getUses()).component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY));
        this.make = make;
        this.relic = relic;
    }

    @Override
    public Kind kind() {
        return Kind.HEAVY_CROSSBOW;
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
    public void performShooting(Level level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, float velocity, float inaccuracy, @Nullable LivingEntity target) {
        var loaded = weapon.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).getItems();
        super.performShooting(level, shooter, hand, weapon, velocity * 1.1F, inaccuracy * 0.5F, target);
        if (shooter instanceof Player player) player.getCooldowns().addCooldown(this, make == Make.MITHRIL ? REST * 4 / 5 : REST);
        // The other two bolts of the repeater come out of nothing, and nobody can pick them up.
        if (relic == Relic.REPEATER && level instanceof ServerLevel server && !loaded.isEmpty() && !loaded.getFirst().is(Items.FIREWORK_ROCKET)) {
            var bolt = loaded.getFirst().copyWithCount(1);
            for (int i = 1; i <= 2; i++) {
                Later.in(4 * i, () -> {
                    if (!shooter.isAlive() || shooter.level() != server || shooter.getItemInHand(hand) != weapon) return;
                    var next = bolt.copy();
                    next.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
                    shoot(server, shooter, hand, weapon, List.of(next), velocity * 1.1F, inaccuracy, false, target);
                });
            }
        }
    }

    @Override
    public AbstractArrow customArrow(AbstractArrow arrow, ItemStack projectile, ItemStack weapon) {
        arrow.setBaseDamage(arrow.getBaseDamage() + 1 + make.tier.getAttackDamageBonus() * 0.25);
        ((ArrowAccess) arrow).medievalrpg$pierce((byte) (arrow.getPierceLevel() + 1));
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
        super.appendHoverText(stack, context, tooltip, flag);
        describe(stack, tooltip);
    }
}
