package rpg.medievalrpg.sea;

import net.minecraft.util.StringRepresentable;

/** The ships that are built in the ports, from the smallest to the largest. */
public enum ShipKind implements StringRepresentable {
    SLOOP("sloop", 120, 0.36F, 1.7F, 2, 27, 40_000, 5), CARAVEL("caravel", 220, 0.40F, 1.25F, 3, 36, 150_000, 8), GALLEON("galleon", 380, 0.37F, 0.9F, 4, 54, 420_000, 12);

    private final String id;
    /** What it holds together, how many blocks it does in a tick at full sail and how many degrees it turns. */
    public final float health, speed, turn;
    /** Cannons on each side with nothing improved, places of its hold, what it costs and how many pirates sail one. */
    public final int guns, hold, price, crew;

    ShipKind(String id, float health, float speed, float turn, int guns, int hold, int price, int crew) {
        this.id = id;
        this.health = health;
        this.speed = speed;
        this.turn = turn;
        this.guns = guns;
        this.hold = hold;
        this.price = price;
        this.crew = crew;
    }

    /** Cannons on each side once its battery has been improved {@code level} times. */
    public int guns(int level) {
        return guns + level * (this == GALLEON ? 2 : 1);
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public static ShipKind byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }
}
