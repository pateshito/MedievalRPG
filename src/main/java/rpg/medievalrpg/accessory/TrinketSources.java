package rpg.medievalrpg.accessory;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import rpg.medievalrpg.Medievalrpg;

import java.util.List;
import java.util.Map;

/** Where the accessories that are neither found nor crafted come from: the shops, a deed, the festival or a wanderer. */
public final class TrinketSources {
    /**
     * One sold in the shops of a role: its price in copper and what its maker needs for another. That is never more of anything than for the rest of
     * their work: a workshop keeps by it what its largest recipe asks for, and the others of the village would go without.
     */
    public record Ware(Trinket trinket, List<String> shops, long price, Map<String, Integer> made) {}

    public static final List<Ware> WARES = List.of(
            new Ware(Trinket.STRAW_HAT, List.of("farm"), 140, Map.of("wheat", 3)),
            new Ware(Trinket.EXPLORER_HAT, List.of("town_hall"), 260, Map.of("paper", 4, "feather", 1)),
            new Ware(Trinket.INNKEEPER_SPOON, List.of("inn"), 160, Map.of("bowl", 1, "honey_bottle", 1)),
            new Ware(Trinket.SPIKED_BRACELET, List.of("smithy", "dwarf_smithy"), 320, Map.of("iron_ingot", 2, "flint", 2)),
            new Ware(Trinket.BOXING_GLOVES, List.of("barracks"), 240, Map.of("iron_ingot", 1, "stick", 1)),
            new Ware(Trinket.MONOCLE, List.of("guild"), 700, Map.of("lapis_lazuli", 2, "paper", 2)),
            new Ware(Trinket.LEAF_BROOCH, List.of("elf_market"), 420, Map.of("string", 2, "leather", 1)),
            new Ware(Trinket.MINER_RING, List.of("mine"), 450, Map.of("torch", 2, "bread", 1)),
            new Ware(Trinket.HEALING_PENDANT, List.of("healer"), 480, Map.of("sugar", 1, "glass_bottle", 1)),
            new Ware(Trinket.RIDER_BELT, List.of("stable"), 380, Map.of("leather", 3)),
            new Ware(Trinket.SCAFFOLD_HARNESS, List.of("builder"), 300, Map.of("iron_nugget", 4, "bamboo", 4)));

    /** Those given once, for a deed: the advancement that tells it was done. */
    public static final Map<String, Trinket> DEEDS = Map.of(
            "first_errand", Trinket.GARDENER_GLOVES,
            "pick_lock", Trinket.THIEF_GLOVES,
            "found_village", Trinket.BUILDER_GLOVES,
            "conquer_village", Trinket.WAR_CAPE,
            "guild_rank_b", Trinket.GUILD_MEDAL,
            "kings_duel", Trinket.SIGNET_RING,
            "mount_bred", Trinket.CLAW_BRACELET);

    /** Tokens of the festival its bracelet costs. */
    public static final int FESTIVAL_TOKENS = 10;
    private static final String GIVEN = "medievalrpg:accessories_given";

    private TrinketSources() {}

    static void register() {
        var game = NeoForge.EVENT_BUS;
        game.addListener((AdvancementEvent.AdvancementEarnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) deed(player, event.getAdvancement().id());
        });
        // Also for what was done before there were accessories.
        game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) remember(player);
        });
        game.addListener((WandererTradesEvent event) -> event.getGenericTrades().add((trader, random) ->
                new MerchantOffer(new ItemCost(Items.EMERALD, 14), new ItemStack(Trinkets.item(Trinket.POTION_BELT)), 1, 10, 0.05F)));
    }

    public static void remember(ServerPlayer player) {
        for (String deed : DEEDS.keySet()) {
            var id = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, deed);
            var advancement = player.server.getAdvancements().get(id);
            if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) deed(player, id);
        }
    }

    private static void deed(ServerPlayer player, ResourceLocation advancement) {
        var trinket = advancement.getNamespace().equals(Medievalrpg.MODID) ? DEEDS.get(advancement.getPath()) : null;
        if (trinket == null || player instanceof FakePlayer) return;
        // Kept with the player, also after dying.
        var kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        var given = kept.getList(GIVEN, Tag.TAG_STRING);
        if (given.contains(StringTag.valueOf(trinket.id()))) return;
        given.add(StringTag.valueOf(trinket.id()));
        kept.put(GIVEN, given);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        var stack = new ItemStack(Trinkets.item(trinket));
        player.sendSystemMessage(Component.translatable("accessory.medievalrpg.given", stack.getDisplayName()).withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.6F);
        ItemHandlerHelper.giveItemToPlayer(player, stack);
    }
}
