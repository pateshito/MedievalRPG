package rpg.medievalrpg.player.training;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.progression.XpRewards;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;

/**
 * What a learned profession is good for (DISEÑO_PROGRESION.md, section 4). Every perk grows with the profession's rank
 * (100 XP each) and is full at {@link #FULL_RANK}. Nothing here applies to a profession that is not learned, and the
 * XP of a forgotten profession brings its perks back when it is learned again.
 *
 * <ul>
 *     <li>Mining and woodcutting: faster breaking with a pickaxe or an axe, and extra ore or logs.</li>
 *     <li>Farming: extra produce from mature crops. Hunting: extra drops from wild adult animals.</li>
 *     <li>Smithing and tailoring: more durability on what is crafted (metal or leather), and for tailoring an extra
 *     carpet, bed or banner from time to time. Cooking: an extra portion of food.</li>
 *     <li>Trading: better prices, on top of Charisma.</li>
 *     <li>Weapon masteries, which need no master: more damage with swords, axes and bows, and shields that wear out
 *     more slowly.</li>
 * </ul>
 * General XP for an activity of a learned profession is doubled by {@link XpRewards}.
 */
public final class ProfessionPerks {
    public static final int FULL_RANK = 20;
    static final double BREAK_SPEED = 0.40;
    static final double EXTRA_DROP = 0.20;
    static final double EXTRA_CROP = 0.25;
    static final double DURABILITY = 0.30;
    static final double EXTRA_CRAFT = 0.20;
    static final double TRADE_BONUS = 0.10;
    static final double WEAPON_DAMAGE = 0.15;
    static final double SHIELD_WEAR = 0.50;
    static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "profession_speed");

    private ProfessionPerks() {}

    /** 0 to 1: how much of a perk of {@code track} the player has, or 0 without the profession. */
    public static double strength(Player player, TrainingTrack track) {
        if (!(player instanceof ServerPlayer server) || !TrainingService.knows(server, track)) return 0;
        return strength(track, server.getData(ModAttachments.TRAINING_XP).getOrDefault(track, 0));
    }

    private static double strength(TrainingTrack track, int xp) {
        return Math.min(FULL_RANK, track.rank(xp)) / (double) FULL_RANK;
    }

    /** What {@code track} gives with so much XP, in a few words. */
    public static Component describe(TrainingTrack track, int xp) {
        double[] perks = switch (track) {
            case MINING, WOODCUTTING -> new double[]{BREAK_SPEED, EXTRA_DROP};
            case FARMING -> new double[]{EXTRA_CROP};
            case HUNTING -> new double[]{EXTRA_DROP};
            case SMITHING -> new double[]{DURABILITY};
            case TAILORING -> new double[]{DURABILITY, EXTRA_CRAFT};
            case COOKING -> new double[]{EXTRA_CRAFT};
            case TRADING -> new double[]{TRADE_BONUS};
            case SWORDS, AXES, BOWS, POLEARMS, MACES -> new double[]{WEAPON_DAMAGE};
            case SHIELDS -> new double[]{SHIELD_WEAR};
        };
        var numbers = new Object[perks.length];
        for (int i = 0; i < perks.length; i++) numbers[i] = percent(perks[i] * strength(track, xp) * 100);
        return Component.translatable("training.medievalrpg.perk." + track.getSerializedName(), numbers);
    }

    private static String percent(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Integer.toString((int) rounded) : Double.toString(rounded);
    }

    /** More damage with the weapon a player has mastered: in the hand for a blow, or the one that shot an arrow. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var track = TrainingService.weaponTrack(player, event.getSource());
        double bonus = track == null ? 0 : WEAPON_DAMAGE * strength(player, track);
        if (bonus > 0) event.setAmount((float) (event.getAmount() * (1 + bonus)));
    }

    /** A master of the shield takes the blows so that it wears out more slowly. */
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        if (!event.getBlocked() || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        double saved = SHIELD_WEAR * strength(player, TrainingTrack.SHIELDS);
        if (saved > 0) event.setShieldDamage((float) (event.shieldDamage() * (1 - saved)));
    }

    /** Extra trade bonus from the trading profession, added to Charisma's. */
    public static double tradeBonus(ServerPlayer player) {
        return TRADE_BONUS * strength(player, TrainingTrack.TRADING);
    }

    /** The bonus to block breaking speed with the item in hand. */
    static double breakSpeed(ServerPlayer player) {
        var tool = player.getMainHandItem();
        if (tool.is(ItemTags.PICKAXES)) return BREAK_SPEED * strength(player, TrainingTrack.MINING);
        if (tool.is(ItemTags.AXES)) return BREAK_SPEED * strength(player, TrainingTrack.WOODCUTTING);
        return 0;
    }

    /** Keeps the break speed modifier in step with the tool in hand. Attributes reach the client on their own. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 5 == 0) refreshSpeed(player);
    }

    public static void refreshSpeed(ServerPlayer player) {
        var instance = player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
        if (instance == null) return;
        double bonus = player instanceof FakePlayer ? 0 : breakSpeed(player);
        var current = instance.getModifier(SPEED_ID);
        if (bonus <= 0) {
            if (current != null) instance.removeModifier(SPEED_ID);
        } else if (current == null || Math.abs(current.amount() - bonus) > 1e-6) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(SPEED_ID, bonus,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    /** Extra ore, logs or produce from natural blocks broken by a player who knows the profession. */
    public static void onBlockDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.isCreative() || event.getDrops().isEmpty()) {
            return;
        }
        var state = event.getState();
        var tool = event.getTool();
        double chance;
        boolean ore = state.is(Tags.Blocks.ORES);
        if (ore && tool.is(ItemTags.PICKAXES)) {
            chance = EXTRA_DROP * strength(player, TrainingTrack.MINING);
        } else if (state.is(BlockTags.LOGS) && tool.is(ItemTags.AXES)) {
            chance = EXTRA_DROP * strength(player, TrainingTrack.WOODCUTTING);
        } else if (XpRewards.matureCrop(state)) {
            chance = EXTRA_CROP * strength(player, TrainingTrack.FARMING);
        } else {
            return;
        }
        if (chance <= 0 || placed(event)) return;
        var block = state.getBlock().asItem();
        var extra = new ArrayList<ItemEntity>();
        for (var drop : event.getDrops()) {
            // A silk-touched ore drops itself; copying it would let the same ore be broken again for more.
            if (ore && drop.getItem().is(block)) continue;
            if (player.getRandom().nextDouble() < chance) {
                var copy = new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy());
                copy.setDefaultPickUpDelay();
                extra.add(copy);
            }
        }
        event.getDrops().addAll(extra);
    }

    /** Whether a player put there the ore or the log that was broken. */
    public static boolean placed(BlockDropsEvent event) {
        if (!event.getState().is(Tags.Blocks.ORES) && !event.getState().is(BlockTags.LOGS)) return false;
        return event.getLevel().getChunkAt(event.getPos()).getData(ModAttachments.PLACED_TRAINING_BLOCKS)
                .contains(event.getPos().asLong());
    }

    /** Extra drops from a wild adult animal hunted by a player who knows hunting. */
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Animal animal) || animal.isBaby() || !TrainingService.wild(animal)
                || !(event.getSource().getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        double chance = EXTRA_DROP * strength(player, TrainingTrack.HUNTING);
        if (chance <= 0) return;
        var extra = new ArrayList<ItemEntity>();
        for (var drop : event.getDrops()) {
            if (player.getRandom().nextDouble() < chance) {
                var copy = new ItemEntity(animal.level(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy());
                copy.setDefaultPickUpDelay();
                extra.add(copy);
            }
        }
        event.getDrops().addAll(extra);
    }

    /**
     * More durability on a metal or leather item in the crafting result, for a smith or a tailor. Called whenever the
     * result is assembled, so the player sees it before taking it and shift-clicking gets it too.
     */
    public static void improveCraftResult(Player player, ItemStack result) {
        if (result.isEmpty() || !result.isDamageableItem()) return;
        var track = TrainingService.craftingTrack(result);
        if (track != TrainingTrack.SMITHING && track != TrainingTrack.TAILORING) return;
        double bonus = DURABILITY * strength(player, track);
        if (bonus <= 0) return;
        int base = result.getItem().getDefaultInstance().getMaxDamage();
        result.set(DataComponents.MAX_DAMAGE, (int) Math.round(base * (1 + bonus)));
    }

    /** From time to time an extra carpet, bed or banner for a tailor, or an extra portion of food for a cook. */
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var result = event.getCrafting();
        var track = TrainingService.craftingTrack(result);
        if ((track == TrainingTrack.TAILORING && !result.isDamageableItem()) || track == TrainingTrack.COOKING) {
            bonusItems(player, result, 1, EXTRA_CRAFT * strength(player, track));
        }
    }

    /** Each smelted portion of food may come with another one for a cook. */
    public static void onSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                && event.getSmelting().has(DataComponents.FOOD)) {
            bonusItems(player, event.getSmelting(), event.getSmelting().getCount(),
                    EXTRA_CRAFT * strength(player, TrainingTrack.COOKING));
        }
    }

    private static void bonusItems(ServerPlayer player, ItemStack made, int tries, double chance) {
        if (chance <= 0 || made.isEmpty()) return;
        int extra = 0;
        for (int i = 0; i < Math.min(64, tries); i++) {
            if (player.getRandom().nextDouble() < chance) extra++;
        }
        if (extra == 0) return;
        var bonus = made.copyWithCount(extra);
        if (!player.getInventory().add(bonus)) {
            player.drop(bonus, false);
        }
    }
}
