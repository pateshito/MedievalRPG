package rpg.medievalrpg.npc;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import rpg.medievalrpg.economy.TradeCatalog;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.TradePackets;
import rpg.medievalrpg.rune.RuneItems;
import rpg.medievalrpg.rune.RuneSmith;

import java.util.List;
import java.util.function.LongUnaryOperator;

/**
 * Work an NPC does for the player for coins (master spec, section 20): the smith repairs the item in the main hand (that of
 * the dwarves also engraves a rune in it), the
 * guards heal, and the innkeeper rents a room that heals, feeds and makes the inn the player's respawn point.
 * {@code price} turns a base price into what this player pays (Charisma and friendship).
 */
final class NpcServices {
    /** {@code problem} is null when the service was done; then {@code price} is what the player paid. */
    record Result(String problem, long price) {}

    private NpcServices() {}

    /** Base price of the service for the player as things stand, or -1 when there is nothing to do. */
    static long basePrice(ServerPlayer player, TradeCatalog.Service service) {
        return switch (service.id()) {
            case "repair" -> {
                var item = player.getMainHandItem();
                if (!item.isDamageableItem() || item.getDamageValue() <= 0) yield -1;
                int tenths = (int) Math.ceil(item.getDamageValue() * 10.0 / item.getMaxDamage());
                yield service.price() * Math.max(1, tenths);
            }
            case "engrave" -> RuneSmith.canHire(player.getMainHandItem()) ? service.price() : -1;
            case "heal" -> needsHealing(player) ? service.price() : -1;
            default -> service.price();
        };
    }

    private static boolean needsHealing(ServerPlayer player) {
        return player.getHealth() < player.getMaxHealth() || player.isOnFire() || player.getActiveEffects().stream()
                .anyMatch(effect -> effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
    }

    private static ItemStack icon(ServerPlayer player, TradeCatalog.Service service) {
        return switch (service.id()) {
            case "repair" -> player.getMainHandItem().isDamageableItem() ? player.getMainHandItem().copyWithCount(1)
                    : new ItemStack(Items.ANVIL);
            case "engrave" -> new ItemStack(RuneItems.RUNESTONE.get());
            case "heal" -> new ItemStack(Items.GLISTERING_MELON_SLICE);
            default -> new ItemStack(Items.RED_BED);
        };
    }

    static TradePackets.Service describe(ServerPlayer player, TradeCatalog.Service service, LongUnaryOperator price) {
        long base = basePrice(player, service);
        if (base < 0) {
            return new TradePackets.Service(service.id(), icon(player, service), 0, "nothing_" + service.id());
        }
        long cost = price.applyAsLong(base);
        return new TradePackets.Service(service.id(), icon(player, service), cost,
                Wallet.funds(player) < cost ? "cannot_afford" : "");
    }

    static Result perform(ServerPlayer player, AbstractVillager villager, TradeCatalog.Service service,
                          LongUnaryOperator price) {
        long base = basePrice(player, service);
        if (base < 0) return new Result("nothing_" + service.id(), 0);
        long cost = price.applyAsLong(base);
        if (Wallet.funds(player) < cost) return new Result("cannot_afford", 0);
        if (!Wallet.pay(player, cost, List.of())) return new Result("no_space", 0);
        switch (service.id()) {
            case "repair" -> player.getMainHandItem().setDamageValue(0);
            case "engrave" -> RuneSmith.engraveFor(player, player.getMainHandItem());
            case "heal" -> heal(player);
            default -> {
                heal(player);
                player.getFoodData().eat(20, 1.0F);
                player.setRespawnPosition(player.level().dimension(), villager.blockPosition(), villager.getYRot(),
                        true, false);
            }
        }
        player.inventoryMenu.broadcastChanges();
        return new Result(null, cost);
    }

    private static void heal(ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        var harmful = player.getActiveEffects().stream()
                .filter(effect -> effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                .map(effect -> effect.getEffect()).toList();
        harmful.forEach(player::removeEffect);
    }
}
