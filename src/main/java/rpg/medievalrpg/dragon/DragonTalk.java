package rpg.medievalrpg.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.DragonPackets;
import rpg.medievalrpg.player.Milestones;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What can be settled with a dragon without a fight: a tribute that keeps it at home, something it wants brought, a
 * riddle, a lie, and an egg for whoever has earned its respect. Each people of dragons has its own way of speaking.
 */
public final class DragonTalk {
    /** The copper of a tribute, or the gold for those who carry no coins. */
    static final int TRIBUTE = 3_000, INGOTS = 16;
    /** How much goodwill it takes to be trusted with an egg. */
    static final int TRUSTED = 3;
    /** Which of the three answers of each riddle is the right one. */
    static final int[] RIDDLES = {1, 0, 2, 1, 2, 0, 1, 0, 2, 1};
    private static final Map<UUID, Session> OPEN = new HashMap<>();

    private record Wish(Item item, int count) {}

    private record Session(Dragon dragon, List<Runnable> answers) {}

    /** What it says next and what may be answered to it. */
    private static final class Page {
        final Dragon dragon;
        final ServerPlayer player;
        final MutableComponent text;
        final List<Component> answers = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();

        Page(Dragon dragon, ServerPlayer player, String key, Object... with) {
            this.dragon = dragon;
            this.player = player;
            text = line(key, with);
        }

        Page answer(String key, Runnable act, Object... with) {
            answers.add(line("answer." + key, with));
            acts.add(act);
            return this;
        }

        void show() {
            OPEN.put(player.getUUID(), new Session(dragon, acts));
            DragonPackets.send(player, new DragonPackets.Line(dragon.getId(), dragon.kind().ordinal(), dragon.getDisplayName(), text, answers));
        }
    }

    private DragonTalk() {}

    private static MutableComponent line(String key, Object... with) {
        return Component.translatable("dragon.medievalrpg.talk." + key, with);
    }

    private static Wish[] wishes(DragonKind kind) {
        return switch (kind) {
            case FIRE -> new Wish[]{new Wish(Items.BLAZE_ROD, 4), new Wish(Items.COAL_BLOCK, 8), new Wish(Items.MAGMA_CREAM, 6)};
            case ICE -> new Wish[]{new Wish(Items.BLUE_ICE, 4), new Wish(Items.AMETHYST_SHARD, 20), new Wish(Items.SALMON, 24)};
            case VENOM -> new Wish[]{new Wish(Items.FERMENTED_SPIDER_EYE, 5), new Wish(Items.SLIME_BALL, 16), new Wish(Items.RED_MUSHROOM, 24)};
            case STORM -> new Wish[]{new Wish(Items.COPPER_BLOCK, 8), new Wish(Items.PHANTOM_MEMBRANE, 4), new Wish(Items.LIGHTNING_ROD, 8)};
        };
    }

    // ---- the first words

    static void greet(Dragon dragon, ServerPlayer player) {
        var lair = Lairs.of(dragon);
        if (lair == null) return;
        var memory = lair.of(player);
        long now = dragon.level().getGameTime();
        String how = memory.slayer ? "slayer" : memory.fought ? "grudge" : memory.goodwill >= TRUSTED ? "friend" : memory.truce > now ? "truce" : memory.goodwill > 0 ? "known" : "first";
        Milestones.grant(player, "talk_dragon");
        menu(new Page(dragon, player, "greet." + how + "." + dragon.kind().getSerializedName(), player.getDisplayName(), lair.name, lair.before)).show();
    }

    private static Page menu(Page page) {
        var dragon = page.dragon;
        var player = page.player;
        var lair = Lairs.of(dragon);
        if (lair == null) return page;
        var memory = lair.of(player);
        long now = dragon.level().getGameTime();
        if (memory.goodwill >= TRUSTED && !memory.egg) page.answer("egg", () -> egg(dragon, player));
        if (memory.errand >= 0) {
            var wish = wish(dragon, memory);
            page.answer("bring", () -> bring(dragon, player), wish.count, wish.item.getDescription());
        } else page.answer("errand", () -> errand(dragon, player));
        if (memory.riddle < now / Lairs.DAY) page.answer("riddle", () -> riddle(dragon, player));
        if (memory.truce <= now) page.answer("tribute", () -> tribute(dragon, player));
        page.answer("lie", () -> lie(dragon, player), Math.round(charm(player) * 100));
        page.answer("who", () -> menu(new Page(dragon, player, "who." + dragon.kind().getSerializedName(), player.getDisplayName(), lair.name)).show());
        page.answer("challenge", () -> dragon.anger(player));
        page.answer("bye", () -> {
            end(player);
            dragon.sleep();
        });
        return page;
    }

    private static void go(Dragon dragon, ServerPlayer player, String key, Object... with) {
        menu(new Page(dragon, player, key, with)).show();
    }

    private static Lairs.Memory memory(Dragon dragon, ServerPlayer player) {
        Lairs.get(player.serverLevel()).setDirty();
        var lair = Lairs.of(dragon);
        return lair == null ? new Lairs.Memory() : lair.of(player);
    }

    /** It thinks better of {@code player}. */
    private static void please(Dragon dragon, ServerPlayer player) {
        var memory = memory(dragon, player);
        memory.goodwill++;
        memory.fought = false;
        dragon.playSound(SoundEvents.ENDER_DRAGON_AMBIENT, 1.5F, 1.2F);
        Raids.gift(player, "gifts/dragon");
        if (memory.goodwill == TRUSTED) player.displayClientMessage(Component.translatable("dragon.medievalrpg.trusted", dragon.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
    }

    // ---- what can be asked

    private static void tribute(Dragon dragon, ServerPlayer player) {
        var page = new Page(dragon, player, "tribute");
        page.answer("pay_coins", () -> {
            if (Wallet.pay(player, TRIBUTE, List.of())) paid(dragon, player);
            else go(dragon, player, "poor");
        }, TRIBUTE / 100);
        page.answer("pay_gold", () -> {
            if (take(player, Items.GOLD_INGOT, INGOTS)) paid(dragon, player);
            else go(dragon, player, "poor");
        }, INGOTS);
        page.answer("back", () -> go(dragon, player, "again." + dragon.kind().getSerializedName()));
        page.show();
    }

    private static void paid(Dragon dragon, ServerPlayer player) {
        var memory = memory(dragon, player);
        memory.truce = dragon.level().getGameTime() + Lairs.TRUCE;
        memory.fought = false;
        dragon.playSound(SoundEvents.ARMOR_EQUIP_GOLD.value(), 2, 0.7F);
        go(dragon, player, "paid", Lairs.TRUCE / Lairs.DAY);
    }

    private static Wish wish(Dragon dragon, Lairs.Memory memory) {
        var wishes = wishes(dragon.kind());
        return wishes[Math.floorMod(memory.errand, wishes.length)];
    }

    private static void errand(Dragon dragon, ServerPlayer player) {
        var memory = memory(dragon, player);
        memory.errand = dragon.getRandom().nextInt(wishes(dragon.kind()).length);
        var wish = wish(dragon, memory);
        go(dragon, player, "errand." + dragon.kind().getSerializedName(), wish.count, wish.item.getDescription());
    }

    private static void bring(Dragon dragon, ServerPlayer player) {
        var memory = memory(dragon, player);
        var wish = wish(dragon, memory);
        if (!take(player, wish.item, wish.count)) {
            go(dragon, player, "missing", wish.count, wish.item.getDescription());
            return;
        }
        memory.errand = -1;
        please(dragon, player);
        go(dragon, player, "brought." + dragon.kind().getSerializedName());
    }

    private static boolean take(ServerPlayer player, Item item, int count) {
        var inventory = player.getInventory();
        if (inventory.countItem(item) < count) return false;
        inventory.clearOrCountMatchingItems(stack -> stack.is(item), count, player.inventoryMenu.getCraftSlots());
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    private static void riddle(Dragon dragon, ServerPlayer player) {
        long day = dragon.level().getGameTime() / Lairs.DAY;
        int which = dragon.getRandom().nextInt(RIDDLES.length);
        var page = new Page(dragon, player, "riddle." + which);
        // Whoever walks away does not get another one the same day.
        memory(dragon, player).riddle = day;
        for (int i = 0; i < 3; i++) {
            boolean right = i == RIDDLES[which];
            page.answer("riddle." + which + "." + i, () -> {
                if (right) please(dragon, player);
                go(dragon, player, right ? "right" : "wrong");
            });
        }
        page.show();
    }

    /** How likely it is that it believes {@code player}, from 0 to 1. */
    static double charm(ServerPlayer player) {
        var progression = Medievalrpg.progression();
        double charisma = progression == null ? 0 : progression.stats(player).tradeBonus();
        return Math.clamp(0.3 + charisma * 1.3, 0.1, 0.9);
    }

    private static void lie(Dragon dragon, ServerPlayer player) {
        var memory = memory(dragon, player);
        if (dragon.getRandom().nextDouble() < charm(player)) {
            // When it comes back and finds nothing of what it was told, it does not forget who told it.
            memory.fury = dragon.level().getGameTime() + Lairs.FURY;
            memory.goodwill = 0;
            memory.truce = 0;
            say(player, dragon, "fooled." + dragon.kind().getSerializedName());
            end(player);
            player.displayClientMessage(Component.translatable("dragon.medievalrpg.gone", dragon.getDisplayName(), 2).withStyle(ChatFormatting.GOLD), false);
            Milestones.grant(player, "fool_dragon");
            Lairs.leave(dragon, 2_400);
            return;
        }
        say(player, dragon, "caught." + dragon.kind().getSerializedName());
        dragon.anger(player);
    }

    private static void egg(Dragon dragon, ServerPlayer player) {
        memory(dragon, player).egg = true;
        ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Dragons.egg(dragon.kind())));
        go(dragon, player, "egg");
    }

    // ---- the thread of it

    /** Said aloud, for what goes on without a screen. */
    private static void say(ServerPlayer player, Dragon dragon, String key) {
        player.displayClientMessage(Component.translatable("dragon.medievalrpg.says", dragon.getDisplayName(), line(key)), false);
    }

    private static void end(ServerPlayer player) {
        OPEN.remove(player.getUUID());
        DragonPackets.send(player, new DragonPackets.Line(0, 0, Component.empty(), Component.empty(), List.of()));
    }

    static void close(ServerPlayer player) {
        if (OPEN.containsKey(player.getUUID())) end(player);
    }

    public static void pick(ServerPlayer player, int option) {
        var session = OPEN.remove(player.getUUID());
        if (session == null) return;
        var dragon = session.dragon;
        if (!dragon.isAlive() || dragon.isRemoved() || dragon.state() != Dragon.State.AWAKE || dragon.level() != player.level() || dragon.distanceToSqr(player) > 24 * 24 || !player.isAlive()) {
            end(player);
            return;
        }
        dragon.attend(player);
        if (option >= 0 && option < session.answers.size()) session.answers.get(option).run();
    }

    /** How many answers {@code player} has before them. */
    static int answers(ServerPlayer player) {
        var session = OPEN.get(player.getUUID());
        return session == null ? 0 : session.answers.size();
    }

    static void forget(@Nullable UUID player) {
        if (player == null) OPEN.clear();
        else OPEN.remove(player);
    }
}
