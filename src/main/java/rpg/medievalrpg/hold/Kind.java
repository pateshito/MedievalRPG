package rpg.medievalrpg.hold;

import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.sea.SeaThings;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What a building of a player's village is. It is known by its station, the block somebody works at, and by what is
 * around it: the walls, the size and the looks are up to who builds it.
 */
public enum Kind implements StringRepresentable {
    HALL("", () -> HoldThings.TABLE.get(), 0, false),
    /** Has no station: any room with a bed. */
    HOUSE("", () -> null, 0, false),
    /** Has no station of its own either: a room full of barrels, which are the village's; the chests of a player are not. */
    STORE("storehouse", () -> Blocks.BARREL, 1, false, need("barrels", 4, state -> state.is(Tags.Blocks.BARRELS))),
    FARM("farm", () -> Blocks.COMPOSTER, 1, true, need("field", 12, state -> state.is(Blocks.FARMLAND))),
    SMITHY("smithy", () -> Blocks.SMITHING_TABLE, 1, false, need("furnace", 1, state -> state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE))),
    INN("inn", () -> Blocks.SMOKER, 1, false, need("beds", 2, state -> state.is(BlockTags.BEDS)), need("barrels", 1, state -> state.is(Tags.Blocks.BARRELS))),
    MARKET("market", () -> Blocks.LOOM, 1, false, need("barrels", 1, state -> state.is(Tags.Blocks.BARRELS))),
    BARRACKS("barracks", () -> Blocks.GRINDSTONE, 2, false, need("beds", 1, state -> state.is(BlockTags.BEDS))),
    LUMBER("lumber", () -> Blocks.FLETCHING_TABLE, 1, false, need("logs", 4, state -> state.is(BlockTags.LOGS))),
    MINE("mine", () -> Blocks.STONECUTTER, 1, false, need("furnace", 1, state -> state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE))),
    SCHOOL("instructor", () -> Blocks.LECTERN, 1, false, need("books", 6, state -> state.is(Blocks.BOOKSHELF) || state.is(Blocks.CHISELED_BOOKSHELF))),
    HEALER("healer", () -> Blocks.BREWING_STAND, 1, false, need("pots", 2, state -> state.is(BlockTags.FLOWER_POTS))),
    STABLE("stable", () -> Blocks.CAULDRON, 1, true, need("hay", 2, state -> state.is(Blocks.HAY_BLOCK)), need("gate", 1, state -> state.getBlock() instanceof FenceGateBlock)),
    BUILDER("builder", () -> Blocks.CARTOGRAPHY_TABLE, 1, false, need("bench", 1, state -> state.is(Blocks.CRAFTING_TABLE))),
    HARBOUR("harbour", () -> SeaThings.WHEEL.get(), 1, true, need("water", 40, state -> state.is(Blocks.WATER))),
    SQUARE("", () -> Blocks.BELL, 0, true, need("lights", 3, state -> state.getBlock() instanceof LanternBlock || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(BlockTags.CANDLES)));

    /** Something there has to be {@code count} of in the building, or around its station when it is out of doors. */
    public record Need(String key, int count, Predicate<BlockState> what) {}

    /** How far around a station out of doors its things are looked for, and how far up and down. */
    static final int REACH = 11, HIGH = 4;

    /** The role of who works here, as the villagers know it; empty if nobody does. */
    public final String role;
    private final Supplier<Block> station;
    /** How many work at each station. */
    public final int hands;
    /** Whether it needs neither a roof nor a door. */
    public final boolean open;
    public final List<Need> needs;

    Kind(String role, Supplier<Block> station, int hands, boolean open, Need... needs) {
        this.role = role;
        this.station = station;
        this.hands = hands;
        this.open = open;
        this.needs = List.of(needs);
    }

    private static Need need(String key, int count, Predicate<BlockState> what) {
        return new Need(key, count, what);
    }

    /** The block it is known by, or null for a house. */
    @Nullable
    public Block station() {
        return station.get();
    }

    /** Whether the block it is known by is common enough elsewhere to say nothing when the rest is missing. */
    boolean shy() {
        return this == STORE || this == STABLE;
    }

    @Nullable
    static Kind of(BlockState state) {
        if (state.isAir()) return null;
        // One full of water is still a trough.
        if (state.is(BlockTags.CAULDRONS)) return STABLE;
        for (var kind : VALUES) if (kind != STORE && kind.station() == state.getBlock()) return kind;
        return null;
    }

    /** Whether {@code state} is what a building is known by, or a bed: what no fire should take. */
    public static boolean marks(BlockState state) {
        return of(state) != null || state.is(BlockTags.BEDS);
    }

    private static final Kind[] VALUES = values();

    @Nullable
    static Kind byRole(String role) {
        for (var kind : VALUES) if (!role.isEmpty() && kind.role.equals(role)) return kind;
        return null;
    }

    public static Kind byId(int id) {
        return VALUES[Math.floorMod(id, VALUES.length)];
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
