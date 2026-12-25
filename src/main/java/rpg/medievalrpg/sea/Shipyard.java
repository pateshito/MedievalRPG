package rpg.medievalrpg.sea;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.DyeColor;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.CharismaPricing;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.SeaPackets;
import rpg.medievalrpg.player.training.ProfessionPerks;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** What is done with a shipwright: ships are bought, improved, mended, brought up from the bottom, painted, named and called to the pier. */
public final class Shipyard {
    /** How near the shipwright one has to be, and how near them a ship is in port. */
    private static final double REACH = 12, PORT = 80;

    /** When each was last told of a harbour, and how long it takes to hear of it again. */
    private static final java.util.Map<UUID, Long> HEARD = new java.util.HashMap<>();
    private static final long NEWS = 3 * 24_000;

    private Shipyard() {}

    /** The neighbours tell those without a ship where one is built. */
    public static void rumour(ServerPlayer player) {
        long now = player.level().getGameTime();
        if (HEARD.getOrDefault(player.getUUID(), 0L) > now || !Fleet.get(player.server).of(player.getUUID()).isEmpty()) return;
        HEARD.put(player.getUUID(), now + NEWS);
        rpg.medievalrpg.stronghold.Foes.pointToHarbour(player, false);
    }

    static void onStopped() {
        HEARD.clear();
    }

    @Nullable
    private static SeaFolk wright(ServerPlayer player) {
        return player.level().getEntitiesOfClass(SeaFolk.class, player.getBoundingBox().inflate(REACH), one -> one.isAlive() && one.builds()).stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
    }

    static long price(ServerPlayer player, long base) {
        if (base <= 0) return 0;
        var progression = Medievalrpg.progression();
        return CharismaPricing.purchase(base, Math.min(0.5, (progression == null ? 0 : progression.stats(player).tradeBonus()) + ProfessionPerks.tradeBonus(player)));
    }

    public static void open(ServerPlayer player, SeaFolk wright) {
        show(player, wright, null, true);
    }

    /** Whether {@code hull} floats before {@code wright}. */
    static boolean moored(Hull hull, SeaFolk wright) {
        var ship = Fleet.live(hull);
        return ship != null && ship.level() == wright.level() && ship.position().distanceToSqr(wright.waters()) < PORT * PORT;
    }

    private static void show(ServerPlayer player, SeaFolk wright, @Nullable UUID chosen, boolean opens) {
        var ships = Fleet.get(player.server).of(player.getUUID()).stream().map(hull -> new SeaPackets.Info(hull.id, hull.kind.ordinal(), hull.name, hull.better.clone(), hull.cloth.getId(), hull.health, hull.most(),
                hull.sunk ? SeaPackets.SUNK : moored(hull, wright) ? SeaPackets.HERE : SeaPackets.AWAY, price(player, hull.repair()),
                new long[]{price(player, hull.price(0)), price(player, hull.price(1)), price(player, hull.price(2))}, (int) hull.hold.getItems().stream().filter(stack -> !stack.isEmpty()).count())).toList();
        SeaPackets.send(player, new SeaPackets.Yard(ships, Arrays.stream(ShipKind.values()).map(kind -> price(player, kind.price)).toList(), Wallet.funds(player), chosen == null ? new UUID(0, 0) : chosen, opens));
    }

    /** Does what {@code player} asks of the shipwright they are with. */
    public static void act(ServerPlayer player, SeaPackets.Order order) {
        var wright = wright(player);
        if (wright == null || !player.isAlive() || player.isSpectator()) return;
        var chosen = order.action() == SeaPackets.BUY ? buy(player, wright, ShipKind.byId(order.value()), Deck.name(order.text())) : order.which();
        var hull = Fleet.get(player.server).find(chosen);
        if (order.action() != SeaPackets.BUY && hull != null && player.getUUID().equals(hull.owner)) switch (order.action()) {
            case SeaPackets.IMPROVE -> improve(player, hull, order.value());
            case SeaPackets.REPAIR -> repair(player, wright, hull);
            case SeaPackets.RENAME -> {
                hull.name = Deck.name(order.text());
                refresh(player, hull);
            }
            case SeaPackets.PAINT -> {
                hull.cloth = DyeColor.byId(order.value());
                refresh(player, hull);
            }
            case SeaPackets.BRING -> bring(player, wright, hull);
            default -> {}
        }
        show(player, wright, chosen, false);
    }

    private static void refresh(ServerPlayer player, Hull hull) {
        var ship = Fleet.live(hull);
        if (ship != null) ship.refresh();
        Fleet.get(player.server).setDirty();
    }

    private static void tell(ServerPlayer player, String key, ChatFormatting colour, Object... parts) {
        player.sendSystemMessage(Component.translatable("ship.medievalrpg.yard." + key, parts).withStyle(colour));
    }

    private static boolean pays(ServerPlayer player, long cost) {
        if (cost <= 0 || Wallet.pay(player, cost, List.of())) {
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.NEUTRAL, 1, 0.8F);
            return true;
        }
        tell(player, "poor", ChatFormatting.RED);
        return false;
    }

    private static UUID buy(ServerPlayer player, SeaFolk wright, ShipKind kind, String name) {
        var fleet = Fleet.get(player.server);
        var none = new UUID(0, 0);
        if (fleet.of(player.getUUID()).size() >= Fleet.MOST) {
            tell(player, "full", ChatFormatting.RED, Fleet.MOST);
            return none;
        }
        if (!pays(player, price(player, kind.price))) return none;
        var hull = fleet.build(player.getUUID(), kind, name);
        var called = Component.literal(name).withStyle(ChatFormatting.GOLD);
        tell(player, name.isEmpty() ? "bought" : "bought_named", ChatFormatting.GREEN, Component.translatable("ship.medievalrpg.kind." + kind.getSerializedName()), called);
        rpg.medievalrpg.player.Milestones.grant(player, "own_ship");
        bring(player, wright, hull);
        return hull.id;
    }

    private static void improve(ServerPlayer player, Hull hull, int what) {
        if (what < 0 || what >= hull.better.length || hull.better[what] >= Hull.BEST || hull.sunk || !pays(player, price(player, hull.price(what)))) return;
        float most = hull.most();
        hull.better[what]++;
        // The new planks are sound.
        hull.health += hull.most() - most;
        refresh(player, hull);
    }

    private static void repair(ServerPlayer player, SeaFolk wright, Hull hull) {
        if (!hull.sunk && hull.health >= hull.most() || !pays(player, price(player, hull.repair()))) return;
        boolean raised = hull.sunk;
        if (raised) Fleet.get(player.server).putAway(hull);
        hull.sunk = false;
        hull.health = hull.most();
        refresh(player, hull);
        if (raised) {
            tell(player, "raised", ChatFormatting.GREEN);
            bring(player, wright, hull);
        }
    }

    /** To the pier with it, wherever it is, if nobody is aboard. */
    private static void bring(ServerPlayer player, SeaFolk wright, Hull hull) {
        if (hull.sunk || moored(hull, wright)) return;
        var live = Fleet.live(hull);
        if (live != null && player.server.getPlayerList().getPlayers().stream().anyMatch(one -> Ships.under(one) == live)) {
            tell(player, "aboard", ChatFormatting.RED);
            return;
        }
        var berth = Berths.find(player.serverLevel(), hull, wright.waters(), 0, 60, wright.sea().toYRot());
        if (berth == null) {
            tell(player, "crowded", ChatFormatting.RED);
            return;
        }
        if (Fleet.get(player.server).launch(player.serverLevel(), hull, berth.at(), berth.yaw()) == null) return;
        tell(player, "brought", ChatFormatting.GREEN);
        player.serverLevel().playSound(null, wright.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 1.5F, 0.9F);
    }
}
