package rpg.medievalrpg.npc;

import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.CharismaPricing;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.TradeCatalog;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.TradePackets;
import rpg.medievalrpg.player.training.TrainingService;
import rpg.medievalrpg.player.training.TrainingTrack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Shops of settlement residents. Goods come from and go to the villager's real inventory, and money moves between the
 * player and the resident's persistent capital. Each offer sent to a client carries a single-use token.
 */
public final class NpcTrade {
    private static final double REACH_SQUARED = 6 * 6;
    static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private static Supplier<TradeCatalog> catalog = () -> TradeCatalog.DEFAULT;

    record Session(UUID token, Villager villager) {}

    private NpcTrade() {}

    static TradeCatalog catalog() {
        return catalog.get();
    }

    public static void setCatalog(Supplier<TradeCatalog> source) {
        catalog = source;
    }

    /** Residents without a shop that teach a profession open the same screen with only the lessons. */
    private static final TradeCatalog.Shop NO_SHOP = new TradeCatalog.Shop(0, List.of(), List.of(), List.of(), List.of());

    private static TradeCatalog.Shop shopOf(NpcPopulation.Resident resident) {
        if (resident == null) return null;
        var shop = catalog.get().shops().get(resident.role);
        if (shop != null) return shop;
        var training = Medievalrpg.training();
        return training != null && !training.professions().taughtBy(resident.role).isEmpty() ? NO_SHOP : null;
    }

    static boolean open(ServerPlayer player, Villager villager) {
        var resident = resident(player, villager);
        var shop = shopOf(resident);
        if (shop == null || !inReach(player, villager)) return false;
        if (shop != NO_SHOP) prepare(player, villager, resident, shop);
        send(player, villager, resident, shop);
        return true;
    }

    /** Learns or forgets a profession through the open screen of a resident. */
    public static void learn(ServerPlayer player, TradePackets.Learn request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token.equals(request.token())) return;
        SESSIONS.remove(player);
        var villager = session.villager;
        var resident = resident(player, villager);
        var shop = shopOf(resident);
        var training = Medievalrpg.training();
        if (shop == null || training == null || !player.isAlive() || !villager.isAlive()
                || villager.level() != player.level() || !inReach(player, villager)) {
            PacketDistributor.sendToPlayer(player, TradePackets.Offer.closed());
            return;
        }
        var track = java.util.Arrays.stream(TrainingTrack.values())
                .filter(candidate -> candidate.profession() && candidate.getSerializedName().equals(request.profession()))
                .findFirst().orElse(null);
        if (track != null) {
            String result = request.learn() ? training.learn(player, resident.role, track)
                    : training.forget(player, track) ? "forgotten" : "not_known";
            player.displayClientMessage(Component.translatable("profession.medievalrpg." + result,
                    Component.translatable(track.translationKey())), true);
        }
        send(player, villager, resident, shop);
    }

    public static void request(ServerPlayer player, TradePackets.Request request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token.equals(request.token())) return;
        SESSIONS.remove(player);
        var villager = session.villager;
        var resident = resident(player, villager);
        var shop = shopOf(resident);
        if (shop == null || !player.isAlive() || !villager.isAlive() || villager.level() != player.level()
                || !inReach(player, villager)) {
            PacketDistributor.sendToPlayer(player, TradePackets.Offer.closed());
            return;
        }
        int quantity = request.quantity();
        var offers = request.buy() ? shop.sells() : shop.buys();
        if (quantity >= 1 && quantity <= 64 && request.index() >= 0 && request.index() < offers.size()) {
            var offer = offers.get(request.index());
            String result = request.buy() ? sell(player, villager, resident, offer, quantity)
                    : buy(player, villager, resident, shop, offer, quantity);
            player.displayClientMessage(Component.translatable("trade.medievalrpg." + result), true);
            if ((result.equals("bought") || result.equals("sold")) && Medievalrpg.xpRewards() != null
                    && Medievalrpg.xpRewards().onTrade(player) && Medievalrpg.training() != null) {
                Medievalrpg.training().onTrade(player);
            }
        }
        send(player, villager, resident, shop);
    }

    /** The resident sells {@code quantity} units to the player. */
    private static String sell(ServerPlayer player, Villager villager, NpcPopulation.Resident resident,
                               TradeCatalog.Offer offer, int quantity) {
        var item = offer.resolve();
        var stock = villager.getInventory().getItems();
        if (stockOf(stock, item) < quantity) return "out_of_stock";
        long cost = CharismaPricing.purchase(offer.price(), tradeBonus(player)) * quantity;
        if (Wallet.funds(player) < cost) return "cannot_afford";
        var goods = new ArrayList<ItemStack>();
        int left = quantity;
        for (var stack : stock) {
            if (left == 0) break;
            if (stack.is(item)) {
                int taken = Math.min(left, stack.getCount());
                goods.add(stack.copyWithCount(taken));
                left -= taken;
            }
        }
        if (!Wallet.pay(player, cost, goods)) return "no_space";
        villager.getInventory().removeItemType(item, quantity);
        resident.capital = Math.min(Currency.MAX_BALANCE, resident.capital + cost);
        NpcPopulation.get(player.serverLevel()).setDirty();
        return "bought";
    }

    /** The resident buys {@code quantity} plain units from the player. */
    private static String buy(ServerPlayer player, Villager villager, NpcPopulation.Resident resident,
                              TradeCatalog.Shop shop, TradeCatalog.Offer offer, int quantity) {
        var item = offer.resolve();
        var stock = villager.getInventory().getItems();
        long price = salePrice(player, shop, offer);
        if (quantity > wanted(stock, resident, offer, price)) {
            return resident.capital < price * quantity ? "no_capital" : "not_needed";
        }
        if (Wallet.plainCount(player.getInventory().items, item) < quantity) return "missing_items";
        var simulated = copy(stock);
        if (!Wallet.insert(simulated, new ItemStack(item, quantity))) return "npc_full";
        long total = price * quantity;
        if (!Wallet.receive(player, total, item, quantity)) return "no_space";
        Wallet.insert(stock, new ItemStack(item, quantity));
        villager.getInventory().setChanged();
        resident.capital -= total;
        NpcPopulation.get(player.serverLevel()).setDirty();
        return "sold";
    }

    private static void prepare(ServerPlayer player, Villager villager, NpcPopulation.Resident resident,
                                TradeCatalog.Shop shop) {
        if (resident.capital >= 0) return;
        // First opening: the reserves let the economy start before any production has happened.
        resident.capital = shop.startingCapital();
        var stock = villager.getInventory().getItems();
        for (var entry : shop.startingStock()) {
            Wallet.insert(stock, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(entry.item()), entry.count()));
        }
        villager.getInventory().setChanged();
        NpcPopulation.get(player.serverLevel()).setDirty();
    }

    private static void send(ServerPlayer player, Villager villager, NpcPopulation.Resident resident,
                             TradeCatalog.Shop shop) {
        var stock = villager.getInventory().getItems();
        double bonus = tradeBonus(player);
        var sells = shop.sells().stream()
                .map(offer -> new TradePackets.Entry(new ItemStack(offer.resolve()),
                        CharismaPricing.purchase(offer.price(), bonus), stockOf(stock, offer.resolve())))
                .toList();
        var buys = shop.buys().stream()
                .map(offer -> {
                    long price = salePrice(player, shop, offer);
                    return new TradePackets.Entry(new ItemStack(offer.resolve()), price, wanted(stock, resident, offer, price));
                })
                .toList();
        var lessons = new ArrayList<TradePackets.Lesson>();
        var known = new ArrayList<TradePackets.Known>();
        int maxProfessions = 0;
        var training = Medievalrpg.training();
        if (training != null) {
            var professions = training.professions();
            maxProfessions = professions.maxProfessions();
            for (var track : professions.taughtBy(resident.role)) {
                var costs = professions.professions().get(track).costs().stream()
                        .map(rpg.medievalrpg.player.training.ProfessionCatalog.Cost::icon).toList();
                lessons.add(new TradePackets.Lesson(track.getSerializedName(), costs,
                        training.affordable(player, track).isPresent()));
            }
            var xp = player.getData(rpg.medievalrpg.registry.ModAttachments.TRAINING_XP);
            for (var track : TrainingService.learned(player)) {
                known.add(new TradePackets.Known(track.getSerializedName(), xp.getOrDefault(track, 0)));
            }
        }
        var token = UUID.randomUUID();
        SESSIONS.put(player, new Session(token, villager));
        PacketDistributor.sendToPlayer(player, new TradePackets.Offer(token, true, resident.identity.name(), resident.role,
                Wallet.funds(player), Math.max(0, resident.capital), sells, buys, lessons, known, maxProfessions));
    }

    private static double tradeBonus(ServerPlayer player) {
        var progression = Medievalrpg.progression();
        return progression == null ? 0 : progression.stats(player).tradeBonus();
    }

    /** What the resident pays the player for one unit, after Charisma and the anti-resale rule. */
    private static long salePrice(ServerPlayer player, TradeCatalog.Shop shop, TradeCatalog.Offer offer) {
        long residentSale = shop.sells().stream().filter(sale -> sale.item().equals(offer.item()))
                .mapToLong(TradeCatalog.Offer::price).findFirst().orElse(-1);
        return CharismaPricing.sale(offer.price(), tradeBonus(player), residentSale);
    }

    private static int wanted(List<ItemStack> stock, NpcPopulation.Resident resident, TradeCatalog.Offer offer, long price) {
        long affordable = Math.max(0, resident.capital) / price;
        int room = Math.max(0, offer.limit() - stockOf(stock, offer.resolve()));
        return (int) Math.min(room, affordable);
    }

    private static int stockOf(List<ItemStack> stock, Item item) {
        int total = 0;
        for (var stack : stock) {
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static NpcPopulation.Resident resident(ServerPlayer player, Villager villager) {
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        return resident != null && resident.alive && resident.adult() ? resident : null;
    }

    private static boolean inReach(ServerPlayer player, Villager villager) {
        return player.distanceToSqr(villager) <= REACH_SQUARED;
    }

    private static NonNullList<ItemStack> copy(List<ItemStack> items) {
        var copy = NonNullList.withSize(items.size(), ItemStack.EMPTY);
        for (int index = 0; index < items.size(); index++) {
            copy.set(index, items.get(index).copy());
        }
        return copy;
    }
}
