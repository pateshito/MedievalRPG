package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.networking.PouchPackets;

final class PouchScreen extends Screen {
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
        int x = width / 2;
        int y = height / 2;
        String previous = amount == null ? "1" : amount.getValue();
        amount = addRenderableWidget(new EditBox(font, x + 57, y - 1, 44, 20, Component.translatable(KEY + "amount")));
        amount.setMaxLength(2);
        amount.setFilter(value -> value.matches("[0-9]{0,2}"));
        amount.setValue(previous);
        addRenderableWidget(Button.builder(coinName(), button -> {
            denomination = (denomination + 1) % COINS.length;
            button.setMessage(coinName());
        }).bounds(x - 101, y - 1, 140, 20).build());
        withdraw = addRenderableWidget(Button.builder(Component.translatable(KEY + "withdraw_button"), button -> request())
                .bounds(x - 101, y + 27, 110, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(x + 21, y + 27, 80, 20).build());
        setInitialFocus(amount);
        tick();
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
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int x = width / 2;
        int y = height / 2;
        graphics.fill(0, 0, width, height, 0xA81B120C);
        graphics.fill(x - 112, y - 61, x + 112, y + 56, 0xFFD3A35D);
        graphics.fill(x - 110, y - 59, x + 110, y + 54, 0xFFE9D0A4);
        graphics.fill(x - 110, y - 59, x + 110, y - 35, 0xFF61352A);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = width / 2;
        int y = height / 2;
        graphics.drawCenteredString(font, title, x, y - 51, 0xFFF8E6C5);
        long balance = snapshot.balance();
        var total = Component.translatable(KEY + "balance", Currency.GOLD.units(balance),
                Currency.SILVER.units(balance % Currency.GOLD.copperValue()), balance % Currency.SILVER.copperValue());
        graphics.drawString(font, total, x - 101, y - 28, 0xFF37251D, false);
        graphics.drawString(font, Component.translatable(KEY + "amount"), x + 57, y - 12, 0xFF37251D, false);
    }
}
