package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.MenuItem;
import rpg.medievalrpg.networking.FestivalPackets;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.village.Settlement;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The stalls of a {@link Festival}: the tokens its games give and what they buy, among it a dish that only one people makes. */
public final class FestivalGoods {
    private static final int LASTS = 20 * 60 * 8;
    private static final double REACH = 8;
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredBlock<Stall> STALL = BLOCKS.registerBlock("festival_stall", Stall::new, BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL).noLootTable());
    private static final DeferredItem<Item> TOKEN = ITEMS.registerSimpleItem("festival_token", new Item.Properties().rarity(Rarity.UNCOMMON));

    private record Gift(Holder<MobEffect> effect, int strength) {}

    private static final Map<Festival.Custom, DeferredItem<MenuItem>> DISHES = new EnumMap<>(Festival.Custom.class);

    static {
        dish(Festival.Custom.HUMAN, "harvest_pie", false, new Gift(MobEffects.HEALTH_BOOST, 2), new Gift(MobEffects.REGENERATION, 0));
        dish(Festival.Custom.ELF, "moonpetal_tart", false, new Gift(MobEffects.MOVEMENT_SPEED, 1), new Gift(MobEffects.JUMP, 1));
        dish(Festival.Custom.DWARF, "anvil_stout", true, new Gift(MobEffects.DIG_SPEED, 2), new Gift(MobEffects.DAMAGE_RESISTANCE, 0));
        dish(Festival.Custom.GIANT, "summit_roast", false, new Gift(MobEffects.HEALTH_BOOST, 4));
        dish(Festival.Custom.GOBLIN, "popping_fritters", false, new Gift(MobEffects.MOVEMENT_SPEED, 2));
        dish(Festival.Custom.GNOME, "spark_candy", false, new Gift(MobEffects.DIG_SPEED, 1), new Gift(MobEffects.MOVEMENT_SPEED, 1));
        dish(Festival.Custom.ORC, "ember_skewer", false, new Gift(MobEffects.DAMAGE_BOOST, 1), new Gift(MobEffects.FIRE_RESISTANCE, 0));
        dish(Festival.Custom.BEASTFOLK, "smoked_river_fish", false, new Gift(MobEffects.WATER_BREATHING, 0), new Gift(MobEffects.DOLPHINS_GRACE, 0), new Gift(MobEffects.DAMAGE_BOOST, 0));
        dish(Festival.Custom.DARK_ELF, "shadow_mushrooms", false, new Gift(MobEffects.INVISIBILITY, 0), new Gift(MobEffects.NIGHT_VISION, 0));
    }

    private FestivalGoods() {}

    private static void dish(Festival.Custom custom, String id, boolean drink, Gift... gifts) {
        var food = new FoodProperties.Builder().nutrition(8).saturationModifier(1).alwaysEdible();
        for (var gift : gifts) food.effect(() -> new MobEffectInstance(gift.effect(), LASTS, gift.strength()), 1);
        DISHES.put(custom, ITEMS.registerItem(id, properties -> new MenuItem(properties, drink), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON).food(food.build())));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    public static List<Item> items() {
        var all = new ArrayList<Item>(List.of(TOKEN.get()));
        for (var dish : DISHES.values()) all.add(dish.get());
        return all;
    }

    public static Item token() {
        return TOKEN.get();
    }

    static Block stall() {
        return STALL.get();
    }

    /** What the people of {@code custom} cook; in the capitals, a dish of any of them. */
    static Item dish(Festival.Custom custom, long day) {
        var own = DISHES.get(custom);
        return own != null ? own.get() : List.copyOf(DISHES.values()).get(Math.floorMod(day, DISHES.size())).get();
    }

    // ---- the counter

    static final class Stall extends HorizontalDirectionalBlock {
        private static final com.mojang.serialization.MapCodec<Stall> CODEC = simpleCodec(Stall::new);

        Stall(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected com.mojang.serialization.MapCodec<Stall> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer server) open(server, pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    /** Shows the board of the feast at the stall in {@code pos}. */
    static void open(ServerPlayer player, BlockPos pos) {
        var village = visited(player, pos);
        if (village != null) FestivalPackets.open(player, board(player, village, pos));
    }

    /** The village whose feast {@code player} may join at the stall in {@code pos}, or null, having told them why. */
    @Nullable
    private static Settlement visited(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (!level.isLoaded(pos) || !level.getBlockState(pos).is(STALL.get()) || player.distanceToSqr(pos.getCenter()) > REACH * REACH) return null;
        var village = Festival.at(level, pos);
        String problem = village == null ? "closed" : Sides.of(player) != village.side() || NpcLaw.wanted(level, village.center, player) ? "unwelcome" : null;
        if (problem == null) return village;
        player.displayClientMessage(Component.translatable("festival.medievalrpg.problem." + problem).withStyle(ChatFormatting.RED), true);
        return null;
    }

    static FestivalPackets.Board board(ServerPlayer player, Settlement village, BlockPos pos) {
        var level = player.serverLevel();
        var feast = Festival.feast(level, village.center);
        var custom = Festival.Custom.of(village);
        var games = new ArrayList<FestivalPackets.Entry>();
        for (var kind : FestivalGames.Kind.values()) {
            String holder = "";
            int best = 0;
            for (var entry : feast.marks.entrySet()) {
                int mark = entry.getValue()[kind.ordinal()];
                if (!kind.better(mark, best)) continue;
                best = mark;
                holder = level.getServer().getProfileCache() == null ? "" : level.getServer().getProfileCache().get(entry.getKey()).map(com.mojang.authlib.GameProfile::getName).orElse("");
                var online = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (online != null) holder = online.getDisplayName().getString();
            }
            games.add(new FestivalPackets.Entry(feast.mark(player.getUUID(), kind), feast.paid(player.getUUID(), kind), FestivalGames.prize(custom.loved == kind), best, holder));
        }
        return new FestivalPackets.Board(pos, custom.ordinal(), rpg.medievalrpg.village.VillageWelcome.name(level, village.nameKey()), player.getInventory().countItem(token()), Festival.left(level, village.center) / 20, games);
    }

    /** What a player chose on the board: a game by its number, or the goods. */
    public static void choose(ServerPlayer player, BlockPos pos, int what) {
        var village = visited(player, pos);
        if (village == null) return;
        if (what == FestivalPackets.GOODS) {
            new Seller(player, village).openTradingScreen(player, STALL.get().getName(), 1);
            return;
        }
        var kinds = FestivalGames.Kind.values();
        if (what < 0 || what >= kinds.length) return;
        var problem = FestivalGames.begin(player, village, kinds[what]);
        if (problem != null) player.displayClientMessage(Component.translatable("festival.medievalrpg.problem." + problem).withStyle(ChatFormatting.RED), true);
    }

    // ---- the goods

    static final class Seller implements Merchant {
        private Player customer;
        private MerchantOffers offers;

        Seller(ServerPlayer player, Settlement village) {
            customer = player;
            offers = goods(player.serverLevel(), village);
        }

        @Override
        public void setTradingPlayer(@Nullable Player player) {
            customer = player;
        }

        @Override
        public Player getTradingPlayer() {
            return customer;
        }

        @Override
        public MerchantOffers getOffers() {
            return offers;
        }

        @Override
        public void overrideOffers(MerchantOffers next) {
            offers = next;
        }

        @Override
        public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {}

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {}

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public SoundEvent getNotifyTradeSound() {
            return SoundEvents.VILLAGER_YES;
        }

        @Override
        public boolean isClientSide() {
            return false;
        }
    }

    static MerchantOffers goods(ServerLevel level, Settlement village) {
        var custom = Festival.Custom.of(village);
        long day = level.getDayTime() / Festival.DAY;
        var offers = new MerchantOffers();
        offers.add(offer(1, new ItemStack(dish(custom, day), 2)));
        offers.add(offer(1, new ItemStack(Items.FIREWORK_ROCKET, 8)));
        offers.add(offer(2, new ItemStack(Items.EXPERIENCE_BOTTLE, 6)));
        offers.add(offer(3, new ItemStack(ModItems.repairKit())));
        offers.add(offer(4, new ItemStack(Items.GOLDEN_APPLE, 2)));
        offers.add(offer(rpg.medievalrpg.accessory.TrinketSources.FESTIVAL_TOKENS, new ItemStack(rpg.medievalrpg.accessory.Trinkets.item(rpg.medievalrpg.accessory.Trinket.FESTIVAL_BRACELET))));
        offers.add(offer(rpg.medievalrpg.arsenal.RelicSources.FESTIVAL_TOKENS, new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Relic.FAIR_BOW))));
        // The same book all day long, so that nobody opens the stall again and again for a better one.
        var random = net.minecraft.util.RandomSource.create(village.center.asLong() ^ day * 0x9E3779B97F4A7C15L);
        var book = EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 30, level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getTag(net.minecraft.tags.EnchantmentTags.ON_RANDOM_LOOT).orElseThrow().stream());
        offers.add(offer(8, book));
        offers.add(offer(12, new ItemStack(ModItems.rebirthScroll())));
        offers.add(offer(24, new ItemStack(Items.TOTEM_OF_UNDYING)));
        return offers;
    }

    private static MerchantOffer offer(int tokens, ItemStack what) {
        return new MerchantOffer(new ItemCost(TOKEN.get(), tokens), what, 99, 0, 0);
    }
}
