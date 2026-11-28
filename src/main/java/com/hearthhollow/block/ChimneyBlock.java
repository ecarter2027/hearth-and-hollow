package com.hearthhollow.block;

import com.hearthhollow.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stone chimney stack; the topmost block wears a cap, and each side reaches out to meet any solid block (or other
 * chimney) beside it. The top smokes, and smokes hard while a lit hearth, stove, campfire or furnace burns below.
 */
public class ChimneyBlock extends BaseEntityBlock {
    public static final BooleanProperty TOP = BooleanProperty.create("top");
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int SEARCH = 16;
    private static final VoxelShape CORE = ShapeUtil.boxes(new double[]{2, 0, 2, 14, 16, 14});
    private static final VoxelShape CAP = ShapeUtil.boxes(new double[]{1, 12, 1, 15, 15, 15});
    private static final Map<Direction, VoxelShape> ARMS = ShapeUtil.horizontal(ShapeUtil.boxes(new double[]{2, 0, 0, 14, 16, 2}));
    private static final Map<BlockState, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    public ChimneyBlock(Properties props) {
        super(props);
        BlockState state = stateDefinition.any().setValue(TOP, true);
        for (Direction d : SIDES) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TOP, PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = defaultBlockState().setValue(TOP, !level.getBlockState(pos.above()).is(this));
        for (Direction d : SIDES) {
            BlockPos n = pos.relative(d);
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), connects(level.getBlockState(n), level, n, d));
        }
        return state;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir == Direction.UP) return state.setValue(TOP, !neighbor.is(this));
        if (dir == Direction.DOWN) return state;
        return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir), connects(neighbor, level, neighborPos, dir));
    }

    private boolean connects(BlockState neighbor, BlockGetter level, BlockPos pos, Direction dir) {
        return neighbor.is(this) || (!neighbor.isAir() && neighbor.isFaceSturdy(level, pos, dir.getOpposite()));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.computeIfAbsent(state, s -> {
            VoxelShape shape = s.getValue(TOP) ? Shapes.or(CORE, CAP) : CORE;
            for (Direction d : SIDES) {
                if (s.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d))) shape = Shapes.or(shape, ARMS.get(d));
            }
            return shape.optimize();
        });
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        BlockState out = state;
        for (Direction d : SIDES) {
            out = out.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(rotation.rotate(d)), state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d)));
        }
        return out;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        BlockState out = state;
        for (Direction d : SIDES) {
            out = out.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(mirror.mirror(d)), state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d)));
        }
        return out;
    }

    /** Whether a lit fire sits somewhere down the flue: through this chimney stack and any open room below it. */
    boolean hasFireBelow(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos p = pos.mutable();
        for (int i = 0; i < SEARCH; i++) {
            p.move(0, -1, 0);
            BlockState below = level.getBlockState(p);
            if (HearthBlock.isLitHeatSource(below)) return true;
            if (!below.is(this) && below.isCollisionShapeFullBlock(level, p)) return false;
        }
        return false;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChimneyBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? createTickerHelper(type, ModBlockEntities.CHIMNEY.get(), ChimneyBlockEntity::clientTick) : null;
    }
}
