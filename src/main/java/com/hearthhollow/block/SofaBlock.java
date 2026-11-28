package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A sofa seat. Sofas side by side facing the same way join into one long sofa: only the two ends keep their arms.
 * LEFT is the end with its arm on the model's -x side (the sitter's left), joined to the next seat on +x.
 */
public class SofaBlock extends SeatBlock {
    public enum Part implements StringRepresentable {
        SINGLE, LEFT, MIDDLE, RIGHT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase();
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    public SofaBlock(Properties props, VoxelShape north, double seatPixels) {
        super(props, north, seatPixels);
        registerDefaultState(defaultBlockState().setValue(PART, Part.SINGLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return withPart(super.getStateForPlacement(ctx), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        BlockState s = super.updateShape(state, dir, neighbor, level, pos, neighborPos);
        return dir.getAxis().isHorizontal() ? withPart(s, level, pos) : s;
    }

    /** Mirrored, the arm that was on the sitter's left ends up on their right. */
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        BlockState s = super.mirror(state, mirror);
        if (mirror == Mirror.NONE) return s;
        Part p = s.getValue(PART);
        return s.setValue(PART, p == Part.LEFT ? Part.RIGHT : p == Part.RIGHT ? Part.LEFT : p);
    }

    private BlockState withPart(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        boolean plus = joins(level.getBlockState(pos.relative(facing.getClockWise())), facing);
        boolean minus = joins(level.getBlockState(pos.relative(facing.getCounterClockWise())), facing);
        Part part = plus && minus ? Part.MIDDLE : plus ? Part.LEFT : minus ? Part.RIGHT : Part.SINGLE;
        return state.setValue(PART, part);
    }

    private static boolean joins(BlockState other, Direction facing) {
        return other.getBlock() instanceof SofaBlock && other.getValue(FACING) == facing;
    }
}
