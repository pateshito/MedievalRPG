package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.Faction.Role;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The city inside the great fortress. Whoever lives in it, everything is of the same make as its walls: black stone, dark
 * roofs, bone, red glass and fire. What stands where changes with the seed: each quarter gets a trade, with a great
 * building of its own, and fills up with halls, towers and small things wherever they fit.
 */
final class DarkCity {
    /** How a tower ends. */
    enum Crown { HORNS, SPIRE, TEETH }

    /** What a quarter is for. A fortress has four of the six. */
    enum Trade { GARRISON, FOUNDRY, TEMPLE, GRAVES, TOWERS, PIT }

    /** What a hall is for inside. In a shop and in a home there are people who belong to no garrison. */
    private enum Use { BUNKS, MESS, STORE, TOMBS, SHOP, HOME }

    /** The trades of the people of the capital, two for each quarter. */
    static final List<String> SHOPS = List.of("guild", "smithy", "market", "inn", "storehouse", "town_hall", "smithy", "market");

    /** The ring of land between the two walls where one can build, leaving a street along each. */
    private static final double FROM = 51, TO = 90;
    /** From the middle of an avenue to the first house. */
    private static final int AVENUE = 9;

    private record Lot(int x0, int z0, int x1, int z1) {}

    final Blueprint b;
    final Buildings works;
    final RandomSource random;
    final Brush stone, roof, trim, bone;
    final Block roofStairs, glass;
    /** Who holds each quarter, and what for: south-east, south-west, north-west and north-east. */
    final Faction[] factions;
    private final Trade[] trades;
    private final List<Lot> lots = new ArrayList<>();
    private int quarter;
    /** The trade of the shop or home that is being drawn. */
    private String shop;

    DarkCity(Blueprint b, Buildings works, RandomSource random) {
        this.b = b;
        this.works = works;
        this.random = random;
        stone = switch (random.nextInt(3)) {
            case 0 -> works.darkStone;
            case 1 -> b.mix(Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.BLACKSTONE);
            default -> b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.BASALT);
        };
        int tiles = random.nextInt(3);
        roof = tiles == 0 ? b.mix(Blocks.RED_NETHER_BRICKS, Blocks.NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS)
                : tiles == 1 ? b.mix(Blocks.NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS, Blocks.RED_NETHER_BRICKS)
                : b.mix(Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE);
        roofStairs = tiles == 0 ? Blocks.RED_NETHER_BRICK_STAIRS : tiles == 1 ? Blocks.NETHER_BRICK_STAIRS : Blocks.DEEPSLATE_TILE_STAIRS;
        glass = random.nextInt(3) == 0 ? Blocks.ORANGE_STAINED_GLASS : Blocks.RED_STAINED_GLASS;
        trim = Blueprint.of(Blocks.POLISHED_BLACKSTONE);
        bone = works.bone;
        factions = shuffled(Faction.values());
        trades = shuffled(Trade.values());
    }

    private <T> T[] shuffled(T[] all) {
        var list = new ArrayList<>(List.of(all));
        for (int k = list.size() - 1; k > 0; k--) Collections.swap(list, k, random.nextInt(k + 1));
        return list.toArray(all.clone());
    }

    <T extends Enum<T>> T any(T[] of) {
        return of[random.nextInt(of.length)];
    }

    private int between(int least, int most) {
        return least + random.nextInt(most - least + 1);
    }

    /** Whose quarter a place is in. */
    Faction owner(double x, double z) {
        return factions[z >= 0 ? x >= 0 ? 0 : 1 : x < 0 ? 2 : 3];
    }

    /** Whoever of a quarter can use a bow. */
    Faction archer(double x, double z) {
        var owner = owner(x, z);
        return owner.archers() ? owner : Faction.ORC;
    }

    /** Inside a house there is no room for a troll: its servants live there. */
    private Faction indoors() {
        return factions[quarter] == Faction.TROLL ? Faction.GOBLIN : factions[quarter];
    }

    private Faction own() {
        return factions[quarter];
    }

    // ---- the quarters

    void build() {
        for (quarter = 0; quarter < 4; quarter++) district();
    }

    private void district() {
        var trade = trades[quarter];
        landmark(trade);
        for (int k = 0; k < 2; k++) settle(SHOPS.get(quarter * 2 + k), Use.SHOP, between(5, 7), between(4, 5));
        for (int k = 0; k < 3; k++) settle("home", Use.HOME, between(3, 5), between(3, 4));
        // Something to find in every quarter, more of what its trade is about.
        var loot = new ArrayList<>(List.of("armory", "barracks", "pantry", "smithy", "shaman"));
        loot.add(switch (trade) {
            case GARRISON, PIT -> "armory";
            case FOUNDRY -> "smithy";
            case TEMPLE, GRAVES, TOWERS -> "shaman";
        });
        for (int k = loot.size() - 1; k > 0; k--) Collections.swap(loot, k, random.nextInt(k + 1));
        int towers = trade == Trade.TOWERS ? 4 : trade == Trade.TEMPLE ? 2 : 1;
        for (int k = 0; k < towers; k++) {
            int radius = between(4, 6);
            var door = side();
            var at = place(radius + 2, radius + 2, 3, 80);
            if (at != null) tower(at[0], at[1], radius, 7 * between(2, 4) + between(6, 10), door, loot.isEmpty() ? null : loot.removeLast(), indoors(), k == 0 ? Role.SHAMAN : Role.SOLDIER, any(Crown.values()));
        }
        int halls = trade == Trade.GARRISON ? 6 : trade == Trade.TOWERS ? 3 : 4;
        for (int k = 0; k < halls; k++) {
            boolean turned = random.nextBoolean();
            int length = between(6, 10), width = between(4, 6), hx = turned ? width : length, hz = turned ? length : width;
            var at = place(hx + 2, hz + 2, 3, 200);
            if (at == null) continue;
            var use = trade == Trade.GARRISON ? Use.BUNKS : trade == Trade.GRAVES ? Use.TOMBS : Use.values()[k % 3];
            hall(at[0], at[1], hx, hz, random.nextInt(3) == 0 ? 2 : 1, side(), use, loot.isEmpty() ? null : loot.removeLast(), k % 2 == 0 ? Role.SOLDIER : null);
        }
        int hovels = trade == Trade.GRAVES ? 8 : 5;
        for (int k = 0; k < hovels; k++) {
            int hx = between(3, 4), hz = between(3, 4);
            var at = place(hx + 2, hz + 2, 3, 200);
            if (at == null) continue;
            String left = !loot.isEmpty() ? loot.removeLast() : k % 3 == 0 ? "pantry" : null;
            hall(at[0], at[1], hx, hz, random.nextInt(4) == 0 ? 2 : 1, side(), trade == Trade.GRAVES ? Use.TOMBS : random.nextBoolean() ? Use.BUNKS : Use.STORE, left, k == 0 ? Role.ARCHER : null);
        }
        for (int k = 0; k < 16; k++) {
            var at = place(2, 2, 2, 40);
            if (at != null) ornament(at[0], at[1], trade == Trade.GRAVES && k < 8 ? k % 2 : random.nextInt(8));
        }
        soldiers(own() == Faction.TROLL ? 6 : 10);
    }

    /** The first houses of a quarter, so that there is always room for them. */
    private void settle(String trade, Use use, int length, int width) {
        var door = side();
        boolean along = door.getAxis() == Direction.Axis.X;
        var at = place((along ? length : width) + 2, (along ? width : length) + 2, 2, 900);
        if (at == null) {
            length = width = use == Use.HOME ? 3 : 4;
            at = place(length + 2, width + 2, 1, 900);
            if (at == null) return;
        }
        shop = trade;
        hall(at[0], at[1], along ? length : width, along ? width : length, 1, door, use, null, null);
    }

    private void landmark(Trade trade) {
        var door = side();
        boolean along = door.getAxis() == Direction.Axis.X;
        switch (trade) {
            case GARRISON -> {
                int length = between(12, 14), width = between(8, 9), hx = along ? width : length, hz = along ? length : width;
                var at = place(hx + 2, hz + 2, 3, 2000);
                hall(at[0], at[1], hx, hz, 2, door, Use.MESS, treasure(), Role.GUARD);
            }
            case FOUNDRY -> {
                var at = place(along ? 9 : 12, along ? 12 : 9, 3, 2000);
                foundry(at[0], at[1], door);
            }
            case TEMPLE -> {
                int half = between(11, 12), tiers = 3;
                // The stairs stick out three blocks in front.
                var at = place(half + (along ? 3 : 1), half + (along ? 1 : 3), 3, 2000);
                ziggurat(at[0], at[1], half, tiers, door);
            }
            case GRAVES -> {
                int radius = between(9, 11);
                var at = place(radius + 2, radius + 2, 3, 2000);
                greatSkull(at[0], at[1], radius, door);
            }
            case TOWERS -> {
                var at = place(10, 10, 3, 2000);
                tower(at[0], at[1], 8, 7 * between(6, 8) + 4, door, treasure(), own(), Role.GUARD, random.nextBoolean() ? Crown.HORNS : Crown.SPIRE);
            }
            case PIT -> {
                int radius = between(9, 11);
                var at = place(radius + 4, radius + 4, 3, 2000);
                pit(at[0], at[1], radius, door);
            }
        }
    }

    private String treasure() {
        return own().getSerializedName() + "_treasure";
    }

    /** The way a door looks: towards one of the two avenues of its quarter. */
    private Direction side() {
        return random.nextBoolean() ? quarter == 0 || quarter == 3 ? Direction.WEST : Direction.EAST : quarter < 2 ? Direction.NORTH : Direction.SOUTH;
    }

    /** Room for a rectangle of these half sides in the quarter, {@code gap} blocks away from everything else, or null. */
    private int[] place(int hx, int hz, int gap, int tries) {
        int sx = quarter == 0 || quarter == 3 ? 1 : -1, sz = quarter < 2 ? 1 : -1;
        for (int k = 0; k < tries; k++) {
            int x = between(AVENUE + hx, (int) TO - hx), z = between(AVENUE + hz, (int) TO - hz);
            if (Blueprint.octagon(x - hx, z - hz) < FROM || Blueprint.octagon(x + hx, z + hz) > TO) continue;
            var lot = new Lot(sx * x - hx, sz * z - hz, sx * x + hx, sz * z + hz);
            if (lots.stream().anyMatch(other -> lot.x0 - gap <= other.x1 && lot.x1 + gap >= other.x0 && lot.z0 - gap <= other.z1 && lot.z1 + gap >= other.z0)) continue;
            lots.add(lot);
            return new int[] {sx * x, sz * z};
        }
        if (tries >= 1000) throw new IllegalStateException("No room for the landmark of a quarter");
        return null;
    }

    /** Those who walk about a quarter, wherever there is room for them. */
    private void soldiers(int count) {
        int sx = quarter == 0 || quarter == 3 ? 1 : -1, sz = quarter < 2 ? 1 : -1;
        for (int k = 0, tries = 0; k < count && tries < 600; tries++) {
            int x = sx * between(10, 85), z = sz * between(10, 85);
            double far = Blueprint.octagon(x, z);
            if (far < FROM || far > TO || lots.stream().anyMatch(lot -> x >= lot.x0 - 1 && x <= lot.x1 + 1 && z >= lot.z0 - 1 && z <= lot.z1 + 1)) continue;
            b.post(x, 1, z, own(), k % 5 == 4 ? Role.SHAMAN : k % 3 == 1 && own().archers() ? Role.ARCHER : Role.SOLDIER, 24);
            k++;
        }
    }

    // ---- what is built

    /** The end of a round tower whose last floor is at {@code y}. An open one leaves room under it for somebody. */
    void crown(int cx, int cz, int radius, int y, Crown kind, boolean open) {
        b.tube(cx, cz, radius + 1, 1.2, y - 1, y + 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.disc(cx, cz, radius, y, y, Blueprint.of(Blocks.DEEPSLATE_TILES));
        double turn = Math.atan2(cx, cz);
        switch (kind) {
            case HORNS -> {
                int horns = radius > 6 ? 6 : 5;
                for (int k = 0; k < horns; k++) {
                    double angle = turn + (k + 0.5) * Math.PI * 2 / horns;
                    b.horn(cx + Math.sin(angle) * radius, y + 1, cz + Math.cos(angle) * radius, Math.sin(angle), Math.cos(angle), radius + 2, radius * 0.17, Blueprint.of(Blocks.BLACKSTONE));
                }
                works.brazier(cx, y + 1, cz, false);
            }
            case SPIRE -> {
                int base = y + 1;
                if (open) {
                    for (int k = 0; k < 8; k++) {
                        double angle = (k + 0.5) * Math.PI / 4;
                        b.fill((int) Math.round(cx + Math.sin(angle) * radius), y + 1, (int) Math.round(cz + Math.cos(angle) * radius),
                                (int) Math.round(cx + Math.sin(angle) * radius), y + 5, (int) Math.round(cz + Math.cos(angle) * radius), Blueprint.of(Blocks.POLISHED_BASALT));
                    }
                    base = y + 6;
                    b.disc(cx, cz, radius, base, base, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
                    b.put(cx, y + 5, cz, Buildings.lantern(false, true));
                }
                b.cone(cx, cz, radius + 0.6, base, radius * 3 + 2, roof);
                b.fill(cx, base + radius * 3, cz, cx, base + radius * 3 + 5, cz, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
            }
            case TEETH -> {
                for (int x = -radius - 1; x <= radius + 1; x++) for (int z = -radius - 1; z <= radius + 1; z++) {
                    double far = Math.hypot(x, z);
                    if (far <= radius + 0.2 || far > radius + 1.4) continue;
                    if (Math.floorMod((int) Math.round(Math.atan2(x, z) * 8 / Math.PI), 4) < 2) b.fill(cx + x, y + 2, cz + z, cx + x, y + 4, cz + z, stone);
                }
                works.brazier(cx, y + 1, cz, false);
            }
        }
    }

    private void window(int x, int y, int z, int height) {
        for (int k = 0; k < height; k++) b.put(x, y + k, z, glass);
    }

    /** A hall with a steep roof. Its door looks to {@code door} and its best chest is at the other end. */
    private void hall(int cx, int cz, int hx, int hz, int storeys, Direction door, Use use, String loot, Role role) {
        boolean along = door.getAxis() == Direction.Axis.X, ridgeX = hx == hz ? along : hx > hz;
        int x0 = cx - hx, x1 = cx + hx, z0 = cz - hz, z1 = cz + hz, wall = storeys * 5, out = along ? hx : hz, wide = along ? hz : hx;
        var right = door.getClockWise();
        b.fill(x0, 0, z0, x1, 0, z1, b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE));
        b.walls(x0, 1, z0, x1, wall, z1, stone);
        b.fill(x0 + 1, 1, z0 + 1, x1 - 1, wall, z1 - 1, Blueprint.AIR);
        for (int y = 5; y <= wall; y += 5) b.walls(x0, y, z0, x1, y, z1, trim);
        var basalt = Blueprint.of(Blocks.POLISHED_BASALT);
        // Ribs of basalt between narrow windows.
        for (int end : new int[] {-1, 1}) {
            for (int k = -hx; k <= hx; k += 2) for (int storey = 0; storey < storeys; storey++) {
                if ((k + hx) % 4 == 2 && Math.abs(k) < hx) window(cx + k, storey * 5 + 2, cz + end * hz, 2);
                else if ((k + hx) % 4 == 0) b.fill(cx + k, storey * 5, cz + end * (hz + 1), cx + k, storey * 5 + 4, cz + end * (hz + 1), basalt);
            }
            for (int k = -hz; k <= hz; k += 2) for (int storey = 0; storey < storeys; storey++) {
                if ((k + hz) % 4 == 2 && Math.abs(k) < hz) window(cx + end * hx, storey * 5 + 2, cz + k, 2);
                else if ((k + hz) % 4 == 0) b.fill(cx + end * (hx + 1), storey * 5, cz + k, cx + end * (hx + 1), storey * 5 + 4, cz + k, basalt);
            }
        }
        b.gable(x0, z0, x1, z1, wall + 1, ridgeX, roofStairs, roof, stone);
        int peak = wall + 2 + (ridgeX ? hz : hx);
        for (int end : new int[] {-1, 1}) {
            if (ridgeX) b.horn(cx + end * (hx + 1), peak - 1, cz, end, 0, 5, 0.9, bone);
            else b.horn(cx, peak - 1, cz + end * (hz + 1), 0, end, 5, 0.9, bone);
        }
        int half = wide > 4 ? 1 : 0;
        for (int k = 0; k <= 1; k++) works.door(cx, 1, cz, door, out + k, wide > 4 ? 4 : 3, half);
        for (int side : new int[] {-1, 1}) if (wide > 5) {
            b.flag(cx + door.getStepX() * (out + 1) + right.getStepX() * side * 3, 4, cz + door.getStepZ() * (out + 1) + right.getStepZ() * side * 3, door, Faction.ORC);
            b.put(cx + door.getStepX() * out + right.getStepX() * side * 3, 4, cz + door.getStepZ() * out + right.getStepZ() * side * 3, Blocks.POLISHED_BLACKSTONE);
        }
        int in = out - 1, edge = wide - 1;
        // From here on, so many blocks towards the door and so many to its right.
        for (int storey = 0; storey < storeys; storey++) {
            int y = storey * 5 + 1;
            if (storey > 0) {
                b.fill(x0 + 1, y - 1, z0 + 1, x1 - 1, y - 1, z1 - 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
                for (int k = 1; k < y; k++) b.put(cx - door.getStepX() * in + right.getStepX() * edge, k, cz - door.getStepZ() * in + right.getStepZ() * edge,
                        Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, door));
            }
            // A beam from side to side with a lamp under it.
            for (int a = in > 7 ? -in / 2 : 0; a <= in / 2; a += Math.max(1, in / 2 * 2)) {
                for (int s = -edge; s <= edge; s++) b.put(cx + door.getStepX() * a + right.getStepX() * s, y + 4, cz + door.getStepZ() * a + right.getStepZ() * s,
                        storey + 1 < storeys ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Buildings.log(Blocks.POLISHED_BASALT, right.getAxis()));
                b.put(cx + door.getStepX() * a, y + 3, cz + door.getStepZ() * a, Buildings.lantern(false, true));
            }
            if (use == Use.SHOP || use == Use.HOME) settle(use, cx, cz, door, out, in, edge, new BlockPos(x0, 0, z0), new BlockPos(x1, 0, z1));
            else furnish(storey == 0 ? use : Use.BUNKS, cx, y, cz, door, in, edge, wide > 4);
        }
        int bx = cx - door.getStepX() * in, bz = cz - door.getStepZ() * in;
        if (loot != null) {
            b.chest(bx, 1, bz, door, loot);
            b.put(bx, 2, bz, Blocks.AIR);
        }
        if (storeys > 1) b.barrel(cx + door.getStepX() * in, 6, cz + door.getStepZ() * in, wide > 7 ? "armory" : "barracks");
        if (role != null) b.post(cx + door.getStepX() * (in - 1), 1, cz + door.getStepZ() * (in - 1), indoors(), role, 12);
        if (wide > 5 && role != null) b.post(cx - right.getStepX() * 2, 1, cz - right.getStepZ() * 2, indoors(), Role.SOLDIER, 14);
    }

    /** Beds along the walls and, in a shop, what its trade needs at the end. */
    private void settle(Use use, int cx, int cz, Direction door, int out, int in, int edge, BlockPos from, BlockPos to) {
        var right = door.getClockWise();
        var beds = new ArrayList<BlockPos>();
        for (int side : use == Use.HOME ? new int[] {-1, 1} : new int[] {-1}) {
            for (int k = 0; k < 2; k++) {
                int a = -in + 1 + k;
                b.put(cx + door.getStepX() * a + right.getStepX() * side * edge, 1, cz + door.getStepZ() * a + right.getStepZ() * side * edge, Blocks.RED_BED.defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, door.getOpposite()).setValue(BlockStateProperties.BED_PART, k == 0 ? BedPart.HEAD : BedPart.FOOT));
            }
            beds.add(new BlockPos(cx - door.getStepX() * (in - 1) + right.getStepX() * side * edge, 1, cz - door.getStepZ() * (in - 1) + right.getStepZ() * side * edge));
        }
        int bx = cx - door.getStepX() * in, bz = cz - door.getStepZ() * in;
        String role = shop;
        b.put(bx, 1, bz, switch (role) {
            case "guild" -> Buildings.facing(Blocks.LECTERN, door);
            case "smithy" -> Blocks.SMITHING_TABLE.defaultBlockState();
            case "market" -> Blocks.BARREL.defaultBlockState();
            case "inn" -> Buildings.facing(Blocks.SMOKER, door);
            case "storehouse" -> Blocks.CAULDRON.defaultBlockState();
            case "town_hall" -> Blocks.CARTOGRAPHY_TABLE.defaultBlockState();
            default -> Blocks.SOUL_CAMPFIRE.defaultBlockState();
        });
        // What is for sale stands along the other wall.
        if (use == Use.SHOP) for (int a = -in; a <= in - 2; a++) {
            var ware = switch (role) {
                case "guild" -> Blocks.BOOKSHELF;
                case "smithy" -> a % 3 == 0 ? Blocks.ANVIL : a % 3 == 1 || a % 3 == -2 ? Blocks.IRON_BLOCK : Blocks.GRINDSTONE;
                case "market" -> a % 2 == 0 ? Blocks.DECORATED_POT : Blocks.HAY_BLOCK;
                case "inn" -> a % 2 == 0 ? Blocks.CRIMSON_STEM : Blocks.DRIED_KELP_BLOCK;
                case "storehouse" -> a % 2 == 0 ? Blocks.LOOM : Blocks.COAL_BLOCK;
                default -> a % 2 == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF;
            };
            b.put(cx + door.getStepX() * a + right.getStepX() * edge, 1, cz + door.getStepZ() * a + right.getStepZ() * edge, ware);
        }
        b.house(role, indoors(), new BlockPos(cx + door.getStepX() * (out + 1), 1, cz + door.getStepZ() * (out + 1)), door, new BlockPos(bx, 1, bz), beds, from, to);
    }

    private void furnish(Use use, int cx, int y, int cz, Direction door, int in, int edge, boolean table) {
        var right = door.getClockWise();
        for (int a = -in + 2; a <= in - 2; a++) {
            int row = a + in - 2;
            for (int side : new int[] {-1, 1}) {
                int x = cx + door.getStepX() * a + right.getStepX() * side * edge, z = cz + door.getStepZ() * a + right.getStepZ() * side * edge;
                switch (use) {
                    case BUNKS -> {
                        if (row % 3 < 2) b.put(x, y, z, row % 3 == 0 ? Blocks.BONE_BLOCK : Blocks.RED_WOOL);
                    }
                    case STORE -> {
                        double n = b.noise(x, y, z);
                        if (n < 0.7) b.put(x, y, z, n < 0.2 ? Blocks.CHISELED_POLISHED_BLACKSTONE : n < 0.4 ? Blocks.COAL_BLOCK : n < 0.55 ? Blocks.RAW_IRON_BLOCK : Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
                        if (n < 0.25) b.put(x, y + 1, z, Blocks.IRON_BARS);
                    }
                    case TOMBS -> {
                        if (row % 3 == 0) b.put(x, y, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
                        if (row % 3 == 0) b.put(x, y + 1, z, b.noise(x, y, z) < 0.5 ? Blocks.SKELETON_SKULL : Blocks.WITHER_SKELETON_SKULL);
                        if (row % 3 == 1) b.put(x, y, z, Buildings.log(Blocks.BONE_BLOCK, door.getAxis()));
                    }
                    case SHOP, HOME -> {}
                    case MESS -> {
                        if (row % 4 == 1) b.put(x, y, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
                        if (row % 4 == 1) b.put(x, y + 1, z, Blocks.RED_CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
                    }
                }
            }
            if (use == Use.MESS && table && Math.abs(a) <= in - 4) {
                int x = cx + door.getStepX() * a, z = cz + door.getStepZ() * a;
                b.put(x, y, z, Blueprint.hanging(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, row % 2 == 0 ? right : right.getOpposite()));
                if (row % 4 == 0) b.put(x, y + 1, z, Buildings.lantern(false, false));
            }
        }
    }

    /** A round tower with a floor every seven blocks. */
    private void tower(int cx, int cz, int radius, int height, Direction door, String loot, Faction who, Role role, Crown crown) {
        b.disc(cx, cz, radius, 0, 0, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        b.tube(cx, cz, radius, 1, 1, height, stone);
        b.disc(cx, cz, radius - 1, 1, height, Blueprint.AIR);
        b.tube(cx, cz, radius + 1, 1, 0, 3, stone);
        for (int y = 7; y < height - 3; y += 7) {
            b.disc(cx, cz, radius - 1, y, y, Blueprint.of(Blocks.DEEPSLATE_TILES));
            b.tube(cx, cz, radius + 1, 1, y, y, trim);
        }
        for (int y = 5; y < height; y += 7) b.put(cx, y, cz, Blocks.SHROOMLIGHT);
        for (int y = 5; y < height; y += 7) if (y + 2 < height - 3) b.put(cx, y + 1, cz, stone);
        for (int y = 3; y < height - 2; y += 7) for (var side : Direction.Plane.HORIZONTAL) window(cx + side.getStepX() * radius, y, cz + side.getStepZ() * radius, 3);
        crown(cx, cz, radius, height, crown, false);
        int wide = radius > 7 ? 1 : 0, tall = radius > 7 ? 4 : 3;
        for (int out = radius; out <= radius + 1; out++) works.door(cx, 1, cz, door, out, tall, wide);
        for (int side : new int[] {-1, 1}) {
            var right = door.getClockWise();
            b.horn(cx + door.getStepX() * (radius + 1) + right.getStepX() * side * (wide + 1), tall, cz + door.getStepZ() * (radius + 1) + right.getStepZ() * side * (wide + 1),
                    right.getStepX() * side, right.getStepZ() * side, 4, 0.7, bone);
        }
        var back = door.getOpposite();
        // The way up runs along the back wall.
        int top = (height - 4) / 7 * 7;
        for (int y = 1; y <= top; y++) {
            b.put(cx + back.getStepX() * (radius - 1), y, cz + back.getStepZ() * (radius - 1), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, door));
            b.put(cx + back.getStepX() * radius, y, cz + back.getStepZ() * radius, stone);
        }
        var side = door.getClockWise();
        if (loot != null) b.chest(cx + side.getStepX() * (radius - 1), 1, cz + side.getStepZ() * (radius - 1), side.getOpposite(), loot);
        b.post(cx, 1, cz, who, role, 12);
        b.post(cx, top + 1, cz, who.archers() ? who : Faction.ORC, Role.ARCHER, 3);
    }

    /** A temple of steps, with an altar on top and a vault inside whose door is at the back. */
    private void ziggurat(int cx, int cz, int half, int tiers, Direction front) {
        var right = front.getClockWise();
        for (int tier = 0; tier < tiers; tier++) {
            int r = half - tier * 3;
            b.fill(cx - r, tier * 3, cz - r, cx + r, tier * 3 + 3, cz + r, stone);
            b.walls(cx - r, tier * 3 + 3, cz - r, cx + r, tier * 3 + 3, cz + r, trim);
            for (int x : new int[] {-r, r}) for (int z : new int[] {-r, r}) if (tier < tiers - 1) works.brazier(cx + x, tier * 3 + 4, cz + z, false);
        }
        int high = tiers * 3, top = half - (tiers - 1) * 3;
        for (int y = 1; y <= high; y++) for (int s = -2; s <= 2; s++) {
            int a = half + 3 - y, x = cx + front.getStepX() * a + right.getStepX() * s, z = cz + front.getStepZ() * a + right.getStepZ() * s;
            b.fill(x, 0, z, x, y - 1, z, stone);
            for (int k = 1; k <= 3; k++) b.put(x, y + k, z, Blocks.AIR);
            b.put(x, y, z, Math.abs(s) == 2 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, front.getOpposite()));
        }
        b.disc(cx, cz, 2, high, high, Blueprint.of(Blocks.RED_NETHER_BRICKS));
        b.put(cx, high + 1, cz, Blocks.CHISELED_POLISHED_BLACKSTONE);
        b.put(cx, high + 2, cz, Blocks.CAMPFIRE);
        for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) b.horn(cx + x * (top - 1), high + 1, cz + z * (top - 1), x * 0.7, z * 0.7, 9, 1.1, bone);
        b.post(cx + front.getStepX() * 3, high + 1, cz + front.getStepZ() * 3, indoors(), Role.SHAMAN, 10);
        // The vault inside, one block deep into the second step so that it has a roof.
        int room = half - 5;
        b.fill(cx - room, 1, cz - room, cx + room, 4, cz + room, Blueprint.AIR);
        b.fill(cx - room, 0, cz - room, cx + room, 0, cz + room, b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.RED_NETHER_BRICKS, Blocks.DEEPSLATE_TILES));
        for (int a = room; a <= half; a++) for (int s = -1; s <= 1; s++) for (int y = 1; y <= 3; y++) {
            b.put(cx - front.getStepX() * a + right.getStepX() * s, y, cz - front.getStepZ() * a + right.getStepZ() * s, y == 3 && a > half - 1 ? Blocks.POLISHED_BLACKSTONE : Blocks.AIR);
        }
        for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) {
            b.fill(cx + x * (room - 2), 1, cz + z * (room - 2), cx + x * (room - 2), 4, cz + z * (room - 2), Blueprint.of(Blocks.POLISHED_BASALT));
            b.put(cx + x * (room - 3), 4, cz + z * (room - 2), Buildings.lantern(false, true));
        }
        b.chest(cx + front.getStepX() * room, 1, cz + front.getStepZ() * room, front.getOpposite(), treasure());
        b.chest(cx + front.getStepX() * room + right.getStepX() * 2, 1, cz + front.getStepZ() * room + right.getStepZ() * 2, front.getOpposite(), "shaman");
        b.post(cx, 1, cz, own(), Role.GUARD, 12);
    }

    /** The skull of something that should never have lived, turned into a hall. */
    private void greatSkull(int cx, int cz, int radius, Direction front) {
        var right = front.getClockWise();
        var ivory = b.mix(Blocks.BONE_BLOCK, Blocks.CALCITE, Blocks.SMOOTH_SANDSTONE);
        double middle = radius * 0.75;
        int high = (int) (middle + radius);
        for (int a = -radius; a <= radius; a++) for (int s = -radius; s <= radius; s++) for (int y = 0; y <= high; y++) {
            double dy = y > middle ? (y - middle) / radius : 0, narrow = y > middle ? 1 : 0.86 + 0.14 * y / middle;
            double far = Math.sqrt((a * a + s * s) / (radius * radius * narrow * narrow) + dy * dy), shell = 2.4 / radius;
            if (far > 1.03) continue;
            int x = cx + front.getStepX() * a + right.getStepX() * s, z = cz + front.getStepZ() * a + right.getStepZ() * s;
            if (y == 0) {
                b.put(x, 0, z, far < 1 - shell ? b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.SOUL_SOIL, Blocks.DEEPSLATE_TILES) : ivory);
                continue;
            }
            boolean face = a > radius * 0.3, inside = far < 1 - shell;
            double eye = Math.hypot((Math.abs(s) - radius * 0.42) / (radius * 0.24), (y - middle * 1.15) / (radius * 0.22));
            boolean nose = Math.abs(s) <= (middle * 0.95 - y) * 0.4 && y > middle * 0.62;
            boolean teeth = y >= 4 && y <= 5 && Math.abs(s) <= radius * 0.55;
            if (inside) b.put(x, y, z, Blocks.AIR);
            else if (face && eye <= 1) b.put(x, y, z, far > 1 - shell * 0.6 ? Blocks.AIR : eye < 0.65 ? Blocks.SHROOMLIGHT : Blocks.BLACK_CONCRETE);
            else if (face && nose && y > 5) b.put(x, y, z, Blocks.BLACK_CONCRETE);
            else if (face && teeth) b.put(x, y, z, Math.floorMod(s, 2) == 0 ? Blocks.BONE_BLOCK : Blocks.BLACK_CONCRETE);
            else b.put(x, y, z, ivory);
        }
        for (int a = radius - 4; a <= radius + 1; a++) for (int s = -2; s <= 2; s++) for (int y = 1; y <= 3; y++) {
            b.put(cx + front.getStepX() * a + right.getStepX() * s, y, cz + front.getStepZ() * a + right.getStepZ() * s, Blocks.AIR);
        }
        for (int side : new int[] {-1, 1}) {
            b.horn(cx + right.getStepX() * side * radius * 0.75, middle + radius * 0.55, cz + right.getStepZ() * side * radius * 0.75, right.getStepX() * side * 0.5, right.getStepZ() * side * 0.5,
                    radius * 1.3, radius * 0.2, Blueprint.of(Blocks.BLACKSTONE));
            int x = cx + right.getStepX() * side * (radius - 5), z = cz + right.getStepZ() * side * (radius - 5);
            works.brazier(x, 1, z, false);
        }
        b.put(cx, 1, cz, Blocks.CAMPFIRE);
        int in = radius - 4;
        b.chest(cx - front.getStepX() * in, 1, cz - front.getStepZ() * in, front, treasure());
        b.barrel(cx - front.getStepX() * in + right.getStepX() * 2, 1, cz - front.getStepZ() * in + right.getStepZ() * 2, "shaman");
        b.post(cx - front.getStepX() * 2, 1, cz - front.getStepZ() * 2, own(), Role.GUARD, 12);
        b.post(cx + front.getStepX() * 3, 1, cz + front.getStepZ() * 3, own(), Role.SHAMAN, 14);
    }

    /** A ring of black stone where they fight each other for the pleasure of it. */
    private void pit(int cx, int cz, int radius, Direction seat) {
        b.disc(cx, cz, radius, 0, 0, b.mix(Blocks.SOUL_SOIL, Blocks.BLACKSTONE, Blocks.NETHERRACK));
        b.tube(cx, cz, radius + 3, 3, 0, 4, stone);
        b.tube(cx, cz, radius + 3, 1.2, 5, 5, trim);
        b.tube(cx, cz, radius + 1, 1, 4, 4, Blueprint.of(Blocks.RED_NETHER_BRICKS));
        for (int k = 0; k < 16; k++) {
            double angle = (k + 0.5) * Math.PI / 8, x = Math.sin(angle), z = Math.cos(angle);
            if (k % 2 == 0) b.horn(cx + x * (radius + 3), 5, cz + z * (radius + 3), x, z, 7, 0.9, bone);
            else b.beam(cx + x * (radius + 1), 3, cz + z * (radius + 1), cx + x * (radius - 1.5), 2.5, cz + z * (radius - 1.5), 0.2, bone);
        }
        for (var way : Direction.Plane.HORIZONTAL) {
            if (way == seat) continue;
            for (int out = radius - 1; out <= radius + 4; out++) for (int k = -1; k <= 1; k++) for (int y = 1; y <= 5; y++) {
                b.put(cx + way.getStepX() * out + way.getClockWise().getStepX() * k, y, cz + way.getStepZ() * out + way.getClockWise().getStepZ() * k, y < 5 ? Blocks.AIR : Blocks.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        // The seat of the one who bets, with the winnings on it.
        var right = seat.getClockWise();
        for (int step = 0; step < 3; step++) for (int s = -2; s <= 2; s++) for (int a = radius - 4 + step; a <= radius; a++) {
            b.put(cx + seat.getStepX() * a + right.getStepX() * s, 1 + step, cz + seat.getStepZ() * a + right.getStepZ() * s, a == radius - 4 + step
                    ? Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, seat) : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        }
        for (int s = -2; s <= 2; s++) for (int a = radius - 2; a <= radius; a++) for (int y = 4; y <= 6; y++) {
            b.put(cx + seat.getStepX() * a + right.getStepX() * s, y, cz + seat.getStepZ() * a + right.getStepZ() * s, Blocks.AIR);
        }
        b.chest(cx + seat.getStepX() * radius, 4, cz + seat.getStepZ() * radius, seat.getOpposite(), treasure());
        for (int side : new int[] {-2, 2}) works.brazier(cx + seat.getStepX() * radius + right.getStepX() * side, 4, cz + seat.getStepZ() * radius + right.getStepZ() * side, false);
        for (int k : new int[] {-1, 1}) works.pike(cx + right.getStepX() * k * 4 + seat.getStepX() * -3, 1, cz + right.getStepZ() * k * 4 + seat.getStepZ() * -3, 3);
        b.post(cx - right.getStepX() * 2, 1, cz - right.getStepZ() * 2, own(), Role.GUARD, 12);
        b.post(cx + right.getStepX() * 2, 1, cz + right.getStepZ() * 2, Faction.TROLL, Role.SOLDIER, 12);
        b.post(cx - seat.getStepX() * 3, 1, cz - seat.getStepZ() * 3, own(), Role.SOLDIER, 12);
    }

    /** Where the weapons are made: open in front, with a channel of lava along the back under three chimneys. */
    private void foundry(int cx, int cz, Direction front) {
        var right = front.getClockWise();
        boolean along = front.getAxis() == Direction.Axis.X;
        int deep = 7, wide = 10, hx = along ? deep : wide, hz = along ? wide : deep;
        b.fill(cx - hx, 0, cz - hz, cx + hx, 0, cz + hz, b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.DEEPSLATE_TILES));
        b.walls(cx - hx, 1, cz - hz, cx + hx, 7, cz + hz, stone);
        b.fill(cx - hx + 1, 1, cz - hz + 1, cx + hx - 1, 7, cz + hz - 1, Blueprint.AIR);
        for (int s = -wide + 1; s < wide; s++) for (int y = 1; y <= 6; y++) {
            int x = cx + front.getStepX() * deep + right.getStepX() * s, z = cz + front.getStepZ() * deep + right.getStepZ() * s;
            b.put(x, y, z, Math.abs(s) % 5 == 0 && s != 0 ? Blocks.POLISHED_BASALT : Blocks.AIR);
        }
        b.gable(cx - hx, cz - hz, cx + hx, cz + hz, 8, !along, roofStairs, roof, stone);
        for (int s = -wide; s <= wide; s++) if (Math.abs(s) < wide - 1) {
            int x = cx - front.getStepX() * (deep - 3) + right.getStepX() * s, z = cz - front.getStepZ() * (deep - 3) + right.getStepZ() * s;
            b.fill(x - 1, -2, z - 1, x + 1, -1, z + 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
        }
        for (int s = -wide + 3; s <= wide - 3; s++) {
            int x = cx - front.getStepX() * (deep - 3) + right.getStepX() * s, z = cz - front.getStepZ() * (deep - 3) + right.getStepZ() * s;
            b.put(x, -1, z, Blocks.LAVA);
            b.put(x, 0, z, Blocks.IRON_BARS);
        }
        for (int s = -6; s <= 6; s += 6) {
            int x = cx - front.getStepX() * deep + right.getStepX() * s, z = cz - front.getStepZ() * deep + right.getStepZ() * s, height = 17 + (int) (b.noise(x, 1, z) * 8);
            b.fill(x - 1, 1, z - 1, x + 1, height, z + 1, stone);
            b.walls(x - 1, height, z - 1, x + 1, height + 1, z + 1, trim);
            b.put(x, height, z, Blocks.CAMPFIRE);
            b.put(x + front.getStepX(), 1, z + front.getStepZ(), Blocks.LAVA_CAULDRON);
            b.put(x + front.getStepX(), 2, z + front.getStepZ(), Blocks.AIR);
        }
        Block[] tools = {Blocks.SMITHING_TABLE, Blocks.ANVIL, Blocks.BLAST_FURNACE, Blocks.ANVIL};
        for (int k = 0; k < tools.length; k++) {
            int s = new int[] {-7, -3, 3, 7}[k], x = cx + front.getStepX() + right.getStepX() * s, z = cz + front.getStepZ() + right.getStepZ() * s;
            b.put(x, 1, z, tools[k] == Blocks.SMITHING_TABLE ? tools[k].defaultBlockState() : Buildings.facing(tools[k], front));
        }
        for (int side : new int[] {-1, 1}) {
            b.chest(cx + right.getStepX() * side * (wide - 1), 1, cz + right.getStepZ() * side * (wide - 1), side > 0 ? right.getOpposite() : right, side > 0 ? treasure() : "smithy");
            for (int k = 0; k < 2; k++) b.put(cx + front.getStepX() * 2 + right.getStepX() * side * 5, 7 - k, cz + front.getStepZ() * 2 + right.getStepZ() * side * 5, k == 0 ? Buildings.chain(Direction.Axis.Y) : Buildings.lantern(false, true));
            b.put(cx + front.getStepX() * 2 + right.getStepX() * side * 5, 8, cz + front.getStepZ() * 2 + right.getStepZ() * side * 5, Blocks.POLISHED_BLACKSTONE);
            b.post(cx + front.getStepX() * 4 + right.getStepX() * side * 3, 1, cz + front.getStepZ() * 4 + right.getStepZ() * side * 3, own(), side > 0 ? Role.GUARD : Role.SOLDIER, 14);
        }
    }

    // ---- small things

    /** One of the eight things that stand in the streets, no wider than five blocks. */
    void ornament(int x, int z, int kind) {
        switch (kind) {
            case 0 -> {
                // An obelisk with a band that glows.
                int height = 8 + (int) (b.noise(x, 1, z) * 7);
                b.fill(x - 1, 0, z - 1, x + 1, 1, z + 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
                b.fill(x, 2, z, x, height, z, stone);
                for (var way : Direction.Plane.HORIZONTAL) b.fill(x + way.getStepX(), 2, z + way.getStepZ(), x + way.getStepX(), height * 2 / 3, z + way.getStepZ(), stone);
                b.put(x, height * 2 / 3 + 1, z, Blocks.SHROOMLIGHT);
                b.put(x, height + 1, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
            }
            case 1 -> works.bones(x, z, 2);
            case 2 -> {
                works.pike(x - 1, 1, z, 3);
                works.pike(x + 1, 1, z + 1, 2);
                works.pike(x, 1, z - 2, 4);
            }
            case 3 -> works.cage(x, 0, z);
            case 4 -> {
                // A well of lava with a rim one cannot trip over.
                b.fill(x - 2, -2, z - 2, x + 2, 0, z + 2, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
                b.walls(x - 2, 1, z - 2, x + 2, 1, z + 2, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
                b.fill(x - 1, 0, z - 1, x + 1, 0, z + 1, Blueprint.of(Blocks.LAVA));
                b.fill(x - 1, 1, z - 1, x + 1, 1, z + 1, Blueprint.of(Blocks.IRON_BARS));
                for (int dx : new int[] {-2, 2}) for (int dz : new int[] {-2, 2}) b.fill(x + dx, 2, z + dz, x + dx, 3, z + dz, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
            }
            case 5 -> {
                // Four claws that close on a fire.
                works.brazier(x, 1, z, false);
                for (int dx : new int[] {-1, 1}) for (int dz : new int[] {-1, 1}) {
                    b.beam(x + dx * 2, 0, z + dz * 2, x + dx * 2, 3, z + dz * 2, 0.3, Blueprint.of(Blocks.BLACKSTONE));
                    b.beam(x + dx * 2, 3, z + dz * 2, x + dx, 6, z + dz, 0.2, Blueprint.of(Blocks.BLACKSTONE));
                }
            }
            case 6 -> {
                // A cage that hangs from a gallows.
                b.fill(x - 2, 0, z, x - 2, 8, z, Blueprint.of(Blocks.POLISHED_BASALT));
                b.fill(x - 1, 8, z, x + 1, 8, z, Blueprint.of(Buildings.log(Blocks.POLISHED_BASALT, Direction.Axis.X)));
                b.put(x + 1, 7, z, Buildings.chain(Direction.Axis.Y));
                b.put(x + 1, 6, z, Blocks.POLISHED_BLACKSTONE_SLAB);
                b.fill(x + 1, 4, z, x + 1, 5, z, Blueprint.of(Blocks.IRON_BARS));
                b.put(x + 1, 3, z, Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
            }
            default -> {
                b.barrel(x, 1, z, b.noise(x, 2, z) < 0.6 ? "pantry" : "barracks");
                b.put(x - 1, 1, z, Blocks.COAL_BLOCK);
                b.put(x, 1, z + 1, Blocks.CHISELED_POLISHED_BLACKSTONE);
                b.put(x - 1, 2, z, Buildings.lantern(false, false));
            }
        }
    }
}
