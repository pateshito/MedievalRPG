package rpg.medievalrpg.npc;

import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.WanderingTrader;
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
 * Coin shops of every villager. Goods come from and go to the villager's real inventory, and money moves between the
 * player and the merchant's persistent capital. Settlement residents keep theirs in {@link NpcPopulation}; outsiders
 * (villagers of other villages and wandering traders) keep it in their own entity data and restock once a day.
 * No villager trades for emeralds. Each offer sent to a client carries a single-use token.
 */
public final class NpcTrade {
    private static final double REACH_SQUARED = 6 * 6;
    static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private static Supplier<TradeCatalog> catalog = () -> TradeCatalog.DEFAULT;

    /** An open shop screen: the token that guards it and what was shown, kept to check requests against it. */
    record Session(UUID token, AbstractVillager villager, TradePackets.Offer offer) {}

    /** Who stands behind the counter. */
    private interface Counter {
        String role();

        /** Role shown in the screen's heading. */
        default String label() { return role(); }

        String name();

        /** Null for one whose shop does not depend on its race. */
        default ResourceLocation race() { return null; }

        long capital();

        void capital(long copper);

        /** Professions are taught only by settlement masters. */
        boolean teaches();

        void changed();
    }

    private record ResidentCounter(ServerPlayer player, NpcPopulation.Resident resident) implements Counter {
        public String role() { return resident.role; }
        public String name() { return resident.identity.name(); }
        public ResourceLocation race() { return resident.identity.race(); }
        public long capital() { return resident.capital; }
        public void capital(long copper) { resident.capital = copper; }
        public boolean teaches() { return true; }
        public void changed() { NpcPopulation.get(player.serverLevel()).setDirty(); }
    }

    static final String CAPITAL = "medievalrpg_shop_capital";
    static final String RESTOCKED = "medievalrpg_shop_restocked";

    private record OutsiderCounter(AbstractVillager villager, String role) implements Counter {
        public String name() { return villager.getDisplayName().getString(); }
        public String label() { return villager instanceof WanderingTrader ? "wandering_trader" : role; }
        public long capital() {
            var data = villager.getPersistentData();
            return data.contains(CAPITAL) ? data.getLong(CAPITAL) : -1;
        }
        public void capital(long copper) { villager.getPersistentData().putLong(CAPITAL, copper); }
        public boolean teaches() { return false; }
        public void changed() {}
    }

    /** The shop role of a villager that is not a settlement resident, from its vanilla profession. */
    static String outsiderRole(AbstractVillager villager) {
        if (villager instanceof WanderingTrader) return "market";
        if (!(villager instanceof Villager vanilla) || vanilla.isBaby()) return null;
        var profession = vanilla.getVillagerData().getProfession();
        if (profession == VillagerProfession.ARMORER || profession == VillagerProfession.WEAPONSMITH
                || profession == VillagerProfession.TOOLSMITH || profession == VillagerProfession.MASON) return "smithy";
        if (profession == VillagerProfession.FARMER) return "farm";
        if (profession == VillagerProfession.BUTCHER || profession == VillagerProfession.FISHERMAN) return "inn";
        if (profession == VillagerProfession.LEATHERWORKER || profession == VillagerProfession.SHEPHERD
                || profession == VillagerProfession.FLETCHER) return "market";
        if (profession == VillagerProfession.LIBRARIAN || profession == VillagerProfession.CARTOGRAPHER
                || profession == VillagerProfession.CLERIC) return "guild";
        return null;
    }

    /** The counter of a villager: a resident (adult, alive) or, for a villager outside every settlement, an outsider. */
    private static Counter counter(ServerPlayer player, AbstractVillager villager) {
        var population = NpcPopulation.get(player.serverLevel()).residents;
        var resident = population.get(villager.getUUID());
        if (resident != null) {
            return resident.present() && resident.adult() ? new ResidentCounter(player, resident) : null;
        }
        if (villager instanceof Villager vanilla && (MedievalVillagers.isSettlementResident(vanilla) || Kinfolk.is(vanilla))) return null;
        var role = outsiderRole(villager);
        return role == null ? null : new OutsiderCounter(villager, role);
    }

    private NpcTrade() {}

    static TradeCatalog catalog() {
        return catalog.get();
    }

    public static void setCatalog(Supplier<TradeCatalog> source) {
        catalog = source;
    }

    /** Residents without a shop that teach a profession open the same screen with only the lessons. */
    private static final TradeCatalog.Shop NO_SHOP = new TradeCatalog.Shop(0, List.of(), List.of(), List.of(), List.of());

    private static TradeCatalog.Shop shopOf(Counter counter) {
        if (counter == null) return null;
        var shop = catalog.get().shop(counter.role(), counter.race());
        if (shop != null) return shop;
        var training = Medievalrpg.training();
        return counter.teaches() && training != null && !training.professions().taughtBy(counter.role()).isEmpty()
                ? NO_SHOP : null;
    }

    /** Whether {@link #open} would show a shop or lessons for this villager. */
    static boolean available(ServerPlayer player, AbstractVillager villager) {
        return shopOf(counter(player, villager)) != null;
    }

    static boolean open(ServerPlayer player, AbstractVillager villager) {
        var counter = counter(player, villager);
        var shop = shopOf(counter);
        if (shop == null || !inReach(player, villager)) return false;
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        if (resident != null && NpcLaw.wanted(player.serverLevel(), resident.village, player)) {
            player.displayClientMessage(Component.translatable("trade.medievalrpg.wanted", counter.name()), true);
            return true;
        }
        if (shop != NO_SHOP) prepare(player, villager, counter, shop);
        send(player, villager, counter, shop);
        int friendship = NpcSocial.friendship(player, villager);
        if (NpcSocial.purchaseFactor(friendship) > 1) {
            player.displayClientMessage(Component.translatable(
                    friendship <= NpcSocial.ENEMY ? "trade.medievalrpg.hated" : "trade.medievalrpg.disliked",
                    counter.name()), true);
        }
        return true;
    }

    /** Learns or forgets a profession through the open screen of a resident. */
    public static void learn(ServerPlayer player, TradePackets.Learn request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token.equals(request.token())) return;
        SESSIONS.remove(player);
        var villager = session.villager;
        var counter = counter(player, villager);
        var shop = shopOf(counter);
        var training = Medievalrpg.training();
        if (shop == null || training == null || !counter.teaches() || !player.isAlive() || !villager.isAlive()
                || villager.level() != player.level() || !inReach(player, villager)) {
            PacketDistributor.sendToPlayer(player, TradePackets.Offer.closed());
            return;
        }
        if (request.learn() && NpcSocial.refusesToTeach(NpcSocial.friendship(player, villager))) {
            player.displayClientMessage(Component.translatable("trade.medievalrpg.refuses_teaching", counter.name()), true);
            send(player, villager, counter, shop);
            return;
        }
        var track = java.util.Arrays.stream(TrainingTrack.values())
                .filter(candidate -> candidate.profession() && candidate.getSerializedName().equals(request.profession()))
                .findFirst().orElse(null);
        if (track != null) {
            String result = request.learn() ? training.learn(player, counter.role(), track)
                    : training.forget(player, track) ? "forgotten" : "not_known";
            player.displayClientMessage(Component.translatable("profession.medievalrpg." + result,
                    Component.translatable(track.translationKey())), true);
        }
        send(player, villager, counter, shop);
    }

    public static void request(ServerPlayer player, TradePackets.Request request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token.equals(request.token())) return;
        SESSIONS.remove(player);
        var villager = session.villager;
        var counter = counter(player, villager);
        var shop = shopOf(counter);
        if (shop == null || !player.isAlive() || !villager.isAlive() || villager.level() != player.level()
                || !inReach(player, villager)) {
            PacketDistributor.sendToPlayer(player, TradePackets.Offer.closed());
            return;
        }
        int quantity = request.quantity();
        var offers = request.buy() ? shop.sells() : shop.buys();
        if (quantity >= 1 && quantity <= 64 && request.index() >= 0 && request.index() < offers.size()) {
            var offer = offers.get(request.index());
            String result = request.buy() ? sell(player, villager, counter, offer, quantity)
                    : buy(player, villager, counter, shop, offer, quantity);
            player.displayClientMessage(Component.translatable("trade.medievalrpg." + result), true);
            if (result.equals("bought") || result.equals("sold")) rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.TRADE);
            if (result.equals("bought") || result.equals("sold")) rpg.medievalrpg.player.Milestones.grant(player, "first_trade");
            if ((result.equals("bought") || result.equals("sold")) && Medievalrpg.xpRewards() != null
                    && Medievalrpg.xpRewards().onTrade(player) && Medievalrpg.training() != null) {
                Medievalrpg.training().onTrade(player);
            }
        }
        send(player, villager, counter, shop);
    }

    /** Hires a service through the open screen. */
    public static void hire(ServerPlayer player, TradePackets.Hire request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token.equals(request.token())) return;
        SESSIONS.remove(player);
        var villager = session.villager;
        var counter = counter(player, villager);
        var shop = shopOf(counter);
        if (shop == null || !player.isAlive() || !villager.isAlive() || villager.level() != player.level()
                || !inReach(player, villager)) {
            PacketDistributor.sendToPlayer(player, TradePackets.Offer.closed());
            return;
        }
        if (request.index() >= 0 && request.index() < shop.services().size()) {
            var service = shop.services().get(request.index());
            var result = NpcServices.perform(player, villager, service,
                    base -> purchasePrice(player, villager, base));
            if (result.problem() == null) {
                if (service.id().equals("repair")) rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.REPAIR);
                long paid = result.price();
                counter.capital(Math.min(Currency.MAX_BALANCE, Math.max(0, counter.capital()) + paid));
                counter.changed();
                player.displayClientMessage(Component.translatable("service.medievalrpg." + service.id() + ".done",
                        counter.name()), true);
                if (Medievalrpg.xpRewards() != null) Medievalrpg.xpRewards().onTrade(player);
            } else {
                player.displayClientMessage(Component.translatable("service.medievalrpg.problem." + result.problem()), true);
            }
        }
        send(player, villager, counter, shop);
    }

    private static List<TradePackets.Service> services(ServerPlayer player, AbstractVillager villager,
                                                       TradeCatalog.Shop shop) {
        var list = new ArrayList<TradePackets.Service>();
        for (var service : shop.services()) {
            list.add(NpcServices.describe(player, service, base -> purchasePrice(player, villager, base)));
        }
        return list;
    }

    /** The resident sells {@code quantity} units to the player. */
    private static String sell(ServerPlayer player, AbstractVillager villager, Counter counter,
                               TradeCatalog.Offer offer, int quantity) {
        var item = offer.resolve();
        var stock = villager.getInventory().getItems();
        var shop = shopOf(counter);
        if (shop != null && refused(player, villager, shop).contains(offer)) return "refused";
        if (stockOf(stock, item) < quantity) return "out_of_stock";
        long cost = purchasePrice(player, villager, sellBase(shopOf(counter), offer, stock)) * quantity;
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
        counter.capital(Math.min(Currency.MAX_BALANCE, Math.max(0, counter.capital()) + cost));
        counter.changed();
        return "bought";
    }

    /** The resident buys {@code quantity} plain units from the player. */
    private static String buy(ServerPlayer player, AbstractVillager villager, Counter counter,
                              TradeCatalog.Shop shop, TradeCatalog.Offer offer, int quantity) {
        var item = offer.resolve();
        var stock = villager.getInventory().getItems();
        long price = salePrice(player, villager, shop, offer);
        if (quantity > wanted(stock, counter, offer, price)) {
            return counter.capital() < price * quantity ? "no_capital" : "not_needed";
        }
        if (Wallet.plainCount(player.getInventory().items, item) < quantity) return "missing_items";
        var simulated = copy(stock);
        if (!Wallet.insert(simulated, new ItemStack(item, quantity))) return "npc_full";
        long total = price * quantity;
        if (!Wallet.receive(player, total, item, quantity)) return "no_space";
        Wallet.insert(stock, new ItemStack(item, quantity));
        villager.getInventory().setChanged();
        counter.capital(counter.capital() - total);
        counter.changed();
        return "sold";
    }

    /**
     * Gives a resident's shop its starting capital and stock if it has never opened, as the first opening would, so
     * that the storehouse can trade with workshops no player has visited yet.
     */
    static void start(NpcPopulation.Resident resident, AbstractVillager villager, TradeCatalog.Shop shop) {
        if (resident.capital >= 0) return;
        resident.capital = shop.startingCapital();
        for (var entry : shop.startingStock()) {
            Wallet.insert(villager.getInventory().getItems(), new ItemStack(entry.resolve(), entry.count()));
        }
        villager.getInventory().setChanged();
    }

    private static void prepare(ServerPlayer player, AbstractVillager villager, Counter counter,
                                TradeCatalog.Shop shop) {
        var stock = villager.getInventory().getItems();
        if (counter instanceof OutsiderCounter) {
            // Outsiders have no workshop: once a day they top their stock and purse back up to the starting reserves.
            long day = villager.level().getGameTime() / 24_000L;
            var data = villager.getPersistentData();
            if (data.contains(RESTOCKED) && data.getLong(RESTOCKED) >= day) return;
            data.putLong(RESTOCKED, day);
            counter.capital(Math.max(counter.capital(), shop.startingCapital()));
            for (var entry : shop.startingStock()) {
                var item = entry.resolve();
                int missing = entry.count() - stockOf(stock, item);
                if (missing > 0) Wallet.insert(stock, new ItemStack(item, missing));
            }
            villager.getInventory().setChanged();
            return;
        }
        if (counter.capital() >= 0) {
            // Controlled restocking of money: once a day a merchant left with less than a quarter of its starting capital
            // receives a tenth of it from the village, so that no shop stays unable to buy forever.
            long day = villager.level().getGameTime() / 24_000L;
            var data = villager.getPersistentData();
            if (counter.capital() < shop.startingCapital() / 4 && (!data.contains(RESTOCKED) || data.getLong(RESTOCKED) < day)) {
                data.putLong(RESTOCKED, day);
                counter.capital(counter.capital() + Math.max(1, shop.startingCapital() / 10));
                counter.changed();
            }
            return;
        }
        // First opening: the reserves let the economy start before any production has happened.
        counter.capital(shop.startingCapital());
        for (var entry : shop.startingStock()) {
            Wallet.insert(stock, new ItemStack(entry.resolve(), entry.count()));
        }
        villager.getInventory().setChanged();
        counter.changed();
    }

    private static void send(ServerPlayer player, AbstractVillager villager, Counter counter,
                             TradeCatalog.Shop shop) {
        var stock = villager.getInventory().getItems();
        var refused = refused(player, villager, shop);
        var sells = shop.sells().stream()
                .map(offer -> new TradePackets.Entry(new ItemStack(offer.resolve()),
                        purchasePrice(player, villager, sellBase(shop, offer, stock)),
                        refused.contains(offer) ? TradePackets.Entry.REFUSED : stockOf(stock, offer.resolve())))
                .toList();
        var buys = shop.buys().stream()
                .map(offer -> {
                    long price = salePrice(player, villager, shop, offer);
                    return new TradePackets.Entry(new ItemStack(offer.resolve()), price, wanted(stock, counter, offer, price));
                })
                .toList();
        var lessons = new ArrayList<TradePackets.Lesson>();
        var known = new ArrayList<TradePackets.Known>();
        int maxProfessions = 0;
        var training = Medievalrpg.training();
        if (training != null) {
            var professions = training.professions();
            maxProfessions = professions.maxProfessions();
            boolean teaches = counter.teaches() && !NpcSocial.refusesToTeach(NpcSocial.friendship(player, villager));
            for (var track : teaches ? professions.taughtBy(counter.role()) : List.<TrainingTrack>of()) {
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
        var offer = new TradePackets.Offer(token, true, counter.name(), counter.label(),
                Wallet.funds(player), Math.max(0, counter.capital()), sells, buys, lessons, known, maxProfessions,
                services(player, villager, shop));
        SESSIONS.put(player, new Session(token, villager, offer));
        PacketDistributor.sendToPlayer(player, offer);
    }

    /** What the player's open shop screen shows, or null. */
    static TradePackets.Offer lastOffer(ServerPlayer player) {
        var session = SESSIONS.get(player);
        return session == null ? null : session.offer();
    }

    /** Charisma, the trading profession and, with a resident, the merchants' and smiths' guilds. */
    private static double tradeBonus(ServerPlayer player, AbstractVillager villager) {
        var progression = Medievalrpg.progression();
        double charisma = progression == null ? 0 : progression.stats(player).tradeBonus();
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        return Math.min(0.5, charisma + rpg.medievalrpg.player.training.ProfessionPerks.tradeBonus(player)
                + NpcGuilds.priceBonus(player, resident) + (resident != null && rpg.medievalrpg.hold.Holds.member(player.serverLevel(), resident.village, player.getUUID()) ? 0.2 : 0)
                + rpg.medievalrpg.hold.Titles.renown(player.server, player.getUUID()));
    }

    /** What the player pays for one unit: Charisma lowers it, and a villager who dislikes the player raises it. */
    private static long purchasePrice(ServerPlayer player, AbstractVillager villager, long base) {
        double factor = NpcSocial.purchaseFactor(NpcSocial.friendship(player, villager));
        long price = CharismaPricing.purchase(base, tradeBonus(player, villager));
        return Math.max(1, Math.min(Currency.MAX_BALANCE, Math.round(price * factor * rpg.medievalrpg.accessory.TrinketPowers.price(player))));
    }

    /**
     * What the resident pays the player for one unit, after Charisma, the friendship and the anti-resale rule: never
     * more than the resident would charge the player for the same item.
     */
    private static long salePrice(ServerPlayer player, AbstractVillager villager, TradeCatalog.Shop shop,
                                  TradeCatalog.Offer offer) {
        double factor = NpcSocial.saleFactor(NpcSocial.friendship(player, villager));
        var stock = villager.getInventory().getItems();
        long base = buyBase(offer, stock);
        long price = Math.max(1, Math.round(CharismaPricing.sale(base, tradeBonus(player, villager), -1) * factor));
        var residentSale = shop.sells().stream().filter(sale -> sale.item().equals(offer.item())).findFirst();
        return residentSale.isEmpty() ? price
                : Math.min(price, purchasePrice(player, villager, sellBase(shop, residentSale.get(), stock)));
    }

    /**
     * Supply and demand on what the NPC sells, against its usual stock (see {@link TradeCatalog.Shop#target}): less
     * than half of it makes the item 25 % dearer, twice as much or more makes it 10 % cheaper.
     */
    static long sellBase(TradeCatalog.Shop shop, TradeCatalog.Offer offer, List<ItemStack> stock) {
        int target = shop == null ? 0 : shop.target(offer.resolve());
        if (target <= 0) return offer.price();
        int have = stockOf(stock, offer.resolve());
        double factor = have * 2 < target ? 1.25 : have >= target * 2 ? 0.9 : 1;
        return Math.max(1, Math.round(offer.price() * factor));
    }

    /**
     * Supply and demand on what the NPC buys: up to half its limit it pays the full price; beyond that the price falls
     * steadily, to half when the stock reaches the limit.
     */
    static long buyBase(TradeCatalog.Offer offer, List<ItemStack> stock) {
        if (offer.limit() <= 1) return offer.price();
        double half = offer.limit() / 2.0;
        double filled = Math.clamp((stockOf(stock, offer.resolve()) - half) / half, 0, 1);
        return Math.max(1, Math.round(offer.price() * (1 - 0.5 * filled)));
    }

    /** The goods the villager will not sell this player because it thinks the player does not deserve them. */
    private static java.util.Set<TradeCatalog.Offer> refused(ServerPlayer player, AbstractVillager villager,
                                                             TradeCatalog.Shop shop) {
        double share = NpcSocial.refusedShare(NpcSocial.friendship(player, villager));
        if (share <= 0 || shop.sells().isEmpty()) return java.util.Set.of();
        int count = Math.max(1, (int) Math.floor(shop.sells().size() * share));
        var dearest = new ArrayList<>(shop.sells());
        dearest.sort(java.util.Comparator.comparingLong(TradeCatalog.Offer::price).reversed());
        return java.util.Set.copyOf(dearest.subList(0, Math.min(count, dearest.size())));
    }

    private static int wanted(List<ItemStack> stock, Counter counter, TradeCatalog.Offer offer, long price) {
        long affordable = Math.max(0, counter.capital()) / price;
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

    private static boolean inReach(ServerPlayer player, AbstractVillager villager) {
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
