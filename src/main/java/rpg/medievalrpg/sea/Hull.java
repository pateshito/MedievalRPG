package rpg.medievalrpg.sea;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** What a ship is besides where it is: its kind, its name, how it has been improved, how it holds up and what it carries. */
public final class Hull {
    /** How many times each thing can be improved. */
    public static final int BEST = 3;
    public static final int PLANKING = 0, CANVAS = 1, BATTERY = 2;

    public final UUID id;
    /** Whose it is; nobody's if it is a pirate's. */
    @Nullable public final UUID owner;
    public final ShipKind kind;
    public String name = "";
    public final int[] better = new int[3];
    public DyeColor cloth = DyeColor.WHITE;
    public float health;
    /** Which of its bodies is the good one. */
    int body;
    public boolean sunk, out;
    /** Where it was last seen. */
    public net.minecraft.core.BlockPos last = net.minecraft.core.BlockPos.ZERO;
    public final SimpleContainer hold;
    Runnable changed = () -> {};

    public Hull(UUID id, @Nullable UUID owner, ShipKind kind) {
        this.id = id;
        this.owner = owner;
        this.kind = kind;
        hold = new SimpleContainer(kind.hold) {
            @Override
            public void setChanged() {
                super.setChanged();
                changed.run();
            }
        };
        health = most();
    }

    public float most() {
        return kind.health * (1 + 0.3F * better[PLANKING]);
    }

    /** Blocks in a tick with all the sails out. */
    public float speed() {
        return kind.speed * (1 + 0.14F * better[CANVAS]);
    }

    public int guns() {
        return kind.guns(better[BATTERY]);
    }

    /** What it costs to improve {@code what} once more. */
    public long price(int what) {
        return kind.price / 5L * (better[what] + 1);
    }

    /** What it costs to mend: all of it if it lies on the bottom, and never more than a third of what it cost. */
    public long repair() {
        if (sunk) return kind.price / 4;
        return (long) Math.ceil(kind.price / 6.0 * (1 - health / most()));
    }

    CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putUUID("id", id);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putString("kind", kind.getSerializedName());
        tag.putString("name", name);
        tag.putIntArray("better", better.clone());
        tag.putInt("cloth", cloth.getId());
        tag.putFloat("health", health);
        tag.putInt("body", body);
        tag.putBoolean("sunk", sunk);
        tag.putBoolean("out", out);
        tag.putLong("last", last.asLong());
        var items = NonNullList.withSize(hold.getContainerSize(), ItemStack.EMPTY);
        for (int k = 0; k < items.size(); k++) items.set(k, hold.getItem(k));
        ContainerHelper.saveAllItems(tag, items, registries);
        return tag;
    }

    static Hull load(CompoundTag tag, HolderLookup.Provider registries) {
        var kind = ShipKind.SLOOP;
        for (var one : ShipKind.values()) if (one.getSerializedName().equals(tag.getString("kind"))) kind = one;
        var hull = new Hull(tag.getUUID("id"), tag.hasUUID("owner") ? tag.getUUID("owner") : null, kind);
        hull.name = tag.getString("name");
        var better = tag.getIntArray("better");
        for (int k = 0; k < Math.min(3, better.length); k++) hull.better[k] = Math.clamp(better[k], 0, BEST);
        hull.cloth = DyeColor.byId(tag.getInt("cloth"));
        hull.health = tag.getFloat("health");
        hull.body = tag.getInt("body");
        hull.sunk = tag.getBoolean("sunk");
        hull.out = tag.getBoolean("out");
        hull.last = net.minecraft.core.BlockPos.of(tag.getLong("last"));
        var items = NonNullList.withSize(hull.hold.getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int k = 0; k < items.size(); k++) hull.hold.setItem(k, items.get(k));
        return hull;
    }
}
