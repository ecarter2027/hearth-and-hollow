package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * A window that grows with its neighbours. Windows of the same kind facing the same way that fill a rectangle up to
 * 3x3 in their wall become one window of that size: square groups make a big round (or octagonal) window, tall ones an
 * arched window, wide ones a rounded "stadium" window. GW x GH is the group's size, GX/GY this block's place in it
 * (GX along the facing's clockwise side, i.e. +x of the north-facing model). Anything that isn't a clean rectangle
 * falls back to single windows.
 */
public class ConnectedWindowBlock extends FacingShapedBlock {
    public static final IntegerProperty GW = IntegerProperty.create("gw", 1, 3);
    public static final IntegerProperty GH = IntegerProperty.create("gh", 1, 3);
    public static final IntegerProperty GX = IntegerProperty.create("gx", 0, 2);
    public static final IntegerProperty GY = IntegerProperty.create("gy", 0, 2);
    private static final int MAX = 3;

    public ConnectedWindowBlock(Properties props, VoxelShape north) {
        super(props, north);
        registerDefaultState(defaultBlockState().setValue(GW, 1).setValue(GH, 1).setValue(GX, 0).setValue(GY, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(GW, GH, GX, GY);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return group(super.getStateForPlacement(ctx), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return group(super.updateShape(state, dir, neighbor, level, pos, neighborPos), level, pos);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        BlockState s = super.mirror(state, mirror);
        return s.setValue(GX, s.getValue(GW) - 1 - s.getValue(GX));
    }

    /** Works out this block's group from the windows around it (only their kind and facing, so it is order-free). */
    private BlockState group(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        Direction right = facing.getClockWise();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(pos);
        queue.add(pos);
        int uMin = 0, uMax = 0, vMin = 0, vMax = 0;
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (BlockPos n : new BlockPos[]{p.relative(right), p.relative(right.getOpposite()), p.above(), p.below()}) {
                if (seen.contains(n)) continue;
                BlockState s = level.getBlockState(n);
                if (!s.is(this) || s.getValue(FACING) != facing) continue;
                seen.add(n);
                if (seen.size() > MAX * MAX) return single(state);
                queue.add(n);
                int u = (n.getX() - pos.getX()) * right.getStepX() + (n.getZ() - pos.getZ()) * right.getStepZ();
                int v = n.getY() - pos.getY();
                uMin = Math.min(uMin, u);
                uMax = Math.max(uMax, u);
                vMin = Math.min(vMin, v);
                vMax = Math.max(vMax, v);
            }
        }
        int w = uMax - uMin + 1, h = vMax - vMin + 1;
        if (w > MAX || h > MAX || seen.size() != w * h) return single(state);
        return state.setValue(GW, w).setValue(GH, h).setValue(GX, -uMin).setValue(GY, -vMin);
    }

    private static BlockState single(BlockState state) {
        return state.setValue(GW, 1).setValue(GH, 1).setValue(GX, 0).setValue(GY, 0);
    }
}
