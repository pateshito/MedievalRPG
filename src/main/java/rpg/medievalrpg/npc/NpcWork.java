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
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.village.StarterSettlement;

final class NpcWork {
    private static final String NEXT_TASK = "medievalrpg:next_work";
    private static final int TOOL_IRON = 3;
    private static final int POUCH_LEATHER = 1;
    private static final int POUCH_STRING = 2;

    private NpcWork() {}

    static BlockPos work(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        BlockPos station = resident.work;
        if (station == null || !level.hasChunkAt(station)) return station;
        if (resident.role.equals("smithy")) {
            if (station.closerToCenterThan(villager.position(), 3.5)
                    && level.getBlockState(station).is(Blocks.SMITHING_TABLE)) {
                forge(level, villager);
            }
        } else if (resident.role.equals("market")) {
            if (station.closerToCenterThan(villager.position(), 3.5) && level.getBlockState(station).is(Blocks.BARREL)) {
                sew(level, villager);
            }
        } else if (resident.role.equals("farm") && level.getBlockState(station).is(Blocks.COMPOSTER)
                && EventHooks.canEntityGrief(level, villager)) {
            return farm(level, resident, villager);
        }
        return station;
    }

    private static void forge(ServerLevel level, Villager villager) {
        if (!ready(level, villager)) return;
        var inventory = villager.getInventory();
        var tool = new ItemStack(Items.IRON_PICKAXE);
        if (inventory.countItem(Items.IRON_INGOT) < TOOL_IRON || inventory.countItem(Items.COAL) < 1
                || !inventory.canAddItem(tool)) return;
        inventory.removeItemType(Items.IRON_INGOT, TOOL_IRON);
        inventory.removeItemType(Items.COAL, 1);
        inventory.addItem(tool);
        villager.getPersistentData().putLong(NEXT_TASK, level.getGameTime() + 600);
        villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    private static void sew(ServerLevel level, Villager villager) {
        if (!ready(level, villager)) return;
        var inventory = villager.getInventory();
        var pouch = new ItemStack(ModItems.coinPouch());
        if (inventory.countItem(Items.LEATHER) < POUCH_LEATHER || inventory.countItem(Items.STRING) < POUCH_STRING
                || !inventory.canAddItem(pouch)) return;
        inventory.removeItemType(Items.LEATHER, POUCH_LEATHER);
        inventory.removeItemType(Items.STRING, POUCH_STRING);
        inventory.addItem(pouch);
        villager.getPersistentData().putLong(NEXT_TASK, level.getGameTime() + 1_200);
        villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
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
        if (!item.is(Items.COAL) && !item.is(Items.IRON_INGOT)) return false;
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
