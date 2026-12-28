package rpg.medievalrpg.arsenal;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.neoforge.common.ItemAbilities;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * How a weapon strikes. {@code ways}: its blows, one after the other. {@code angle}: how wide it reaches from side to side, in degrees.
 * {@code others}: what is left of the blow for those who are not the one aimed at, from 0 to 1.
 */
public record Style(List<Way> ways, double angle, double others) {
    /** Where a blow goes, and with it whom it reaches. */
    public enum Way {
        /** Level, from the strong side to the other and back: all who stand side by side. */
        ACROSS, BACK,
        /** From above: what is ahead, however high or low. */
        DOWN,
        /** With the point: all who stand one behind the other. */
        POINT;

        public boolean level() {
            return this == ACROSS || this == BACK;
        }
    }

    private static final List<Way> SIDES = List.of(Way.ACROSS, Way.BACK), ABOVE = List.of(Way.DOWN), AHEAD = List.of(Way.POINT);
    private static final Style SWORD = new Style(SIDES, 120, .5), AXE = new Style(ABOVE, 0, .5), TRIDENT = new Style(AHEAD, 0, .5);

    /** Null for what is no weapon to strike with. */
    @Nullable
    public static Style of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var kind = Armed.kind(stack);
        if (kind != null) return switch (kind) {
            case DAGGER, THROWING_KNIFE -> new Style(SIDES, 100, .5);
            case RAPIER -> new Style(List.of(Way.POINT, Way.BACK), 90, .5);
            case KATANA, SCIMITAR -> SWORD;
            case GREATSWORD -> new Style(SIDES, 150, .75);
            case BATTLEAXE, WARHAMMER, THROWING_AXE -> AXE;
            case SPEAR -> new Style(AHEAD, 0, .75);
            case HALBERD -> new Style(List.of(Way.DOWN, Way.POINT), 0, .75);
            case SCYTHE -> new Style(SIDES, 360, .6);
            case QUARTERSTAFF -> new Style(SIDES, 180, .5);
            default -> null;
        };
        if (stack.getItem() instanceof TridentItem) return TRIDENT;
        if (stack.getItem() instanceof MaceItem || stack.canPerformAction(ItemAbilities.AXE_DIG)) return AXE;
        return stack.getItem() instanceof SwordItem || stack.canPerformAction(ItemAbilities.SWORD_SWEEP) ? SWORD : null;
    }

    /** The blow number {@code step} of those given in a row, from 0. With a weapon in each hand each goes through its own. */
    public Way way(int step, boolean turns) {
        return ways.get(Math.floorMod(turns ? step / 2 : step, ways.size()));
    }

    /** Ticks until the blow of {@code player} lands: the heavier the weapon, the longer it takes to draw back. */
    public static int lands(Player player) {
        // The great mace of the game strikes while falling, and there is no time to lose.
        if (player.getMainHandItem().getItem() instanceof MaceItem && player.fallDistance > 1.5F) return 1;
        return Mth.clamp(Math.round(player.getCurrentItemAttackStrengthDelay() * .4F), 3, 10);
    }
}
