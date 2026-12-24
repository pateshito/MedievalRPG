package rpg.medievalrpg.robot;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What an engineer specialises in, as gnomes have no other class to choose. It takes nothing away from what every engineer
 * can do: it improves something at three general levels and opens two things nobody else can use. The robot shows it painted on.
 */
public enum Specialty implements StringRepresentable {
    /** The weapons of the robot. */
    ARTILLERY(0xC8442E),
    /** Its tools. */
    EXCAVATION(0xE8B02C),
    /** What it withstands. */
    BULWARK(0x4C78B8),
    /** Gadgets instead of the robot. */
    INVENTION(0x58A84C);

    public static final Codec<Specialty> CODEC = StringRepresentable.fromEnum(Specialty::values);
    /** The general level of each of the three things they give; at the first one the choice opens. */
    private static final int[] LEVELS = {10, 20, 30};
    public static final int RANKS = LEVELS.length;
    /** Gears that changing to another costs. The first choice is free. */
    public static final int CHANGE = 8;

    static final double BLOWS = 0.15, WEAPON_STEAM = 0.75, SPLASH = 0.5, SPLASH_REACH = 2;
    static final double TOOL_STEAM = 0.7, TOOL_PACE = 0.75;
    static final double HULL = 1.2, SCRAP = 0.4, LAST_STAND = 0.25;
    static final int ARMOR = 2, LAST_STAND_REST = 6_000;
    static final double CRAFT = 0.2;
    /** Ticks between the rivets of the turret of an inventor, for one of anybody else. It only looks for enemies every five. */
    public static final double TURRET_PACE = 0.8;
    private final int color;

    Specialty(int color) {
        this.color = color;
    }

    /** That of {@code gnome}, whatever their level. */
    public static Optional<Specialty> of(ServerPlayer gnome) {
        return Gnomes.is(gnome) ? gnome.getData(ModAttachments.SPECIALTY) : Optional.empty();
    }

    /** How many of its three things somebody of the general {@code level} has. */
    public static int rank(int level) {
        return (int) Arrays.stream(LEVELS).filter(asked -> level >= asked).count();
    }

    /** The general level of the {@code rank}th thing, from 1. */
    public static int level(int rank) {
        return LEVELS[rank - 1];
    }

    /** How many things {@code gnome} has of this one; 0 with another. */
    public int rank(ServerPlayer gnome) {
        return of(gnome).filter(this::equals).isPresent() ? rank(ProgressionService.level(gnome)) : 0;
    }

    /** What {@code module} spends or takes with {@code rank}, for what it does without a specialty. */
    double steam(RobotModule module, int rank) {
        return this == ARTILLERY && rank >= 2 && weapon(module) ? WEAPON_STEAM : this == EXCAVATION && rank >= 1 && tool(module) ? TOOL_STEAM : 1;
    }

    double pace(RobotModule module, int rank) {
        return this == EXCAVATION && rank >= 2 && tool(module) ? TOOL_PACE : 1;
    }

    // Not sets: the modules name their specialty, and whichever of the two loads first would find the other half made.
    private static boolean weapon(RobotModule module) {
        return switch (module) {
            case IRON_FIST, STEAM_CANNON, STEAM_JET, MORTAR, SHOULDER_GUN -> true;
            default -> false;
        };
    }

    private static boolean tool(RobotModule module) {
        return switch (module) {
            case DRILL, SAW, HARVESTER, BORER -> true;
            default -> false;
        };
    }

    /** What only this specialty can use: the one that opens at its first level and the one of the second. */
    public List<Item> exclusives() {
        return switch (this) {
            case ARTILLERY -> List.of(Robots.item(RobotModule.MORTAR), Robots.item(RobotModule.SHOULDER_GUN));
            case EXCAVATION -> List.of(Robots.item(RobotModule.BORER), Robots.item(RobotModule.PROSPECTOR));
            case BULWARK -> List.of(Robots.item(RobotModule.TOWER_SHIELD), Robots.item(RobotModule.REACTIVE_PLATING));
            case INVENTION -> List.of(Gadgets.WALKING_MINE.get(), Robots.item(RobotModule.CLOCKWORK_PILOT));
        };
    }

    /** Who can use something that opens at {@code rank}. */
    public MutableComponent only(int rank) {
        return Component.translatable("specialty.medievalrpg.only", title(), level(rank));
    }

    private void open(ServerPlayer gnome, int from, int to) {
        for (int rank = from + 1; rank <= Math.min(to, exclusives().size()); rank++) {
            gnome.sendSystemMessage(Component.translatable("specialty.medievalrpg.opened", exclusives().get(rank - 1).getDescription()).withStyle(ChatFormatting.GOLD));
        }
    }

    /** Takes it for {@code gnome}, if they may and can pay for the change. */
    public static boolean choose(ServerPlayer gnome, Specialty chosen) {
        var before = gnome.getData(ModAttachments.SPECIALTY);
        if (!Gnomes.is(gnome) || before.filter(chosen::equals).isPresent()) return false;
        if (ProgressionService.level(gnome) < level(1)) {
            gnome.displayClientMessage(Component.translatable("specialty.medievalrpg.too_soon", level(1)), true);
            return false;
        }
        if (before.isPresent() && !gnome.hasInfiniteMaterials()) {
            var gear = Robots.GEAR.get();
            if (gnome.getInventory().countItem(gear) < CHANGE) {
                gnome.displayClientMessage(Component.translatable("specialty.medievalrpg.change_cost", CHANGE, gear.getDescription()), true);
                return false;
            }
            gnome.getInventory().clearOrCountMatchingItems(stack -> stack.is(gear), CHANGE, gnome.inventoryMenu.getCraftSlots());
        }
        gnome.setData(ModAttachments.SPECIALTY, Optional.of(chosen));
        gnome.sendSystemMessage(Component.translatable("specialty.medievalrpg.chosen", chosen.title()).withStyle(ChatFormatting.GOLD));
        chosen.open(gnome, 0, chosen.rank(gnome));
        gnome.playNotifySound(SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1, 0.9F);
        Milestones.grant(gnome, "engineer_specialty");
        return true;
    }

    /** Tells a gnome that has just gone up of what the new level brings. */
    public static void onLevel(ServerPlayer player, int before, int after) {
        if (!Gnomes.is(player) || rank(after) == rank(before)) return;
        var mine = of(player);
        player.sendSystemMessage((mine.isPresent() ? Component.translatable("specialty.medievalrpg.new_perk", mine.get().title(), mine.get().perk(rank(after)))
                : Component.translatable("specialty.medievalrpg.open")).withStyle(ChatFormatting.GOLD));
        mine.ifPresent(specialty -> specialty.open(player, rank(before), rank(after)));
    }

    public int color() {
        return color;
    }

    public ItemStack icon() {
        return new ItemStack(switch (this) {
            case ARTILLERY -> Robots.item(RobotModule.STEAM_CANNON);
            case EXCAVATION -> Robots.item(RobotModule.DRILL);
            case BULWARK -> Robots.item(RobotModule.IRON_PLATING);
            case INVENTION -> Gadgets.item(Gadget.JETPACK);
        });
    }

    public MutableComponent title() {
        return Component.translatable("specialty.medievalrpg." + getSerializedName());
    }

    public MutableComponent about() {
        return Component.translatable("specialty.medievalrpg." + getSerializedName() + ".about");
    }

    /** What it gives at {@code rank}, from 1. */
    public MutableComponent perk(int rank) {
        return Component.translatable("specialty.medievalrpg." + getSerializedName() + "." + rank);
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
