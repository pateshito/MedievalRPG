package rpg.medievalrpg.arsenal;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.training.ProfessionPerks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * How the weapons are made at their table: the head, the fitting and the handle, each a thing of its own, and then all of them together.
 * Those of wood and stone come out of the crafting table (tools/arsenal_data.py), and those of netherite are one of diamond bettered here.
 */
public final class Forging {
    /** The scales of any dragon. */
    public static final TagKey<Item> SCALES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dragon_scales"));
    /** The most works a weapon asks for. */
    public static final int STEPS = 5;

    private Forging() {}

    /** {@code count} of something. */
    public record Need(Ingredient what, int count) {
        private static Need of(Item item, int count) {
            return new Need(Ingredient.of(item), count);
        }

        /** How many of it {@code player} carries. */
        public int carried(Player player) {
            int found = 0;
            for (var stack : player.getInventory().items) if (what.test(stack)) found += stack.getCount();
            return found;
        }
    }

    /** One thing to make. With {@code keeps}, the first need is a weapon that is bettered: what is on it stays. */
    public record Work(ItemStack result, List<Need> needs, boolean keeps) {
        private Work(ItemStack result, Need... needs) {
            this(result, List.of(needs), false);
        }

        public boolean possible(Player player) {
            return player.hasInfiniteMaterials() || needs.stream().allMatch(need -> need.carried(player) >= need.count);
        }
    }

    /** Whether weapons of {@code make} are made at the table. */
    public static boolean here(Make make) {
        return parts(make) || make == Make.NETHERITE;
    }

    /** Whether they are put together from parts. */
    public static boolean parts(Make make) {
        return make != Make.WOOD && make != Make.STONE && make != Make.NETHERITE && make != Make.RELIC;
    }

    /** What the head of each sort takes, in ingots. The fitting takes one more. */
    static int metal(Kind kind) {
        return switch (kind) {
            case DAGGER -> 3;
            case THROWING_KNIFE -> 4;
            case SPEAR, QUARTERSTAFF, SHORTBOW -> 5;
            case RAPIER, SCIMITAR -> 7;
            case KATANA, LONGBOW, THROWING_AXE -> 9;
            case HALBERD, SCYTHE, HEAVY_CROSSBOW -> 13;
            case GREATSWORD, BATTLEAXE -> 17;
            case WARHAMMER -> 20;
        };
    }

    /** How much of that is steel under the edge, for what is too scarce to make all of it. */
    static int core(Kind kind, Make make) {
        return make == Make.DIAMOND || make == Make.MITHRIL ? metal(kind) / 2 : 0;
    }

    /** How many come out at once. */
    static int made(Kind kind) {
        return kind == Kind.THROWING_KNIFE ? 4 : kind == Kind.THROWING_AXE ? 3 : 1;
    }

    private static boolean onShaft(Kind kind) {
        return kind.family == Kind.Family.POLE || kind == Kind.BATTLEAXE || kind == Kind.WARHAMMER || kind == Kind.HEAVY_CROSSBOW;
    }

    /** What there is to make for a weapon, in order: the last is the weapon itself. */
    public static List<Work> works(Kind kind, Make make) {
        if (!here(make) || !kind.comesIn(make)) return List.of();
        var weapon = Arsenal.item(kind, make);
        if (make == Make.NETHERITE) {
            // Thrown ones are dipped a good handful at a time.
            int many = kind.thrown() ? 8 : 1;
            return List.of(new Work(new ItemStack(weapon, many), List.of(Need.of(Arsenal.item(kind, Make.DIAMOND), many), Need.of(Items.NETHERITE_INGOT, metal(kind) >= 13 ? 2 : 1),
                    Need.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1), new Need(Ingredient.of(SCALES), 1)), true));
        }
        var metal = make.tier.getRepairIngredient();
        var works = new ArrayList<Work>();
        var all = new ArrayList<Need>();
        var head = Arsenal.head(kind, make);
        int core = core(kind, make);
        works.add(core == 0 ? new Work(new ItemStack(head), new Need(metal, metal(kind)))
                : new Work(new ItemStack(head), new Need(metal, metal(kind) - core), new Need(Make.STEEL.tier.getRepairIngredient(), core)));
        all.add(Need.of(head, 1));
        if (!kind.thrown()) {
            var fitting = Arsenal.fitting(make);
            works.add(new Work(new ItemStack(fitting), new Need(metal, 1)));
            all.add(Need.of(fitting, 1));
        }
        if (onShaft(kind)) {
            works.add(new Work(new ItemStack(Arsenal.SHAFT.get()), Need.of(Items.STICK, 4), Need.of(Items.LEATHER, 2)));
            all.add(Need.of(Arsenal.SHAFT.get(), 1));
        } else {
            works.add(new Work(new ItemStack(Arsenal.GRIP.get()), Need.of(Items.STICK, 2), Need.of(Items.LEATHER, 1), Need.of(Items.STRING, 1)));
            all.add(Need.of(Arsenal.GRIP.get(), kind == Kind.GREATSWORD ? 2 : 1));
        }
        if (kind == Kind.LONGBOW || kind == Kind.SHORTBOW || kind == Kind.HEAVY_CROSSBOW) {
            works.add(new Work(new ItemStack(Arsenal.BOWSTRING.get()), Need.of(Items.STRING, 4)));
            all.add(Need.of(Arsenal.BOWSTRING.get(), kind == Kind.LONGBOW ? 2 : 1));
        }
        if (kind == Kind.HEAVY_CROSSBOW) all.add(Need.of(Items.TRIPWIRE_HOOK, 1));
        if (make == Make.DIAMOND) all.add(Need.of(Items.BLAZE_ROD, 1));
        if (make == Make.MITHRIL) all.add(Need.of(Items.GHAST_TEAR, 1));
        works.add(new Work(new ItemStack(weapon, made(kind)), all, false));
        return works;
    }

    /** All there is to make, each once: some parts serve for several weapons. */
    public static List<Work> all() {
        var found = new LinkedHashMap<Item, Work>();
        for (var kind : Kind.values()) for (var make : Make.values()) for (var work : works(kind, make)) found.putIfAbsent(work.result.getItem(), work);
        return List.copyOf(found.values());
    }

    /** Makes one with what the player carries. */
    static boolean make(Player player, Work work) {
        if (!work.possible(player)) return false;
        var result = work.result.copy();
        if (!player.hasInfiniteMaterials()) {
            for (int i = 0; i < work.needs.size(); i++) {
                var need = work.needs.get(i);
                int left = need.count;
                for (var stack : player.getInventory().items) {
                    if (left == 0) break;
                    if (!need.what.test(stack)) continue;
                    if (work.keeps && i == 0 && need.count == 1) result = stack.transmuteCopy(result.getItem(), 1);
                    int taken = Math.min(left, stack.getCount());
                    stack.shrink(taken);
                    left -= taken;
                }
            }
        }
        // A diamond one made by a smith lasts longer than others, but not as long as netherite.
        if (work.keeps && result.isDamageableItem()) result.set(DataComponents.MAX_DAMAGE, result.getItem().getDefaultInstance().getMaxDamage());
        ProfessionPerks.improveCraftResult(player, result);
        result.onCraftedBy(player.level(), player, result.getCount());
        // The weapon teaches smithing, as at the crafting table.
        EventHooks.firePlayerCraftingEvent(player, result, player.getInventory());
        player.level().playSound(null, player.blockPosition(), result.getItem() instanceof Make.Made ? SoundEvents.SMITHING_TABLE_USE : SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5F,
                0.9F + player.getRandom().nextFloat() * 0.3F);
        ItemHandlerHelper.giveItemToPlayer(player, result);
        return true;
    }
}
