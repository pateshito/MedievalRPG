package rpg.medievalrpg.rune;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.training.ProfessionPerks;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What sets dwarves apart: they find runestones in the ore they mine and engrave runes in any weapon, tool or armour. Their
 * forging level, apart from the general one, says which runes and how many in a piece. A runed thing serves whoever has it.
 */
public final class RuneSmith {
    public static final ResourceLocation RACE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dwarf");
    /** Chance of a runestone in an ore, and below the deepslate line. */
    static final double STONE_CHANCE = 0.06, DEEP_CHANCE = 0.12;
    static final int ORE_XP = 1, RICH_ORE_XP = 4;
    /** The share of the wear that a tempered thing does not take. */
    static final double TEMPER = 0.2;
    /** The highest level of the runes that the smiths of a dwarven village engrave. */
    private static final int HIRED_LEVEL = 2;

    private RuneSmith() {}

    /** Whether {@code player} is a dwarf. Known on both sides for the player of each client. */
    public static boolean is(Player player) {
        var character = player.level().isClientSide() ? player.getData(ModAttachments.CHARACTER_STATUS).identity()
                : player.getData(ModAttachments.PLAYER_PROFILE).character();
        return character.filter(identity -> identity.race().equals(RACE)).isPresent();
    }

    public static ForgeState state(Player player) {
        return player.getData(ModAttachments.FORGE);
    }

    public static List<Rune> runes(ItemStack stack) {
        return stack.getOrDefault(RuneItems.RUNES.get(), List.of());
    }

    // ---- engraving

    static void engrave(ItemStack stack, Rune rune) {
        var runes = new ArrayList<>(runes(stack));
        if (runes.contains(rune)) return;
        runes.add(rune);
        stack.set(RuneItems.RUNES.get(), List.copyOf(runes));
    }

    static void erase(ItemStack stack, Rune rune) {
        var runes = new ArrayList<>(runes(stack));
        if (!runes.remove(rune)) return;
        if (runes.isEmpty()) stack.remove(RuneItems.RUNES.get());
        else stack.set(RuneItems.RUNES.get(), List.copyOf(runes));
    }

    /** The wear that a tempered thing takes out of {@code amount}; called whenever anything wears down. */
    public static int wear(ItemStack stack, int amount, RandomSource random) {
        if (amount <= 0 || !runes(stack).contains(Rune.TEMPER)) return amount;
        int left = 0;
        for (int i = 0; i < Math.min(amount, 1_000); i++) if (random.nextDouble() >= TEMPER) left++;
        return left + Math.max(0, amount - 1_000);
    }

    /** What a dwarf learns, telling of a new level. */
    static void learn(ServerPlayer dwarf, ForgeState after) {
        int before = state(dwarf).level();
        dwarf.setData(ModAttachments.FORGE, after);
        if (after.level() == before) return;
        dwarf.sendSystemMessage(Component.translatable("rune.medievalrpg.level_up", after.level(), after.slots()).withStyle(ChatFormatting.GOLD));
        dwarf.playNotifySound(SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6F, 1.2F);
        if (after.level() >= Milestones.FORGE_LEVEL) Milestones.grant(dwarf, "forge_level_3");
    }

    /** The runes that the smith of a village could engrave in {@code stack}, which must have none. */
    private static List<Rune> hired(ItemStack stack) {
        if (!runes(stack).isEmpty()) return List.of();
        return Arrays.stream(Rune.values()).filter(rune -> rune.level() <= HIRED_LEVEL && rune.canGoIn(stack)).toList();
    }

    public static boolean canHire(ItemStack stack) {
        return !hired(stack).isEmpty();
    }

    /** The smith of a village engraves one of the simple runes, whichever comes out. */
    public static void engraveFor(ServerPlayer player, ItemStack stack) {
        var known = hired(stack);
        if (known.isEmpty()) return;
        var rune = known.get(player.getRandom().nextInt(known.size()));
        engrave(stack, rune);
        player.sendSystemMessage(Component.translatable("rune.medievalrpg.hired", rune.title(), stack.getHoverName()).withStyle(ChatFormatting.GOLD));
    }

    // ---- mining

    /** Ore teaches a dwarf and may hide a runestone. What a player placed does neither. */
    static void onOre(BlockDropsEvent event) {
        var state = event.getState();
        if (!(event.getBreaker() instanceof ServerPlayer dwarf) || dwarf instanceof FakePlayer || dwarf.isCreative() || event.getDrops().isEmpty()
                || !state.is(Tags.Blocks.ORES) || !event.getTool().is(ItemTags.PICKAXES) || !is(dwarf) || ProfessionPerks.placed(event)) return;
        learn(dwarf, state(dwarf).gain(state.is(BlockTags.NEEDS_IRON_TOOL) || state.is(BlockTags.NEEDS_DIAMOND_TOOL) ? RICH_ORE_XP : ORE_XP));
        if (dwarf.getRandom().nextDouble() >= (event.getPos().getY() < 0 ? DEEP_CHANCE : STONE_CHANCE)) return;
        var at = event.getPos().getCenter();
        var stone = new ItemEntity(event.getLevel(), at.x, at.y, at.z, new ItemStack(RuneItems.RUNESTONE.get()));
        stone.setDefaultPickUpDelay();
        event.getDrops().add(stone);
        dwarf.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1, 0.8F);
    }
}
