package rpg.medievalrpg.item;

import net.minecraft.world.item.Item;
import rpg.medievalrpg.economy.Currency;

public final class MedievalCoinItem extends Item {
    private final Currency currency;

    public MedievalCoinItem(Properties properties, Currency currency) {
        super(properties);
        this.currency = currency;
    }

    public Currency currency() {
        return currency;
    }
}
