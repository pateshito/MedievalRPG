package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.sound.ModSounds;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;

/** What its founder is called for having a village, what others ask of it, and the fame it has. */
public final class Titles {
    private static final int EVERY = 3, WAITS = 6, XP = 250, TRUST = 2;
    /** Ask for these, so many for each rank, and for what they are worth. */
    private static final Object[][] GOODS = {{Items.WHEAT, 48, 1}, {Items.OAK_LOG, 48, 3}, {Items.IRON_INGOT, 10, 20}, {Items.COAL, 24, 5}, {Items.WHITE_WOOL, 20, 4}, {Items.COBBLESTONE, 96, 1}, {Items.LEATHER, 14, 8}, {Items.CARROT, 40, 2}, {Items.BREAD, 24, 4}, {Items.ARROW, 48, 2}};

    private Titles() {}

    static MutableComponent title(Hold hold) {
        return Component.translatable("hold.medievalrpg.title." + hold.rank.getSerializedName(), hold.name);
    }

    /** How much better shops everywhere treat who has founded a village known far and wide. */
    public static double renown(MinecraftServer server, UUID player) {
        var hold = Holds.get(server).of(player);
        return hold == null ? 0 : Math.min(0.1, hold.fame / 500.0);
    }

    public static void onTabName(PlayerEvent.TabListNameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.server == null) return;
        var hold = Holds.get(player.server).of(player.getUUID());
        if (hold == null) return;
        var name = event.getDisplayName() == null ? player.getName() : event.getDisplayName();
        event.setDisplayName(Component.empty().append(name).append(Component.literal(" ").append(title(hold)).withStyle(ChatFormatting.GOLD)));
    }

    static void refresh(ServerLevel level, Hold hold) {
        var lord = level.getServer().getPlayerList().getPlayer(hold.owner);
        if (lord != null) lord.refreshTabListName();
    }

    // ---- what they are asked

    static boolean asked(Hold hold) {
        return !hold.charge.getString("what").isEmpty();
    }

    /** Once a day: somebody may ask something of the village, or no longer wait for it. */
    static void day(ServerLevel level, Hold hold, long today) {
        var tag = hold.charge;
        if (asked(hold)) {
            if (today < tag.getLong("until")) return;
            hold.tell(today, Component.translatable("hold.medievalrpg.charge.over", from(hold)));
            hold.charge = new CompoundTag();
            hold.charge.putLong("next", today + 1);
            return;
        }
        if (hold.rank == Rank.CAMP || today < tag.getLong("next") || level.getGameTime() < hold.weary) return;
        ask(level, hold, today);
    }

    static void ask(ServerLevel level, Hold hold, long today) {
        var tag = new CompoundTag();
        var random = level.random;
        var capital = Settlements.get(level).capital(hold.side).orElse(null);
        boolean king = capital != null && random.nextInt(3) == 0;
        var from = king ? capital : Settlements.get(level).all().stream().filter(village -> village.side() == hold.side && !village.great()).min(Comparator.comparingDouble(village -> village.center.distSqr(hold.center))).orElse(capital);
        tag.putBoolean("king", king || from == null);
        if (from != null) tag.putString("from", VillageWelcome.name(level, from.nameKey()));
        var kinds = new ArrayList<String>(java.util.List.of("goods", "goods", "goods"));
        if (hold.has(Kind.SQUARE)) kinds.add("feast");
        if (hold.people + 2 <= hold.rank.most) kinds.add("folk");
        var missing = java.util.Arrays.stream(Kind.values()).filter(kind -> kind != Kind.HALL && kind != Kind.HARBOUR && !hold.has(kind)).toList();
        if (!missing.isEmpty()) kinds.add("build");
        String what = kinds.get(random.nextInt(kinds.size()));
        int rank = hold.rank.ordinal();
        long worth = 250 + rank * 150;
        switch (what) {
            case "goods" -> {
                var goods = GOODS[random.nextInt(GOODS.length)];
                int count = (Integer) goods[1] * (rank + 1) / 2;
                tag.putString("item", BuiltInRegistries.ITEM.getKey((Item) goods[0]).toString());
                tag.putInt("count", count);
                worth += (long) count * (Integer) goods[2] * 3 / 2;
            }
            case "folk" -> tag.putInt("count", hold.people + 2);
            case "build" -> tag.putInt("count", missing.get(random.nextInt(missing.size())).ordinal());
            default -> {}
        }
        tag.putString("what", what);
        tag.putLong("worth", king ? worth * 3 / 2 : worth);
        tag.putLong("until", today + WAITS);
        hold.charge = tag;
        for (var player : Holds.members(level, hold)) {
            player.sendSystemMessage(Component.translatable("hold.medievalrpg.charge.new", from(hold), Component.literal(hold.name).withStyle(ChatFormatting.GOLD), text(hold)).withStyle(ChatFormatting.YELLOW));
            player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 1, 1);
        }
    }

    static Component from(Hold hold) {
        var tag = hold.charge;
        return Component.translatable(tag.getBoolean("king") ? hold.side == rpg.medievalrpg.player.character.Side.EVIL ? "hold.medievalrpg.charge.dark_king" : "hold.medievalrpg.charge.king" : "hold.medievalrpg.charge.village", tag.getString("from"));
    }

    @Nullable
    private static Item item(Hold hold) {
        var id = ResourceLocation.tryParse(hold.charge.getString("item"));
        return id == null || id.getPath().isEmpty() ? null : BuiltInRegistries.ITEM.get(id);
    }

    static Component text(Hold hold) {
        int count = hold.charge.getInt("count");
        return switch (hold.charge.getString("what")) {
            case "goods" -> Component.translatable("hold.medievalrpg.charge.goods", count, item(hold).getDescription());
            case "folk" -> Component.translatable("hold.medievalrpg.charge.folk", count);
            case "build" -> Component.translatable("hold.medievalrpg.charge.build", Component.translatable("hold.medievalrpg.kind." + Kind.byId(count).getSerializedName()));
            case "feast" -> Component.translatable("hold.medievalrpg.charge.feast");
            default -> Component.empty();
        };
    }

    /** Whether what is asked can be given now. */
    static boolean ready(ServerLevel level, Hold hold, ServerPlayer player) {
        int count = hold.charge.getInt("count");
        return switch (hold.charge.getString("what")) {
            case "goods" -> Steward.count(level, hold, stack -> stack.is(item(hold))) + Desk.carried(player, stack -> stack.is(item(hold))) >= count;
            case "folk" -> hold.people >= count;
            case "build" -> hold.has(Kind.byId(count));
            case "feast" -> hold.charge.getBoolean("done");
            default -> false;
        };
    }

    static void did(ServerLevel level, Hold hold, String what) {
        if (hold.charge.getString("what").equals(what)) hold.charge.putBoolean("done", true);
    }

    static String deliver(ServerPlayer player, Hold hold) {
        var level = player.server.overworld();
        if (!asked(hold) || !ready(level, hold, player)) return "charge";
        if (hold.charge.getString("what").equals("goods")) Desk.take(level, player, hold, stack -> stack.is(item(hold)), hold.charge.getInt("count"));
        long worth = hold.charge.getLong("worth");
        var from = from(hold);
        boolean king = hold.charge.getBoolean("king");
        long today = level.getDayTime() / Steward.DAY;
        hold.charge = new CompoundTag();
        hold.charge.putLong("next", today + EVERY);
        hold.copper += worth;
        hold.fame += king ? 5 : 3;
        Medievalrpg.progression().awardXp(player, XP * (1 + hold.rank.ordinal()));
        var royal = RoyalQuests.state(player);
        if (king && royal.approved()) RoyalQuests.change(player, royal.withTrust(royal.trust() + TRUST));
        var text = Component.translatable("hold.medievalrpg.charge.done", from, Steward.money(worth));
        hold.tell(today, text);
        Holds.tell(level, hold, text.copy().withStyle(ChatFormatting.GOLD));
        player.playNotifySound(ModSounds.VICTORY.get(), SoundSource.NEUTRAL, 0.6F, 1.1F);
        Milestones.grant(player, "hold_charge");
        return "";
    }
}
