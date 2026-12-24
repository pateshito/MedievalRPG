package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.FestivalPackets;
import rpg.medievalrpg.npc.Festival;
import rpg.medievalrpg.npc.FestivalGames;
import rpg.medievalrpg.npc.FestivalGoods;

import java.util.List;

/** The board of a village feast: its games with one's mark and the best of the day, the tokens one has and the way to the goods. */
final class FestivalScreen extends MedievalScreen {
    private static final String KEY = "festival.medievalrpg.";
    private static final int ROW = 42;
    private static final List<ItemStack> ICONS = List.of(new ItemStack(Items.TARGET), new ItemStack(Items.LEATHER_BOOTS), new ItemStack(Items.IRON_SWORD));
    private final FestivalPackets.Board board;
    private int age;

    FestivalScreen(FestivalPackets.Board board) {
        super(Festival.Custom.values()[Math.floorMod(board.custom(), Festival.Custom.values().length)].title());
        this.board = board;
    }

    @Override
    protected void init() {
        layout(320, 48 + ROW * board.games().size() + 42);
        for (int k = 0; k < board.games().size(); k++) {
            int what = k;
            button(Component.translatable(KEY + "play"), button -> choose(what), left + panelWidth - 76, row(k) + 10, 60, 20);
        }
        int y = top + panelHeight - 34;
        button(Component.translatable(KEY + "goods"), button -> choose(FestivalPackets.GOODS), left + 16, y, 120, 20);
        button(Component.translatable("gui.done"), button -> onClose(), left + panelWidth - 76, y, 60, 20);
    }

    private int row(int number) {
        return top + 40 + number * ROW;
    }

    private void choose(int what) {
        onClose();
        PacketDistributor.sendToServer(new FestivalPackets.Choice(board.stall(), what));
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        for (int k = 0; k < board.games().size(); k++) MedievalGui.inset(graphics, left + 10, row(k), panelWidth - 20, ROW - 3);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int seconds = Math.max(0, board.seconds() - age / 20);
        graphics.drawString(font, Component.translatable(KEY + "closes", board.village(), "%d:%02d".formatted(seconds / 60, seconds % 60)), left + 16, top + 24, MedievalGui.INK_SOFT, false);
        var tokens = Component.literal(String.valueOf(board.tokens()));
        graphics.renderItem(new ItemStack(FestivalGoods.token()), left + panelWidth - 32, top + 19);
        graphics.drawString(font, tokens, left + panelWidth - 35 - font.width(tokens), top + 24, MedievalGui.INK, false);
        var kinds = FestivalGames.Kind.values();
        for (int k = 0; k < Math.min(kinds.length, board.games().size()); k++) {
            var game = board.games().get(k);
            int x = left + 38, y = row(k) + 6, wide = panelWidth - 122;
            graphics.renderItem(ICONS.get(k), left + 16, y + 6);
            boolean loved = game.prize() > FestivalGames.prize(false);
            var name = Component.translatable(KEY + "game." + kinds[k].key());
            graphics.drawString(font, name, x, y, loved ? MedievalGui.CRIMSON : MedievalGui.INK, false);
            if (loved) graphics.drawString(font, Component.translatable(KEY + "loved"), x + font.width(name) + 5, y, MedievalGui.INK_SOFT, false);
            graphics.drawString(font, clip(Component.translatable(KEY + "yours", FestivalGames.show(kinds[k], game.mark()), game.paid(), game.prize()), wide), x, y + 11, MedievalGui.INK_SOFT, false);
            graphics.drawString(font, clip(game.best() == 0 ? Component.translatable(KEY + "nobody") : Component.translatable(KEY + "best", FestivalGames.show(kinds[k], game.best()), game.holder()), wide),
                    x, y + 21, MedievalGui.INK_SOFT, false);
            if (mouseX >= left + 10 && mouseX < left + panelWidth - 80 && mouseY >= row(k) && mouseY < row(k) + ROW - 3) {
                graphics.renderTooltip(font, font.split(Component.translatable(KEY + "game." + kinds[k].key() + ".hint"), 220), mouseX, mouseY);
            }
        }
    }

    private String clip(Component text, int wide) {
        return font.plainSubstrByWidth(text.getString(), wide);
    }

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void setup(FMLClientSetupEvent event) {
            FestivalPackets.setHandler(board -> {
                var game = Minecraft.getInstance();
                if (game.player != null) game.setScreen(new FestivalScreen(board));
            });
        }
    }
}
