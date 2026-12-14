package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.networking.PouchPackets;

final class PouchScreen extends MedievalScreen {
    private static final String KEY = "pouch.medievalrpg.";
    private static final Currency[] COINS = Currency.values();
    private PouchPackets.Snapshot snapshot;
    private int denomination;
    private EditBox amount;
    private Button withdraw;
    private boolean waiting;

    PouchScreen(PouchPackets.Snapshot snapshot) {
        super(Component.translatable("item.medievalrpg.coin_pouch"));
        this.snapshot = snapshot;
    }

    void update(PouchPackets.Snapshot updated) {
        if (!updated.available()) {
            onClose();
            return;
        }
        snapshot = updated;
        waiting = false;
    }

    @Override
    protected void init() {
        layout(236, 128);
        String previous = amount == null ? "1" : amount.getValue();
        int fieldX = left + panelWidth - 64;
        amount = addRenderableWidget(new MedievalEditBox(font, fieldX, top + 62, 52, 20, Component.translatable(KEY + "amount")));
        amount.setMaxLength(2);
        amount.setFilter(value -> value.matches("[0-9]{0,2}"));
        amount.setValue(previous);
        button(Component.literal("‹"), button -> cycle(-1), left + 12, top + 62, 16, 20);
        button(coinName(), button -> cycle(1), left + 30, top + 62, fieldX - left - 56, 20);
        button(Component.literal("›"), button -> cycle(1), fieldX - 24, top + 62, 16, 20);
        withdraw = button(Component.translatable(KEY + "withdraw_button"), button -> request(),
                left + 12, top + panelHeight - 32, 110, 20);
        button(Component.translatable("gui.done"), button -> onClose(), left + panelWidth - 92, top + panelHeight - 32, 80, 20);
        setInitialFocus(amount);
        tick();
    }

    private void cycle(int delta) {
        denomination = (denomination + delta + COINS.length) % COINS.length;
        rebuildWidgets();
    }

    private Component coinName() {
        return Component.translatable("item.medievalrpg." + COINS[denomination].id() + "_coin");
    }

    private int count() {
        return amount.getValue().isEmpty() ? 0 : Integer.parseInt(amount.getValue());
    }

    private void request() {
        var currency = COINS[denomination];
        if (!waiting && currency.canWithdraw(snapshot.balance(), count())) {
            waiting = true;
            PacketDistributor.sendToServer(new PouchPackets.Withdraw(snapshot.token(), currency.id(), count()));
        }
    }

    @Override
    public void tick() {
        withdraw.active = !waiting && COINS[denomination].canWithdraw(snapshot.balance(), count());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + 12, top + 17, panelWidth - 24, 24);
        MedievalGui.divider(graphics, left + 12, top + 45, panelWidth - 24);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        long balance = snapshot.balance();
        int x = left + 18;
        for (var coin : new Currency[] {Currency.GOLD, Currency.SILVER, Currency.COPPER}) {
            long units = switch (coin) {
                case GOLD -> Currency.GOLD.units(balance);
                case SILVER -> Currency.SILVER.units(balance % Currency.GOLD.copperValue());
                default -> balance % Currency.SILVER.copperValue();
            };
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("medievalrpg", coin.id() + "_coin"));
            graphics.renderItem(new net.minecraft.world.item.ItemStack(item), x, top + 21);
            graphics.drawString(font, Long.toString(units), x + 19, top + 25, MedievalGui.INK, false);
            x += (panelWidth - 36) / 3;
        }
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "amount"), left + panelWidth - 64, top + 52,
                MedievalGui.INK_SOFT);
    }
}
