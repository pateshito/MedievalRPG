package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

import java.util.Locale;

/** A named sign and a coloured banner on either side of a service building's entrance path. */
public final class ShopSigns {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    record Style(DyeColor base, DyeColor emblem, ResourceKey<BannerPattern> pattern, DyeColor text) {}

    private ShopSigns() {}

    static Style style(StarterVillagePlan.Role role) {
        return switch (role) {
            case SMITHY -> new Style(DyeColor.GRAY, DyeColor.ORANGE, BannerPatterns.TRIANGLES_BOTTOM, DyeColor.ORANGE);
            case FARM -> new Style(DyeColor.YELLOW, DyeColor.GREEN, BannerPatterns.FLOWER, DyeColor.LIME);
            case MARKET -> new Style(DyeColor.PURPLE, DyeColor.WHITE, BannerPatterns.CURLY_BORDER, DyeColor.MAGENTA);
            case INN -> new Style(DyeColor.RED, DyeColor.ORANGE, BannerPatterns.CIRCLE_MIDDLE, DyeColor.ORANGE);
            case GUILD -> new Style(DyeColor.BLUE, DyeColor.YELLOW, BannerPatterns.RHOMBUS_MIDDLE, DyeColor.LIGHT_BLUE);
            case TOWN_HALL -> new Style(DyeColor.WHITE, DyeColor.BLUE, BannerPatterns.STRAIGHT_CROSS, DyeColor.BLUE);
            case BARRACKS -> new Style(DyeColor.BLACK, DyeColor.RED, BannerPatterns.CROSS, DyeColor.RED);
            case STOREHOUSE -> new Style(DyeColor.BROWN, DyeColor.LIGHT_GRAY, BannerPatterns.STRIPE_BOTTOM, DyeColor.WHITE);
            case HOME, PLAZA -> null;
        };
    }

    /**
     * @param entrance the door block on the building's edge
     * @param front    the direction the entrance faces
     * @param pathWidth width of the paved approach
     * @param ground   the Y of the walking surface in front of the door
     */
    public static boolean place(ServerLevel level, StarterVillagePlan.Role role, BlockPos entrance, Direction front,
                                int pathWidth, int ground) {
        var style = style(role);
        if (style == null) {
            return false;
        }
        var side = front.getClockWise();
        var step = entrance.relative(front).atY(ground);
        var signPos = step.relative(side, 1 - pathWidth);
        var bannerPos = step.relative(side, 2);
        int rotation = RotationSegment.convertToSegment(front);
        boolean placed = false;
        if (level.getBlockState(signPos).canBeReplaced() && level.getBlockState(signPos.above()).canBeReplaced()) {
            level.setBlock(signPos, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation), FLAGS);
            if (level.getBlockEntity(signPos) instanceof SignBlockEntity sign) {
                String key = "sign.medievalrpg." + role.name().toLowerCase(Locale.ROOT);
                var text = new SignText()
                        .setMessage(0, Component.literal("~ ✦ ~"))
                        .setMessage(1, Component.translatable(key))
                        .setMessage(2, Component.translatable(key + ".motto"))
                        .setMessage(3, Component.literal("~ ✦ ~"))
                        .setColor(style.text()).setHasGlowingText(true);
                sign.setText(text, true);
                sign.setText(text, false);
                sign.setWaxed(true);
                sign.setChanged();
            }
            placed = true;
        }
        if (level.getBlockState(bannerPos).canBeReplaced() && level.getBlockState(bannerPos.above()).canBeReplaced()) {
            level.setBlock(bannerPos, BannerBlock.byColor(style.base()).defaultBlockState()
                    .setValue(BannerBlock.ROTATION, rotation), FLAGS);
            if (level.getBlockEntity(bannerPos) instanceof net.minecraft.world.level.block.entity.BannerBlockEntity banner) {
                var patterns = level.registryAccess().registryOrThrow(Registries.BANNER_PATTERN);
                var layers = new BannerPatternLayers.Builder()
                        .add(patterns.getHolderOrThrow(style.pattern()), style.emblem())
                        .add(patterns.getHolderOrThrow(BannerPatterns.BORDER), style.emblem())
                        .build();
                var stack = new ItemStack(Items.WHITE_BANNER);
                stack.set(DataComponents.BANNER_PATTERNS, layers);
                banner.applyComponentsFromItemStack(stack);
                banner.setChanged();
            }
            placed = true;
        }
        if (placed) {
            level.sendBlockUpdated(signPos, level.getBlockState(signPos), level.getBlockState(signPos), FLAGS);
            level.sendBlockUpdated(bannerPos, level.getBlockState(bannerPos), level.getBlockState(bannerPos), FLAGS);
        }
        return placed;
    }
}
