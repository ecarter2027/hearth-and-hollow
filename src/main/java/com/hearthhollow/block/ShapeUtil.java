package com.hearthhollow.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

public final class ShapeUtil {
    private ShapeUtil() {}

    /** Boxes in pixels, {x1, y1, z1, x2, y2, z2} each. */
    public static VoxelShape boxes(double[]... boxes) {
        VoxelShape shape = Shapes.empty();
        for (double[] b : boxes) shape = Shapes.or(shape, Block.box(b[0], b[1], b[2], b[3], b[4], b[5]));
        return shape.optimize();
    }

    /** Rotates a shape modelled facing north to every horizontal facing, matching the blockstate y rotations. */
    public static Map<Direction, VoxelShape> horizontal(VoxelShape north) {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        VoxelShape current = north;
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            map.put(dir, current);
            current = rotateClockwise(current);
        }
        return map;
    }

    /** Clockwise turns (seen from above) from north to the given facing; also the blockstate y rotation / 90. */
    public static int turns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /** 90 degrees clockwise seen from above: the north side goes to east, (x, z) -> (1 - z, x). */
    public static VoxelShape rotateClockwise(VoxelShape shape) {
        VoxelShape[] out = {Shapes.empty()};
        shape.forAllBoxes((x1, y1, z1, x2, y2, z2) ->
                out[0] = Shapes.or(out[0], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
        return out[0].optimize();
    }
}
