package rpg.medievalrpg.arsenal;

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

/** Where the weapons that are neither found nor crafted come from: the shops, a deed, the festival or a wanderer. */
public final class RelicSources {
    /** One sold in the shops of a role: its price in copper and what its maker needs for another, which is never more of anything than for the rest of their work. */
    public record Ware(String item, List<String> shops, long price, Map<String, Integer> made) {
        private Ware(Relic relic, List<String> shops, long price, Map<String, Integer> made) {
            this(relic.id(), shops, price, made);
        }
    }

    public static final List<Ware> WARES = List.of(
            new Ware("steel_ingot", List.of("smithy", "dwarf_smithy"), 45, Map.of("iron_ingot", 1, "coal", 1)),
            new Ware("iron_throwing_knife", List.of("smithy"), 35, Map.of("iron_ingot", 1)),
            new Ware("iron_spear", List.of("smithy"), 180, Map.of("iron_ingot", 1, "flint", 1)),
            new Ware("iron_battleaxe", List.of("smithy"), 550, Map.of("iron_ingot", 2, "coal", 1)),
            new Ware("steel_warhammer", List.of("dwarf_smithy"), 1_400, Map.of("iron_ingot", 2, "coal", 1)),
            new Ware("bronze_heavy_crossbow", List.of("gnome_smithy"), 320, Map.of("copper_ingot", 6, "iron_ingot", 1)),
            new Ware("iron_halberd", List.of("barracks"), 430, Map.of("iron_ingot", 2, "stick", 1)),
            new Ware("iron_heavy_crossbow", List.of("barracks"), 430, Map.of("iron_ingot", 2, "stick", 1)),
            new Ware("iron_longbow", List.of("elf_market"), 300, Map.of("string", 2, "leather", 1)),
            new Ware("silver_rapier", List.of("elf_market"), 560, Map.of("string", 1, "leather", 1)),
            new Ware("wooden_quarterstaff", List.of("lumber"), 15, Map.of("stick", 2)),
            new Ware("wooden_shortbow", List.of("lumber"), 45, Map.of("string", 3, "stick", 2)),
            new Ware(Relic.LEAFBLADE, List.of("elf_market"), 900, Map.of("string", 2, "leather", 1)),
            new Ware(Relic.OATHKEEPER, List.of("barracks"), 1_500, Map.of("iron_ingot", 2, "stick", 1)),
            new Ware(Relic.MOUNTAIN_HEART, List.of("dwarf_smithy"), 1_800, Map.of("iron_ingot", 2, "coal", 1)),
            new Ware(Relic.HARPOON, List.of("harbour"), 800, Map.of("string", 2, "stick", 3)));

    /** What some of those cost before, which a {@code trade.json} may still say, and the name of what is no longer made. */
    public static final Map<String, List<Long>> BEFORE = Map.of("iron_spear", List.of(120L), "iron_battleaxe", List.of(250L), "steel_warhammer", List.of(480L, 650L), "bronze_heavy_crossbow", List.of(170L),
            "iron_halberd", List.of(260L), "iron_heavy_crossbow", List.of(230L), "iron_longbow", List.of(190L), "silver_rapier", List.of(420L));
    public static final Map<String, String> RENAMED = Map.of("copper_heavy_crossbow", "bronze_heavy_crossbow");

    /** Those given once, for a deed: the advancement that tells it was done. */
    public static final Map<String, Relic> DEEDS = Map.of(
            "level_10", Relic.PUPIL,
            "slay_dragon", Relic.DRAGONBANE,
            "free_village", Relic.LIBERATOR,
            "hold_feast", Relic.HARVEST_MOON);

    /** Tokens of the festival its bow costs. */
    public static final int FESTIVAL_TOKENS = 14;
    private static final String GIVEN = "medievalrpg:weapons_given";

    private RelicSources() {}

    static void register() {
        var game = NeoForge.EVENT_BUS;
        game.addListener((AdvancementEvent.AdvancementEarnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) deed(player, event.getAdvancement().id());
        });
        // Also for what was done before there were weapons to give.
        game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) remember(player);
        });
        game.addListener((WandererTradesEvent event) -> event.getRareTrades().add((trader, random) ->
                new MerchantOffer(new ItemCost(Items.EMERALD, 18), new ItemStack(Arsenal.item(Relic.STAR_KNIVES)), 1, 10, 0.05F)));
    }

    public static void remember(ServerPlayer player) {
        for (String deed : DEEDS.keySet()) {
            var id = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, deed);
            var advancement = player.server.getAdvancements().get(id);
            if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) deed(player, id);
        }
    }

    private static void deed(ServerPlayer player, ResourceLocation advancement) {
        var relic = advancement.getNamespace().equals(Medievalrpg.MODID) ? DEEDS.get(advancement.getPath()) : null;
        if (relic == null || player instanceof FakePlayer) return;
        // Kept with the player, also after dying.
        var kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        var given = kept.getList(GIVEN, Tag.TAG_STRING);
        if (given.contains(StringTag.valueOf(relic.id()))) return;
        given.add(StringTag.valueOf(relic.id()));
        kept.put(GIVEN, given);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        var stack = new ItemStack(Arsenal.item(relic));
        player.sendSystemMessage(Component.translatable("arsenal.medievalrpg.given", stack.getDisplayName()).withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.6F);
        ItemHandlerHelper.giveItemToPlayer(player, stack);
    }
}
