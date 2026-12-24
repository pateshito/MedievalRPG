package rpg.medievalrpg.rune;

import com.mojang.datafixers.util.Pair;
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
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.bench.BenchMenu;
import rpg.medievalrpg.player.Milestones;

/**
 * The bench of the dwarves: beside each piece of armour, its runes. After the armour there is a row for a weapon or a tool,
 * which is only on the forge while it is open.
 */
public final class RuneForgeMenu extends BenchMenu {
    /** The row of the weapon or tool, and the runes that fit in a piece at the highest level. */
    public static final int HELD = PIECES.length, RUNES = 3;
    /** Runestones that taking a rune out costs. */
    public static final int EXTRACTION = 1;
    private static final ResourceLocation SWORD = ResourceLocation.withDefaultNamespace("item/empty_slot_sword");
    private static final ResourceLocation RUNE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "item/empty_slot_rune");
    private final SimpleContainer table = new SimpleContainer(1);

    public RuneForgeMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public RuneForgeMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(RuneItems.MENU.get(), id, inventory, access, HELD + 1);
        addSlot(new Slot(table, 0, PIECE_X, TOP + HELD * STEP) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                var kinds = Rune.kinds(stack);
                return kinds.contains(Rune.Kind.WEAPON) || kinds.contains(Rune.Kind.TOOL);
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
        for (int row = 0; row <= HELD; row++) for (int place = 0; place < RUNES; place++) addSlot(new Engraved(row, place));
        addInventory(inventory);
    }

    /** The slot of a rune of a piece. */
    public static int slot(int row, int place) {
        return HELD + 1 + row * RUNES + place;
    }

    @Override
    public boolean takes(ItemStack piece) {
        return !Rune.kinds(piece).isEmpty();
    }

    @Override
    protected Block block() {
        return RuneItems.FORGE.get();
    }

    /** Only pieces: which one a rune is for has to be chosen. */
    @Override
    protected int quick() {
        return HELD + 1;
    }

    /** What would happen on putting something beside a piece: {@code text} says what, or why it cannot be. */
    public record Plan(boolean possible, Component text) {
        private static Plan no(String reason, Object... with) {
            return new Plan(false, Component.translatable("rune.medievalrpg.forge." + reason, with));
        }
    }

    /** What would happen on putting {@code input} in {@code slot}. */
    public Plan plan(Slot slot, ItemStack input) {
        return slot instanceof Engraved engraved ? engraved.plan(input) : Plan.no("wants_rune");
    }

    /** Whether the player carries enough to take a rune out. */
    public boolean canExtract() {
        return player.hasInfiniteMaterials() || player.getInventory().countItem(RuneItems.RUNESTONE.get()) >= EXTRACTION;
    }

    private void ring(float pitch) {
        if (!player.level().isClientSide()) player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5F, pitch);
    }

    /** A rune of a piece. The game sets what a slot shows when it hears from the server: here only the piece counts. */
    public final class Engraved extends Work {
        private final int place;

        Engraved(int row, int place) {
            super(row, WORK_X + place * 18, RUNE);
            this.place = place;
        }

        @Nullable
        public Rune rune() {
            var runes = RuneSmith.runes(piece());
            return place < runes.size() ? runes.get(place) : null;
        }

        /** The forging level that opens it, or 0 if it is open. */
        public int locked() {
            return rune() != null || place < RuneSmith.state(player).slots() ? 0 : ForgeState.opens(place);
        }

        private Plan plan(ItemStack input) {
            if (!(input.getItem() instanceof RuneItems.RuneItem item)) return Plan.no("wants_rune");
            var rune = item.rune;
            var state = RuneSmith.state(player);
            if (rune() != null) return Plan.no("taken");
            if (locked() > 0) return Plan.no("locked", locked());
            if (rune.level() > state.level()) return Plan.no("needs_level", rune.level());
            if (!rune.canGoIn(piece())) return Plan.no("does_not_fit", rune.places());
            if (RuneSmith.runes(piece()).contains(rune)) return Plan.no("same_rune");
            return new Plan(true, Component.translatable("rune.medievalrpg.forge.engrave", rune.title(), rune.effect()));
        }

        @Override
        public ItemStack getItem() {
            return rune() == null ? ItemStack.EMPTY : new ItemStack(RuneItems.rune(rune()));
        }

        @Override
        public void set(ItemStack stack) {}

        @Override
        public boolean mayPlace(ItemStack stack) {
            return RuneSmith.is(player) && takes(piece()) && plan(stack).possible();
        }

        @Override
        public boolean mayPickup(Player user) {
            return rune() != null && canExtract();
        }

        @Override
        public void setByPlayer(ItemStack stack, ItemStack before) {
            if (stack.isEmpty()) {
                take();
            } else if (mayPlace(stack)) {
                var rune = ((RuneItems.RuneItem) stack.getItem()).rune;
                RuneSmith.engrave(piece(), rune);
                ring(1.1F);
                if (player instanceof ServerPlayer dwarf) {
                    RuneSmith.learn(dwarf, RuneSmith.state(dwarf).engraved(rune));
                    Milestones.grant(dwarf, "rune_engraved");
                }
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
            var rune = rune();
            if (rune == null) return;
            if (!player.hasInfiniteMaterials()) {
                player.getInventory().clearOrCountMatchingItems(stack -> stack.is(RuneItems.RUNESTONE.get()), EXTRACTION, player.inventoryMenu.getCraftSlots());
            }
            RuneSmith.erase(piece(), rune);
            ring(0.8F);
        }
    }

    /** The thing left on the forge goes back to its owner. */
    @Override
    public void removed(Player user) {
        super.removed(user);
        access.execute((level, pos) -> clearContainer(user, table));
    }
}
