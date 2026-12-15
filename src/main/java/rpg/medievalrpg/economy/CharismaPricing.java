package rpg.medievalrpg.economy;

/**
 * Prices adjusted by the player's Charisma trade bonus (DISEÑO_PROGRESION.md, section 1). A positive bonus lowers what
 * the player pays and raises what the player is paid; a negative bonus does the opposite. Selling to a resident never
 * pays more than that resident charges for the same item, so buying and reselling can never make money.
 */
public final class CharismaPricing {
    private CharismaPricing() {}

    /** Price the player pays for one unit the resident sells at {@code base}. */
    public static long purchase(long base, double bonus) {
        return Math.max(1, Math.min(Currency.MAX_BALANCE, Math.round(base * (1 - bonus))));
    }

    /**
     * Price the player receives for one unit the resident buys at {@code base}. {@code residentSale} is the resident's
     * own sale price for the same item, or a negative number if it does not sell it.
     */
    public static long sale(long base, double bonus, long residentSale) {
        long price = Math.max(1, Math.min(Currency.MAX_BALANCE, Math.round(base * (1 + bonus))));
        return residentSale < 0 ? price : Math.min(price, purchase(residentSale, bonus));
    }
}
