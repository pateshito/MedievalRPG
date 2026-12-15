package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.event.EventHooks;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.village.StarterSettlement;

final class NpcWork {
    private static final String NEXT_TASK = "medievalrpg:next_work";

    private NpcWork() {}

    /** Roles that live and work in their building and never leave its plot. Guards patrol, so they are not here. */
    static final java.util.Set<String> CONFINED_ROLES = java.util.Set.of("smithy", "farm", "market", "inn", "guild",
            "town_hall", "storehouse", NpcRoles.INSTRUCTOR);
    private static final int LEGACY_AREA_RADIUS = 7;

    static boolean confined(NpcPopulation.Resident resident) {
        return resident.work != null && CONFINED_ROLES.contains(resident.role);
    }

    /** The building's plot, or a square around the station for residents registered before plots were stored. */
    static int[] area(NpcPopulation.Resident resident) {
        if (resident.workArea != null) return resident.workArea;
        var work = resident.work;
        return new int[]{work.getX() - LEGACY_AREA_RADIUS, work.getZ() - LEGACY_AREA_RADIUS,
                work.getX() + LEGACY_AREA_RADIUS, work.getZ() + LEGACY_AREA_RADIUS};
    }

    static boolean inside(NpcPopulation.Resident resident, BlockPos pos) {
        var area = area(resident);
        return pos.getX() >= area[0] && pos.getZ() >= area[1] && pos.getX() <= area[2] && pos.getZ() <= area[3];
    }

    /** Cancels walks that leave the plot and sends a worker found outside back to its station. */
    static boolean confine(NpcPopulation.Resident resident, Villager villager) {
        if (!confined(resident) || villager.isPassenger() || villager.isLeashed()) return false;
        var brain = villager.getBrain();
        var walk = brain.getMemory(MemoryModuleType.WALK_TARGET);
        boolean changed = false;
        if (walk.isPresent() && !inside(resident, walk.get().getTarget().currentBlockPosition())) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            brain.eraseMemory(MemoryModuleType.PATH);
            changed = true;
        }
        if (!inside(resident, villager.blockPosition()) && brain.getMemory(MemoryModuleType.WALK_TARGET).isEmpty()) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(resident.work, 0.6F, 1));
            changed = true;
        }
        return changed;
    }

    static BlockPos work(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        BlockPos station = resident.work;
        if (station == null || !level.hasChunkAt(station)) return station;
        if (resident.role.equals("farm")) {
            if (!level.getBlockState(station).is(Blocks.COMPOSTER)) return station;
            var target = EventHooks.canEntityGrief(level, villager) ? farm(level, resident, villager) : station;
            if (target.equals(station) && station.closerToCenterThan(villager.position(), 3.5)) {
                produce(level, resident, villager);
            }
            return target;
        }
        if (station.closerToCenterThan(villager.position(), 3.5) && stationReady(level, resident.role, station)) {
            produce(level, resident, villager);
        }
        return station;
    }

    private static boolean stationReady(ServerLevel level, String role, BlockPos station) {
        return switch (role) {
            case "smithy" -> level.getBlockState(station).is(Blocks.SMITHING_TABLE);
            case "market" -> level.getBlockState(station).is(Blocks.BARREL);
            default -> true;
        };
    }

    /** Runs the first recipe of the resident's shop that has its inputs, space for the output and room in its stock. */
    static boolean produce(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        var shop = NpcTrade.catalog().shops().get(resident.role);
        if (shop == null || !ready(level, villager)) return false;
        var inventory = villager.getInventory();
        for (var recipe : shop.production()) {
            var output = new ItemStack(recipe.output().resolve(), recipe.output().count());
            if (inventory.countItem(output.getItem()) + output.getCount() > recipe.maxStock()) continue;
            boolean stocked = recipe.inputs().stream()
                    .allMatch(input -> inventory.countItem(input.resolve()) >= input.count());
            if (!stocked) continue;
            var simulated = NonNullList.withSize(inventory.getContainerSize(), ItemStack.EMPTY);
            for (int slot = 0; slot < simulated.size(); slot++) simulated.set(slot, inventory.getItem(slot).copy());
            for (var input : recipe.inputs()) take(simulated, input.resolve(), input.count());
            if (!Wallet.insert(simulated, output.copy())) continue;
            for (var input : recipe.inputs()) inventory.removeItemType(input.resolve(), input.count());
            Wallet.insert(inventory.getItems(), output);
            inventory.setChanged();
            villager.getPersistentData().putLong(NEXT_TASK, level.getGameTime() + recipe.ticks());
            villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private static void take(NonNullList<ItemStack> items, net.minecraft.world.item.Item item, int count) {
        for (var stack : items) {
            if (count == 0) return;
            if (stack.is(item)) {
                int taken = Math.min(count, stack.getCount());
                stack.shrink(taken);
                count -= taken;
            }
        }
    }

    private static BlockPos farm(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        if (resident.cropPositions == null) {
            resident.cropPositions = StarterSettlement.farmCrops(level, resident.village, resident.work);
        }
        if (!ready(level, villager)) return resident.work;
        var inventory = villager.getInventory();
        var wheat = new ItemStack(Items.WHEAT);
        if (!inventory.canAddItem(wheat)) return resident.work;
        BlockPos closest = null;
        double nearest = Double.MAX_VALUE;
        for (var crop : resident.cropPositions) {
            if (!level.hasChunkAt(crop) || !level.getBlockState(crop.below()).is(Blocks.FARMLAND)) continue;
            var cropState = level.getBlockState(crop);
            if (!cropState.is(Blocks.WHEAT) || !((CropBlock) Blocks.WHEAT).isMaxAge(cropState)) continue;
            double distance = villager.distanceToSqr(crop.getX() + 0.5, crop.getY(), crop.getZ() + 0.5);
            if (distance < nearest) {
                closest = crop;
                nearest = distance;
            }
        }
        if (closest == null) return resident.work;
        if (nearest <= 9 && level.setBlockAndUpdate(closest, Blocks.WHEAT.defaultBlockState())) {
            // Replant the seed from this harvest and store one unit of wheat.
            inventory.addItem(wheat);
            villager.getPersistentData().putLong(NEXT_TASK, level.getGameTime() + 100);
            villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        return closest;
    }

    private static boolean ready(ServerLevel level, Villager villager) {
        return level.getGameTime() >= villager.getPersistentData().getLong(NEXT_TASK);
    }

    static boolean offerMaterial(ServerPlayer player, Villager villager) {
        var item = player.getMainHandItem();
        if (!item.is(Items.COAL) && !item.is(Items.IRON_INGOT) && !item.is(Items.FLINT)) return false;
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        if (resident == null || !resident.adult() || !resident.role.equals("smithy")) return false;
        var material = item.copyWithCount(1);
        if (!villager.getInventory().addItem(material).isEmpty()) {
            player.displayClientMessage(Component.translatable("work.medievalrpg.full"), true);
        } else {
            if (!player.getAbilities().instabuild) item.shrink(1);
            player.displayClientMessage(Component.translatable("work.medievalrpg.delivered", material.getHoverName()), true);
        }
        return true;
    }
}
