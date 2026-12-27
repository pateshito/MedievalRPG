package rpg.medievalrpg.arsenal;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Knives and axes to throw. They are never spent: they lie where they fell until somebody picks them up, and those with a name come back. */
public final class ThrowingWeapon extends Item implements Armed {
    /** Knives of the wanderer thrown at once, and the degrees between them. */
    private static final int FAN = 3, SPREAD = 9;
    private final Kind kind;
    private final Make make;
    @Nullable
    private final Relic relic;

    ThrowingWeapon(Properties properties, Kind kind, Make make, @Nullable Relic relic) {
        super(Weapon.properties(properties, relic).stacksTo(relic == null ? 16 : 1).attributes(Weapon.attributes(kind, make)));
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

    /** What it does where it hits. */
    float damage() {
        return 1 + kind.damage + make.tier.getAttackDamageBonus() + (kind == Kind.THROWING_AXE ? 1 : 0);
    }

    private int rest() {
        int ticks = kind == Kind.THROWING_AXE ? 22 : 8;
        return make == Make.MITHRIL ? ticks * 4 / 5 : ticks;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.5F, kind == Kind.THROWING_AXE ? 0.9F : 1.6F);
        if (level instanceof ServerLevel server) {
            int count = relic == Relic.STAR_KNIVES ? FAN : 1;
            for (int i = 0; i < count; i++) {
                var thrown = new Thrown(server, player, stack.copyWithCount(1));
                // Only the first is the true one.
                if (player.hasInfiniteMaterials() || i > 0) thrown.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                if (i > 0) thrown.shadow();
                thrown.shootFromRotation(player, player.getXRot(), player.getYRot() + (i == 0 ? 0 : i == 1 ? SPREAD : -SPREAD), 0, kind == Kind.THROWING_AXE ? 1.7F : 2.3F, 0.5F);
                server.addFreshEntity(thrown);
            }
        }
        player.getCooldowns().addCooldown(this, rest());
        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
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
