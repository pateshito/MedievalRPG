package rpg.medievalrpg.hold;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.village.Culture;

import static net.minecraft.commands.Commands.literal;

/** {@code /rpg hold}: a village for whoever wants to try how those of the players go, and what may happen in it. */
public final class HoldCommands {
    private static final int FLAGS = Block.UPDATE_ALL;

    private HoldCommands() {}

    private interface Act {
        /** The key of why not, or empty. */
        String on(ServerPlayer player, ServerLevel level, Hold hold);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> tree() {
        var sample = literal("sample");
        for (var style : Culture.Habitat.values()) sample.then(literal(style.getSerializedName()).executes(context -> {
            var player = context.getSource().getPlayerOrException();
            String why = sample(player, style);
            if (!why.isEmpty()) context.getSource().sendFailure(Component.translatable("hold.medievalrpg.why." + why));
            return why.isEmpty() ? 1 : 0;
        }));
        var attack = literal("attack");
        for (var who : new String[]{"army", "pirates"}) attack.then(literal(who).executes(context -> run(context, (player, level, hold) -> {
            Perils.threaten(level, hold, who, 400);
            return "";
        })));
        return literal("hold").requires(source -> source.hasPermission(2)).then(sample).then(attack)
                .then(literal("stranger").executes(context -> run(context, (player, level, hold) -> Strangers.send(level, hold, "farm", 1 + level.random.nextInt(3)) == null ? "nothing" : "")))
                .then(literal("hurry").executes(context -> run(context, (player, level, hold) -> {
                    Masons.hurry(level, hold);
                    return "";
                })))
                .then(literal("day").executes(context -> run(context, (player, level, hold) -> {
                    Steward.close(level, hold, hold.day + 1);
                    return "";
                })))
                .then(literal("feast").executes(context -> run(context, (player, level, hold) -> {
                    hold.copper += 5_000;
                    hold.larder += 60;
                    hold.feasted = -100;
                    String why = Festive.celebrate(player, hold);
                    return why;
                })))
                .then(literal("clear").executes(context -> run(context, (player, level, hold) -> {
                    Holds.abandon(player, hold);
                    return "";
                })))
                .then(literal("charge").executes(context -> run(context, (player, level, hold) -> {
                    Titles.ask(level, hold, level.getDayTime() / Steward.DAY);
                    return "";
                })));
    }

    private static int run(CommandContext<CommandSourceStack> context, Act act) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var hold = Holds.get(player.server).of(player.getUUID());
        String why = hold == null ? "nothing" : act.on(player, player.server.overworld(), hold);
        if (why.isEmpty()) return 1;
        context.getSource().sendFailure(Component.translatable("hold.medievalrpg.no." + why));
        return 0;
    }

    private record Lot(Kind kind, int x, int z, Direction front) {}

    private static final Lot[] LOTS = {new Lot(Kind.HOUSE, -14, 2, Direction.EAST), new Lot(Kind.HOUSE, 14, 2, Direction.WEST), new Lot(Kind.INN, -14, 16, Direction.EAST), new Lot(Kind.SMITHY, 14, 16, Direction.WEST),
            new Lot(Kind.STORE, -7, 28, Direction.NORTH), new Lot(Kind.BARRACKS, 7, 28, Direction.NORTH), new Lot(Kind.BUILDER, -14, -14, Direction.EAST), new Lot(Kind.HOUSE, 14, -14, Direction.WEST),
            new Lot(Kind.MARKET, -28, 9, Direction.EAST), new Lot(Kind.HOUSE, 28, 9, Direction.WEST)};

    /** A village in the manner of {@code style} right where {@code player} is, with its people; the key of why not, or empty. */
    public static String sample(ServerPlayer player, Culture.Habitat style) {
        var level = player.serverLevel();
        var middle = ground(level, player.blockPosition());
        if (Holds.get(player.server).of(player.getUUID()) != null) return "another";
        Masons.draw(level, Kind.HALL, style, middle, Direction.SOUTH).forEach((pos, state) -> level.setBlock(pos, state, FLAGS));
        BlockPos table = null;
        for (var pos : BlockPos.betweenClosed(middle.offset(-8, -2, -14), middle.offset(8, 4, 2))) if (level.getBlockState(pos).is(HoldThings.TABLE.get())) table = pos.immutable();
        if (table == null) return "space";
        player.teleportTo(level, table.getX() + 0.5, table.getY(), table.getZ() + 2.5, 180, 0);
        String why = Holds.found(player, table, "Valdehiedra", new ItemStack(Items.BLUE_BANNER));
        if (!why.isEmpty()) return why;
        var hold = Holds.get(player.server).of(player.getUUID());
        Holds.rise(level, hold);
        Holds.rise(level, hold);
        for (var lot : LOTS) {
            var door = spot(level, hold, lot, style, middle);
            if (door == null) continue;
            Masons.begin(level, hold, lot.kind, style, door, lot.front);
            Masons.hurry(level, hold);
        }
        yard(level, ground(level, middle.offset(24, 0, 24)));
        var bell = ground(level, middle.offset(0, 0, 11));
        level.setBlock(bell, Blocks.STONE_BRICKS.defaultBlockState(), FLAGS);
        level.setBlock(bell.above(), Blocks.BELL.defaultBlockState(), FLAGS);
        for (int x : new int[]{-4, 4}) for (int z : new int[]{-4, 4}) {
            var post = ground(level, bell.offset(x, 0, z));
            level.setBlock(post, Blocks.SPRUCE_FENCE.defaultBlockState(), FLAGS);
            level.setBlock(post.above(), Blocks.SPRUCE_FENCE.defaultBlockState(), FLAGS);
            level.setBlock(post.above(2), Blocks.LANTERN.defaultBlockState(), FLAGS);
        }
        Holds.look(level, hold, Integer.MAX_VALUE);
        var callings = new String[]{"builder", "smithy", "barracks", "inn", "farm", "market", "barracks", "storehouse", "farm"};
        for (int k = 0; k < callings.length; k++) {
            var one = Strangers.send(level, hold, callings[k], 1 + k % 3);
            if (one != null) Strangers.settle(level, hold, one);
        }
        hold.copper = 4_350;
        hold.larder = 48;
        Steward.close(level, hold, hold.day + 1);
        return "";
    }

    /** That of {@code player} is no more, for the tours. */
    public static void clear(ServerPlayer player) {
        var hold = Holds.get(player.server).of(player.getUUID());
        if (hold != null) Holds.abandon(player, hold);
    }

    /** What the table of {@code player} shows, for the tours. */
    public static void table(ServerPlayer player) {
        var hold = Holds.get(player.server).of(player.getUUID());
        if (hold != null) Desk.open(player, hold, true);
    }

    /** The plan of a house in the hand of {@code player}, for the tours. */
    public static void plan(ServerPlayer player, Culture.Habitat style) {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, PlanItem.of(Holds.get(player.server).of(player.getUUID()), Kind.HOUSE, style));
    }

    private static BlockPos ground(ServerLevel level, BlockPos at) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    /** The place nearest to where it should go in which it can be raised. */
    @Nullable
    private static BlockPos spot(ServerLevel level, Hold hold, Lot lot, Culture.Habitat style, BlockPos middle) {
        for (int far = 0; far <= 10; far++) for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != far) continue;
            var door = ground(level, middle.offset(lot.x + x, 0, lot.z + z));
            if (Masons.why(level, hold, lot.kind, style, door, lot.front).isEmpty()) return door;
        }
        return null;
    }

    private static void yard(ServerLevel level, BlockPos at) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
            var pos = ground(level, at.offset(x, 0, z));
            if (Math.abs(pos.getY() - at.getY()) > 2) continue;
            if (x == 4 && z == 4) level.setBlock(pos.below(), Blocks.WATER.defaultBlockState(), FLAGS);
            else {
                level.setBlock(pos.below(), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), FLAGS);
                level.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7), FLAGS);
            }
        }
        level.setBlock(ground(level, at.offset(-1, 0, 4)), Blocks.COMPOSTER.defaultBlockState(), FLAGS);
    }
}
