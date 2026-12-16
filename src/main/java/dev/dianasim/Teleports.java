package dev.dianasim;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Where the Aspect of the Void lands. The block rules are the ones Odin's etherwarp guess uses. */
public final class Teleports {
    private static final double STEP = 0.1;
    private static final double EYE_HEIGHT = 1.62;

    private Teleports() {}

    /**
     * Etherwarp: onto the first block in the look that isn't passable, if there is room on it.
     *
     * @return where the feet go, or null when it fails
     */
    public static Vec3 ether(BlockGetter level, Vec3 eye, Vec3 look, double range) {
        BlockPos hit = BlockGetter.traverseBlocks(eye, eye.add(look.scale(range)), level,
            (blocks, pos) -> isPassable(blocks.getBlockState(pos)) ? null : pos.immutable(), blocks -> null);
        if (hit == null) return null;
        BlockPos feet = hit.above(standOffset(level.getBlockState(hit)));
        if (obstructs(level.getBlockState(feet)) || obstructs(level.getBlockState(feet.above()))) return null;
        return new Vec3(feet.getX() + 0.5, feet.getY() + 0.05, feet.getZ() + 0.5);
    }

    /**
     * Instant transmission: as far along the look as there is room to stand, up to the range. It always
     * ends in the middle of a block, at a whole height.
     *
     * @return where the feet go, or null when there are blocks right in front
     */
    public static Vec3 instant(BlockGetter level, Vec3 eye, Vec3 look, double range) {
        Vec3 best = null;
        for (double gone = STEP; gone <= range + STEP / 2; gone += STEP) {
            Vec3 point = eye.add(look.scale(gone));
            if (!isPassable(level.getBlockState(BlockPos.containing(point)))) break;
            // Looking down at the ground, the body would be in it: stand on the block the look is in then.
            Vec3 feet = onBlock(point.subtract(0, EYE_HEIGHT, 0));
            if (!hasRoom(level, feet)) feet = onBlock(point);
            if (hasRoom(level, feet) && gone >= 1) best = feet;
        }
        return best;
    }

    private static Vec3 onBlock(Vec3 point) {
        return Vec3.atBottomCenterOf(BlockPos.containing(point));
    }

    private static boolean hasRoom(BlockGetter level, Vec3 feet) {
        BlockPos pos = BlockPos.containing(feet);
        return isPassable(level.getBlockState(pos)) && isPassable(level.getBlockState(pos.above()));
    }

    private static boolean isPassable(BlockState state) {
        Block block = state.getBlock();
        if (hasNoHitbox(block)) return false;
        return switch (block) {
            case ButtonBlock b -> true;
            case SkullBlock b -> true;
            case WallSkullBlock b -> true;
            case LadderBlock b -> true;
            case FlowerPotBlock b -> true;
            case PistonHeadBlock b -> true;
            case LeverBlock b -> true;
            case ComparatorBlock b -> true;
            case RepeaterBlock b -> true;
            case RedstoneTorchBlock b -> true;
            default -> shape(state).isEmpty();
        };
    }

    /** Nothing to collide with, and still something to land on. */
    private static boolean hasNoHitbox(Block block) {
        return block instanceof SignBlock || block instanceof AbstractBannerBlock || block instanceof TripWireHookBlock
            || block instanceof BasePressurePlateBlock;
    }

    private static boolean obstructs(BlockState state) {
        Block block = state.getBlock();
        boolean blocksFeet = block instanceof SkullBlock || block instanceof WallSkullBlock || block instanceof ComparatorBlock
            || block instanceof RepeaterBlock || block instanceof FlowerPotBlock || block instanceof LadderBlock;
        return blocksFeet || !isPassable(state) && !hasNoHitbox(block);
    }

    /** Fences and walls reach into the block above them, so the feet go two up. */
    private static int standOffset(BlockState state) {
        VoxelShape shape = shape(state);
        return shape.isEmpty() ? 1 : Math.max(1, (int) Math.ceil(shape.max(Direction.Axis.Y)));
    }

    private static VoxelShape shape(BlockState state) {
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
}
