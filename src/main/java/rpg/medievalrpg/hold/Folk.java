package rpg.medievalrpg.hold;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/** What the village of a player knows of one of its neighbours, beyond what any village knows of its own. */
public final class Folk {
    /** The most somebody can know of their trade. */
    public static final int MASTER = 3;

    public final UUID id;
    /** The trade they are good at, whatever they do: a role, or empty. */
    public String calling = "";
    /** From 1 to {@link #MASTER}. */
    public int skill = 1;
    /** Told to rest: they take no post by themselves. */
    public boolean idle;
    /** When they are well again; 0 if nothing is wrong. */
    public long wounded;
    /** How content they are, from 0 to 100, as last worked out. */
    public int mood = 50;

    Folk(UUID id) {
        this.id = id;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("calling", calling);
        tag.putInt("skill", skill);
        tag.putBoolean("idle", idle);
        tag.putLong("wounded", wounded);
        tag.putInt("mood", mood);
        return tag;
    }

    static Folk load(CompoundTag tag) {
        var one = new Folk(tag.getUUID("id"));
        one.calling = tag.getString("calling");
        one.skill = Math.clamp(tag.getInt("skill"), 1, MASTER);
        one.idle = tag.getBoolean("idle");
        one.wounded = tag.getLong("wounded");
        one.mood = tag.getInt("mood");
        return one;
    }
}
