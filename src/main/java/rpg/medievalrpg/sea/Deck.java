package rpg.medievalrpg.sea;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.party.Parties;

/** What is done with the hands on a ship: its wheel, its guns, its hold, its sails and its planks. */
public final class Deck {
    /** How far one reaches. */
    public static final double REACH = 6.5;
    private static final float PLANK = 6;

    private Deck() {}

    /** Whether {@code player} commands {@code ship}: it is theirs, or that of somebody of their group. */
    public static boolean commands(ServerPlayer player, Ship ship) {
        if (ship.hull() == null || ship.hull().owner == null) return false;
        if (ship.hull().owner.equals(player.getUUID())) return true;
        var owner = player.server.getPlayerList().getPlayer(ship.hull().owner);
        return owner != null && Parties.together(player, owner);
    }

    public static void use(ServerPlayer player, Ship ship, BlockPos at, InteractionHand hand) {
        var state = ship.shape().at(at);
        // The sails that are taken in are not there for the server.
        if (state == null || ship.sinking() >= 0 || !player.isAlive() || player.isSpectator() || player.isPassenger()) return;
        if (player.getEyePosition().distanceTo(ship.toWorld(new Vec3(at.getX(), at.getY() + 0.5, at.getZ()))) > REACH + 3) return;
        var held = player.getItemInHand(hand);
        boolean aboard = ship.carries(player), mine = commands(player, ship);
        if (held.is(ItemTags.PLANKS) && !ship.pirate()) {
            if (ship.health() >= ship.most()) {
                player.displayClientMessage(Component.translatable("ship.medievalrpg.sound"), true);
                if (aboard) return;
            } else {
                ship.mend(PLANK);
                held.consume(1, player);
                var spot = ship.toWorld(new Vec3(at.getX(), at.getY() + 0.5, at.getZ()));
                player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, spot.x, spot.y, spot.z, 5, 0.5, 0.5, 0.5, 0);
                ship.playSound(SoundEvents.WOOD_PLACE, 1.5F, 1);
                player.displayClientMessage(Component.translatable("ship.medievalrpg.mended", (int) ship.health(), (int) ship.most()), true);
                return;
            }
        }
        if (!aboard) {
            climb(player, ship);
            return;
        }
        if (state.is(SeaThings.CANNON.get())) {
            if (ship.pirate() && !(ship.crew != null && ship.crew.beaten())) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.guns"), true);
            else if (!Gunnery.fire(player, ship)) player.displayClientMessage(Component.translatable("ship.medievalrpg.loading"), true);
        } else if (state.is(SeaThings.WHEEL.get())) {
            if (!mine) player.displayClientMessage(Component.translatable("ship.medievalrpg.not_yours"), true);
            else if (held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME)) {
                ship.hull().name = name(held.getHoverName().getString());
                held.consume(1, player);
                ship.refresh();
                player.displayClientMessage(Component.translatable("ship.medievalrpg.named", ship.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
            } else if (!ship.getPassengers().isEmpty()) player.displayClientMessage(Component.translatable("ship.medievalrpg.taken"), true);
            else player.startRiding(ship);
        } else if (state.is(Blocks.BARREL)) {
            if (ship.pirate() ? ship.crew != null && !ship.crew.beaten() : !mine) player.displayClientMessage(Component.translatable(ship.pirate() ? "ship.medievalrpg.pirates.hold" : "ship.medievalrpg.not_yours"), true);
            else open(player, ship);
        } else if (held.getItem() instanceof DyeItem dye && state.is(BlockTags.WOOL) && mine && ship.cloth() != dye.getDyeColor()) {
            ship.hull().cloth = dye.getDyeColor();
            held.consume(1, player);
            ship.refresh();
            ship.playSound(SoundEvents.DYE_USE, 1.5F, 1);
        }
    }

    public static String name(String typed) {
        var name = net.minecraft.util.StringUtil.filterText(typed).strip();
        return name.length() > 28 ? name.substring(0, 28) : name;
    }

    private static void open(ServerPlayer player, Ship ship) {
        var hold = ship.hull().hold;
        int rows = hold.getContainerSize() / 9;
        var type = rows == 6 ? MenuType.GENERIC_9x6 : rows == 4 ? MenuType.GENERIC_9x4 : MenuType.GENERIC_9x3;
        ship.playSound(SoundEvents.BARREL_OPEN, 1, 1);
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new ChestMenu(type, id, inventory, hold, rows) {
            @Override
            public boolean stillValid(Player opener) {
                return !ship.isRemoved() && ship.sinking() < 0 && ship.near(opener.position(), 4);
            }
        }, Component.translatable("ship.medievalrpg.hold", ship.getDisplayName())));
    }

    /** Up onto the deck, from the water or from a boat. */
    static void climb(ServerPlayer player, Ship ship) {
        var local = ship.toLocal(player.position());
        var best = ship.stand();
        double least = Double.MAX_VALUE;
        for (var spot : ship.shape().plan.crew()) {
            if (spot.getY() > ship.shape().plan.deck() + 2) continue;
            var at = new Vec3(spot.getX(), spot.getY(), spot.getZ());
            double far = at.distanceToSqr(local);
            if (far < least) {
                least = far;
                best = at;
            }
        }
        var to = ship.toWorld(best.add(0, 0.15, 0));
        player.stopRiding();
        player.teleportTo(player.serverLevel(), to.x, to.y, to.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        ship.playSound(SoundEvents.LADDER_STEP, 1.5F, 0.8F);
    }
}
