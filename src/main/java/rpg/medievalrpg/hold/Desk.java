package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.HoldPackets;
import rpg.medievalrpg.networking.HoldPackets.House;
import rpg.medievalrpg.networking.HoldPackets.Person;
import rpg.medievalrpg.npc.Escorts;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.village.Culture;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** What is seen and ordered at the table of a village. */
public final class Desk {
    /** How far from the table it can be run. */
    private static final double REACH = 12;
    static final int HELPERS = 8;

    private Desk() {}

    static void open(ServerPlayer player, Hold hold, boolean opens) {
        HoldPackets.send(player, view(player, hold, opens, ""));
    }

    static HoldPackets.View view(ServerPlayer player, Hold hold, boolean opens, String said) {
        var level = player.server.overworld();
        var folk = new ArrayList<Person>();
        var all = Townsfolk.of(level, hold.center);
        for (var one : all) {
            var known = hold.folk(one.id());
            var kind = Kind.byRole(one.role());
            var calling = Kind.byRole(known.calling);
            int state = (known.wounded > 0 ? 1 : 0) | (level.getEntity(one.id()) instanceof Villager body && Escorts.leader(body) != null ? 2 : 0) | (one.adult() ? 0 : 4);
            folk.add(new Person(one.id(), one.name(), one.identity().race().getPath(), calling == null ? -1 : calling.ordinal(), known.skill, kind == null ? -1 : kind.ordinal(), known.mood, state, one.home() != null));
        }
        var houses = new ArrayList<House>();
        for (var one : hold.buildings) {
            boolean home = one.kind() == Kind.HOUSE;
            int there = (int) all.stream().filter(who -> home ? who.home() != null && one.beds().contains(who.home()) : one.work().equals(who.work()) && who.role().equals(one.kind().role)).count();
            houses.add(new House(one.kind().ordinal(), one.lacks(), one.has(), one.wants(), there, home ? one.beds().size() : one.jobs(), one.comfort(), one.door()));
        }
        var numbers = new int[HoldPackets.NUMBERS];
        numbers[HoldPackets.RANK] = hold.rank.ordinal();
        numbers[HoldPackets.FOLK] = all.size();
        numbers[HoldPackets.KIN] = hold.kin;
        numbers[HoldPackets.BEDS] = Steward.free(level, hold);
        numbers[HoldPackets.MOOD] = hold.mood;
        numbers[HoldPackets.BEAUTY] = hold.beauty;
        numbers[HoldPackets.FAME] = hold.fame;
        numbers[HoldPackets.LARDER] = (int) hold.larder;
        numbers[HoldPackets.KINDS] = hold.kinds();
        numbers[HoldPackets.GOODS] = hold.goods.stream().mapToInt(ItemStack::getCount).sum();
        numbers[HoldPackets.WOOD] = Masons.wood(level, player, hold);
        numbers[HoldPackets.STONE] = Masons.stone(level, player, hold);
        numbers[HoldPackets.WORK] = Masons.working(hold) ? Masons.done(hold) : Steward.workers(level, hold, Kind.BUILDER).isEmpty() ? -2 : -1;
        numbers[HoldPackets.FEAST_PRICE] = (int) Festive.price(hold);
        numbers[HoldPackets.READY] = Titles.asked(hold) && Titles.ready(level, hold, player) ? 1 : 0;
        numbers[HoldPackets.MINUTES] = Perils.minutes(hold);
        numbers[HoldPackets.DAYS] = hold.weary > level.getGameTime() ? (int) ((hold.weary - level.getGameTime() + Steward.DAY - 1) / Steward.DAY) : 0;
        numbers[HoldPackets.LORD] = hold.owner.equals(player.getUUID()) ? 1 : 0;
        var helpers = hold.helpers.entrySet().stream().map(one -> new HoldPackets.Helper(one.getKey(), one.getValue())).toList();
        long today = level.getDayTime() / Steward.DAY;
        var news = hold.news.stream().<Component>map(one -> Component.translatable(one.day() >= today ? "hold.medievalrpg.today" : today - one.day() == 1 ? "hold.medievalrpg.yesterday" : "hold.medievalrpg.days_ago", Math.max(0, today - one.day())).append(" ").append(one.text())).toList();
        var notes = List.of(Strangers.waits(level, hold), Festive.why(level, hold), Masons.working(hold) ? hold.works.getString("kind") : "", Perils.threatened(hold) ? hold.perils.getString("who") : "");
        var asks = !Titles.asked(hold) ? List.<Component>of() : List.of(Titles.from(hold), Titles.text(hold), Component.translatable("hold.medievalrpg.charge.worth", Steward.money(hold.charge.getLong("worth")), Math.max(0, hold.charge.getLong("until") - today)));
        return new HoldPackets.View(opens, hold.name, hold.ownerName, hold.banner, numbers, hold.copper, Wallet.funds(player), folk, houses, helpers, news, notes, asks, Culture.of(hold.race).habitat().getSerializedName(), said);
    }

    // ---- money and goods

    /** Takes {@code cost} from the coffers of the village, and what is missing from {@code player}. */
    static boolean pay(ServerPlayer player, Hold hold, long cost) {
        long own = Math.min(hold.copper, cost);
        if (cost > own && (Wallet.funds(player) < cost - own || !Wallet.pay(player, cost - own, List.of()))) return false;
        hold.copper -= own;
        return true;
    }

    /** Coins for {@code player}, in the pouch if they have one; false if there is no room for them. */
    static boolean give(ServerPlayer player, long copper) {
        return Wallet.deposit(player, copper) || Wallet.exchange(player, stack -> false, 0, copper);
    }

    /** The same, and what does not fit falls at their feet. */
    static void surely(ServerPlayer player, long copper) {
        if (copper <= 0 || give(player, copper)) return;
        for (var coin : rpg.medievalrpg.economy.Currency.values()) {
            long units = coin.units(copper);
            copper -= units * coin.copperValue();
            for (; units > 0; units -= 64) player.drop(new ItemStack(rpg.medievalrpg.registry.ModItems.coin(coin), (int) Math.min(64, units)), false);
        }
    }

    static int carried(ServerPlayer player, Predicate<ItemStack> what) {
        int count = 0;
        for (var stack : player.getInventory().items) if (what.test(stack)) count += stack.getCount();
        return count;
    }

    /** From the store first, and what is missing from what {@code player} carries. */
    static void take(ServerLevel level, ServerPlayer player, Hold hold, Predicate<ItemStack> what, int count) {
        int stored = Math.min(count, Steward.count(level, hold, what));
        Steward.take(level, hold, what, stored);
        count -= stored;
        for (var stack : player.getInventory().items) if (count > 0 && what.test(stack)) {
            int some = Math.min(count, stack.getCount());
            stack.shrink(some);
            count -= some;
        }
        player.inventoryMenu.broadcastChanges();
    }

    // ---- orders

    public static void act(ServerPlayer player, HoldPackets.Order order) {
        var level = player.server.overworld();
        var hold = player.level() == level ? Holds.around(level, player.blockPosition()) : null;
        if (hold == null || !hold.member(player.getUUID()) || player.distanceToSqr(hold.table.getCenter()) > REACH * REACH) return;
        boolean lord = hold.owner.equals(player.getUUID());
        String why = "";
        switch (order.action()) {
            case HoldPackets.COLLECT -> why = collect(player, hold);
            case HoldPackets.ASSIGN -> {
                if (!Steward.assign(level, hold, order.who(), order.value() < 0 ? null : Kind.byId(order.value()))) why = "no_room";
            }
            case HoldPackets.DISMISS -> {
                var one = Townsfolk.find(level, order.who());
                if (one != null && hold.folk.containsKey(one.id())) {
                    hold.folk.remove(one.id());
                    Escort.dismiss(one.id());
                    Townsfolk.leave(level, one.id());
                    hold.tell(level.getDayTime() / Steward.DAY, Component.translatable("hold.medievalrpg.news.left", one.name()));
                    Steward.arrange(level, hold);
                }
            }
            case HoldPackets.HELPER -> why = !lord ? "lord" : help(player, hold, order.text().strip());
            case HoldPackets.UNHELP -> {
                if (lord) hold.helpers.remove(order.who());
                else why = "lord";
            }
            case HoldPackets.RENAME -> {
                if (lord) Holds.rename(level, hold, order.text());
                else why = "lord";
            }
            case HoldPackets.FEAST -> why = Festive.celebrate(player, hold);
            case HoldPackets.PLAN -> {
                var kind = Kind.byId(order.value());
                var style = Culture.Habitat.TOWNS;
                for (var one : Culture.Habitat.values()) if (one.getSerializedName().equals(order.text())) style = one;
                if (!Masons.WORKS.contains(kind)) return;
                // One drawing at a time: a new one takes the place of the last.
                for (var stack : player.getInventory().items) if (stack.is(HoldThings.PLAN.get())) stack.setCount(0);
                ItemHandlerHelper.giveItemToPlayer(player, PlanItem.of(hold, kind, style));
                player.displayClientMessage(Component.translatable("hold.medievalrpg.works.plan"), true);
            }
            case HoldPackets.ESCORT -> {
                if (level.getEntity(order.who()) instanceof Villager one && Escort.may(player, one)) Escort.ask(player, one);
            }
            case HoldPackets.DELIVER -> why = Titles.deliver(player, hold);
            case HoldPackets.BANNER -> {
                var held = player.getMainHandItem().is(ItemTags.BANNERS) ? player.getMainHandItem() : player.getOffhandItem();
                if (!held.is(ItemTags.BANNERS)) why = "banner";
                else hold.banner = held.copyWithCount(1);
            }
            case HoldPackets.ABANDON -> {
                if (lord && order.text().strip().equalsIgnoreCase(hold.name)) {
                    Holds.abandon(player, hold);
                    player.closeContainer();
                    return;
                }
                why = "lord";
            }
            default -> {}
        }
        Holds.get(player.server).setDirty();
        if (!why.isEmpty()) player.displayClientMessage(Component.translatable("hold.medievalrpg.no." + why).withStyle(ChatFormatting.RED), true);
        HoldPackets.send(player, view(player, hold, false, why));
    }

    /** The coins go to whoever asks for them, and so do the goods that do not fit in the store. */
    private static String collect(ServerPlayer player, Hold hold) {
        if (hold.copper <= 0 && hold.goods.isEmpty()) return "nothing";
        if (hold.copper > 0 && give(player, hold.copper)) hold.copper = 0;
        for (var goods : hold.goods) {
            while (!goods.isEmpty()) {
                var some = goods.split(goods.getMaxStackSize());
                if (!player.getInventory().add(some)) {
                    goods.grow(some.getCount());
                    break;
                }
            }
        }
        hold.goods.removeIf(ItemStack::isEmpty);
        return "";
    }

    private static String help(ServerPlayer lord, Hold hold, String name) {
        if (name.isEmpty()) return "helper";
        if (hold.helpers.size() >= HELPERS) return "helpers";
        var online = lord.server.getPlayerList().getPlayerByName(name);
        // Whoever has been here before is known even if they are not playing now.
        var profile = online != null ? online.getGameProfile() : lord.server.getProfileCache() == null ? null : lord.server.getProfileCache().get(name).orElse(null);
        if (profile == null) return "helper";
        if (profile.getId().equals(hold.owner)) return "helper";
        hold.helpers.put(profile.getId(), profile.getName());
        if (online != null) online.sendSystemMessage(Component.translatable("hold.medievalrpg.helper", lord.getDisplayName(), hold.name).withStyle(ChatFormatting.GREEN));
        return "";
    }
}
