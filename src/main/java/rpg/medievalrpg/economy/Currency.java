package rpg.medievalrpg.economy;

public enum Currency {
    GOLD("gold", 10_000), SILVER("silver", 100), COPPER("copper", 1);

    public static final long MAX_BALANCE = 1_000_000_000L;
    private final String id;
    private final int copperValue;

    Currency(String id, int copperValue) {
        this.id = id;
        this.copperValue = copperValue;
    }

    public String id() {
        return id;
    }

    public static Currency fromId(String id) {
        return switch (id) {
            case "gold" -> GOLD;
            case "silver" -> SILVER;
            case "copper" -> COPPER;
            default -> null;
        };
    }

    public boolean canWithdraw(long balance, int amount) {
        return amount > 0 && amount <= 64 && balance >= (long) amount * copperValue && balance <= MAX_BALANCE;
    }

    public int copperValue() {
        return copperValue;
    }

    public long units(long balance) {
        return balance / copperValue;
    }

    public int acceptedCount(long balance, int requested) {
        if (balance < 0 || balance > MAX_BALANCE || requested <= 0) {
            return 0;
        }
        return (int) Math.min(requested, (MAX_BALANCE - balance) / copperValue);
    }
}
