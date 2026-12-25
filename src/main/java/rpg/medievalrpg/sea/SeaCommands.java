package rpg.medievalrpg.sea;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.commands.Commands.literal;

/** {@code /rpg ships}: a ship of any kind beside whoever asks, and away with those they have. */
public final class SeaCommands {
    private SeaCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> tree() {
        var give = literal("give");
        for (var kind : ShipKind.values()) give.then(literal(kind.getSerializedName()).executes(context -> give(context, kind, false)).then(literal("best").executes(context -> give(context, kind, true))));
        return literal("ships").requires(source -> source.hasPermission(2)).then(give).then(literal("port").executes(context -> {
            rpg.medievalrpg.stronghold.Foes.pointToHarbour(context.getSource().getPlayerOrException(), true);
            return 1;
        })).then(literal("pirates").executes(context -> pirates(context, false)).then(literal("cursed").executes(context -> pirates(context, true)))).then(literal("clear").executes(context -> {
            var player = context.getSource().getPlayerOrException();
            var fleet = Fleet.get(player.server);
            int had = fleet.of(player.getUUID()).size();
            fleet.forget(player.getUUID());
            context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.ships.gone", had), false);
            return had;
        }));
    }

    private static int pirates(CommandContext<CommandSourceStack> context, boolean cursed) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var prey = Ships.under(player);
        if (prey == null || prey.pirate() || Pirates.come(player.serverLevel(), prey, cursed) == null) {
            context.getSource().sendFailure(Component.translatable("command.medievalrpg.ships.no_pirates"));
            return 0;
        }
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> context, ShipKind kind, boolean best) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var ship = give(player, kind, best);
        if (ship == null) {
            context.getSource().sendFailure(Component.translatable("command.medievalrpg.ships.no_water"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.ships.made", ship.getDisplayName()), false);
        return 1;
    }

    /** A new ship for {@code player}, in the nearest water; null if there is none. */
    @Nullable
    public static Ship give(net.minecraft.server.level.ServerPlayer player, ShipKind kind, boolean best) {
        var fleet = Fleet.get(player.server);
        var hull = fleet.build(player.getUUID(), kind, "");
        if (best) java.util.Arrays.fill(hull.better, Hull.BEST);
        hull.health = hull.most();
        var berth = Berths.find(player.serverLevel(), hull, player.position(), 6, 90, player.getYRot());
        if (berth == null) {
            fleet.drop(hull);
            return null;
        }
        return fleet.launch(player.serverLevel(), hull, berth.at(), berth.yaw());
    }
}
