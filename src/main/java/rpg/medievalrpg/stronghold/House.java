package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.List;

/**
 * Where somebody of the dark capital lives, or works if {@code role} is a trade of the villages and not a home. The door is on the
 * ground just outside the wall, {@code front} is the way it looks, and {@code from} and {@code to} are the corners of the walls.
 */
public record House(String role, Faction faction, BlockPos door, Direction front, BlockPos station, List<BlockPos> beds, BlockPos from, BlockPos to) {}
