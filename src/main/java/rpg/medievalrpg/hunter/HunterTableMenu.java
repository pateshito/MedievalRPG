package rpg.medievalrpg.hunter;

import com.mojang.datafixers.util.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.bench.BenchMenu;
import rpg.medievalrpg.registry.ModAttachments;

/**
 * The bench of the humans: beside each piece of hunting gear, its essences and a slot that uses up materials to improve it.
 * After the armour there is a row for a weapon, which is only on the table while it is open.
 */
public final class HunterTableMenu extends BenchMenu {
    /** The row of the weapon, and the essences that fit in a piece at the highest level. */
    public static final int WEAPON = PIECES.length, ESSENCES = 3;
    public static final int IMPROVE_X = WORK_X + ESSENCES * 18 + 8;
    /** Materials of its species that taking an essence out costs. */
    public static final int EXTRACTION = 4;
    private static final ResourceLocation SWORD = ResourceLocation.withDefaultNamespace("item/empty_slot_sword");
    private final SimpleContainer table = new SimpleContainer(1);

    public HunterTableMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public HunterTableMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(HunterItems.MENU.get(), id, inventory, access, WEAPON + 1);
        addSlot(new Slot(table, 0, PIECE_X, TOP + WEAPON * STEP) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof HunterGear gear && gear.weapon();
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
                return Pair.of(InventoryMenu.BLOCK_ATLAS, SWORD);
            }
        });
        for (int row = 0; row <= WEAPON; row++) {
            for (int place = 0; place < ESSENCES; place++) addSlot(new Grafted(row, place));
            addSlot(new Improve(row));
        }
        addInventory(inventory);
    }

    /** The slot of the essence of a piece with that {@code place}, and with {@link #ESSENCES}, the one that improves the piece. */
    public static int slot(int row, int place) {
        return WEAPON + 1 + row * (ESSENCES + 1) + place;
    }

    @Override
    public boolean takes(ItemStack piece) {
        return piece.getItem() instanceof HunterGear;
    }

    @Override
    protected Block block() {
        return HunterItems.TABLE.get();
    }

    /** Only pieces: which one an essence or a material is for has to be chosen. */
    @Override
    protected int quick() {
        return WEAPON + 1;
    }

    /** What would happen on putting something beside a piece: {@code text} says what, or why it cannot be. */
    public record Plan(boolean possible, Component text) {
        private static Plan no(String reason, Object... with) {
            return new Plan(false, Component.translatable("hunter.medievalrpg.table." + reason, with));
        }
    }

    /** Materials that the next improvement of a piece with {@code improvements} asks for. */
    public static int price(int improvements) {
        return 4 * (improvements + 1);
    }

    /** What would happen on putting {@code input} in {@code slot}. */
    public Plan plan(Slot slot, ItemStack input) {
        var state = Hunter.state(player);
        if (slot instanceof Improve improve) return improve(state, improve.gear(), input);
        if (slot instanceof Grafted grafted) return grafted.plan(state, input);
        return Plan.no("elsewhere");
    }

    private static Plan improve(HunterState state, ItemStack stack, ItemStack input) {
        if (!(input.getItem() instanceof HunterItems.PreyItem material) || material.essence) return Plan.no("wants_material");
        var gear = HunterGear.of(stack);
        int made = gear.improvements().size();
        if (gear.improvements().contains(material.prey)) return Plan.no("same_species", material.prey.title());
        if (made >= HunterState.MAX_LEVEL) return Plan.no("finished");
        if (made >= state.improvements()) return Plan.no("needs_level", made + 1);
        if (input.getCount() < price(made)) return Plan.no("needs_more", price(made), input.getItem().getDescription());
        return new Plan(true, Component.translatable("hunter.medievalrpg.table.improve", made + 1, price(made), input.getItem().getDescription()));
    }

    private static Plan graft(HunterState state, ItemStack stack, ItemStack input) {
        if (!(stack.getItem() instanceof HunterGear item)) return Plan.no("elsewhere");
        if (!(input.getItem() instanceof HunterItems.PreyItem material) || !material.essence) return Plan.no("wants_essence");
        var gear = HunterGear.of(stack);
        var prey = material.prey;
        if (state.kills(prey) < HunterState.STUDIED) return Plan.no("needs_study", HunterState.STUDIED - state.kills(prey), prey.title());
        if (gear.essences().contains(prey)) return Plan.no("same_essence");
        if (gear.essences().size() >= state.slots()) return Plan.no("full", state.slots());
        if (prey.cost() > state.points()) return Plan.no("too_strong", prey.cost(), state.points());
        return new Plan(true, Component.translatable("hunter.medievalrpg.table.graft", prey.title(), prey.effect(item.weapon())));
    }

    /** Whether the player carries enough to take out {@code essence}. */
    public boolean canExtract(Prey essence) {
        return player.hasInfiniteMaterials() || player.getInventory().countItem(HunterItems.material(essence)) >= EXTRACTION;
    }

    private void change(ItemStack piece, GearState next) {
        piece.set(HunterItems.GEAR.get(), next);
        if (!player.level().isClientSide()) player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.7F, 0.9F);
    }

    private static void discover(ServerPlayer hunter, GearState gear) {
        var state = Hunter.state(hunter);
        for (var mix : Mix.in(gear.essences())) {
            if (state.mixes().contains(mix)) continue;
            hunter.sendSystemMessage(Component.translatable("hunter.medievalrpg.discovered", mix.title()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        hunter.setData(ModAttachments.HUNTER, state.withMixes(Mix.in(gear.essences())));
        if (!gear.essences().isEmpty()) rpg.medievalrpg.player.Milestones.grant(hunter, "hunter_essence");
    }

    private static ResourceLocation icon(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "item/empty_slot_" + name);
    }

    /** Beside a piece. The game sets what a slot shows when it hears from the server: here only the piece counts. */
    private abstract class Part extends Work {
        Part(int row, int x, String icon) {
            super(row, x, icon(icon));
        }

        ItemStack gear() {
            return piece();
        }

        @Override
        public final void set(ItemStack stack) {}
    }

    /** An essence of a piece. */
    public final class Grafted extends Part {
        private final int place;

        Grafted(int row, int place) {
            super(row, WORK_X + place * 18, "essence");
            this.place = place;
        }

        public Prey essence() {
            var essences = HunterGear.of(piece()).essences();
            return place < essences.size() ? essences.get(place) : null;
        }

        /** The hunting level that opens it, or 0 if it is open. */
        public int locked() {
            return essence() != null || place < Hunter.state(player).slots() ? 0 : HunterState.opens(place);
        }

        private Plan plan(HunterState state, ItemStack input) {
            var plan = graft(state, piece(), input);
            return plan.possible() && essence() != null ? Plan.no("taken") : plan.possible() && locked() > 0 ? Plan.no("locked", locked()) : plan;
        }

        @Override
        public ItemStack getItem() {
            return essence() == null ? ItemStack.EMPTY : new ItemStack(HunterItems.essence(essence()));
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return Hunter.is(player) && plan(Hunter.state(player), stack).possible();
        }

        @Override
        public boolean mayPickup(Player user) {
            return essence() != null && canExtract(essence());
        }

        @Override
        public void setByPlayer(ItemStack stack, ItemStack before) {
            if (stack.isEmpty()) {
                take();
            } else if (mayPlace(stack)) {
                var next = HunterGear.of(piece()).grafted(((HunterItems.PreyItem) stack.getItem()).prey);
                change(piece(), next);
                if (player instanceof ServerPlayer hunter) discover(hunter, next);
            }
        }

        @Override
        public ItemStack remove(int amount) {
            var stack = getItem();
            if (amount <= 0 || stack.isEmpty()) return ItemStack.EMPTY;
            take();
            return stack;
        }

        private void take() {
            var essence = essence();
            if (essence == null) return;
            var material = HunterItems.material(essence);
            if (!player.hasInfiniteMaterials()) {
                player.getInventory().clearOrCountMatchingItems(stack -> stack.is(material), EXTRACTION, player.inventoryMenu.getCraftSlots());
            }
            change(piece(), HunterGear.of(piece()).without(essence));
        }
    }

    /** Always empty: the materials put in it are used up at once, only as many as the improvement asks for. */
    public final class Improve extends Part {
        Improve(int row) {
            super(row, IMPROVE_X, "improve");
        }

        @Override
        public ItemStack getItem() {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return Hunter.is(player) && takes(piece()) && improve(Hunter.state(player), piece(), stack).possible();
        }

        @Override
        public int getMaxStackSize() {
            return price(HunterGear.of(piece()).improvements().size());
        }

        /** With either button: fewer materials would do nothing. */
        @Override
        public ItemStack safeInsert(ItemStack stack, int amount) {
            return super.safeInsert(stack, stack.getCount());
        }

        @Override
        public void setByPlayer(ItemStack stack, ItemStack before) {
            if (!stack.isEmpty() && mayPlace(stack)) change(piece(), HunterGear.of(piece()).improved(((HunterItems.PreyItem) stack.getItem()).prey));
        }
    }

    /** The weapon left on the table goes back to its owner. */
    @Override
    public void removed(Player user) {
        super.removed(user);
        access.execute((level, pos) -> clearContainer(user, table));
    }
}
