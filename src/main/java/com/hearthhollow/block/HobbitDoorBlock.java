package com.hearthhollow.block;

import com.hearthhollow.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * A 3x3 round or octagonal door. Every cell is this block (X = column along the door's +x as modelled facing north,
 * Y = row); the bottom middle cell (x=1, y=0) is the controller: it holds the block entity that draws the swinging leaf
 * and is the only cell that drops the item. The frame of each cell is an ordinary block model.
 */
public class HobbitDoorBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty X = IntegerProperty.create("x", 0, 2);
    public static final IntegerProperty Y = IntegerProperty.create("y", 0, 2);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** LEFT: hinged on column 0's side, RIGHT: on column 2's side. */
    public static final EnumProperty<DoorHingeSide> HINGE = BlockStateProperties.DOOR_HINGE;

    private static final Map<String, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    private final HobbitDoorShape shape;

    public HobbitDoorBlock(HobbitDoorShape shape, Properties props) {
        super(props);
        this.shape = shape;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(X, 1).setValue(Y, 0)
                .setValue(OPEN, false).setValue(POWERED, false).setValue(HINGE, DoorHingeSide.LEFT));
    }

    public HobbitDoorShape doorShape() {
        return shape;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, X, Y, OPEN, POWERED, HINGE);
    }

    /** The direction of increasing X: +x of the north-facing model, turned with the door. */
    public static Direction right(Direction facing) {
        return facing.getClockWise();
    }

    public static BlockPos origin(BlockState state, BlockPos pos) {
        return pos.relative(right(state.getValue(FACING)), 1 - state.getValue(X)).below(state.getValue(Y));
    }

    private static BlockPos part(BlockPos origin, Direction facing, int x, int y) {
        return origin.relative(right(facing), x - 1).above(y);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        BlockPos origin = ctx.getClickedPos();
        boolean powered = false;
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                BlockPos p = part(origin, facing, x, y);
                if (p.getY() >= level.getMaxBuildHeight() || !level.getBlockState(p).canBeReplaced(ctx)) return null;
                powered |= level.hasNeighborSignal(p);
            }
        }
        // like vanilla doors, the hinge goes on the side of the block you clicked
        Direction right = right(facing);
        Vec3 hit = ctx.getClickLocation();
        double along = (hit.x - (origin.getX() + 0.5)) * right.getStepX() + (hit.z - (origin.getZ() + 0.5)) * right.getStepZ();
        return defaultBlockState().setValue(FACING, facing).setValue(HINGE, along > 0 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT)
                .setValue(OPEN, powered).setValue(POWERED, powered);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        Direction facing = state.getValue(FACING);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                if (x == 1 && y == 0) continue;
                level.setBlock(part(pos, facing, x, y), state.setValue(X, x).setValue(Y, y), 3);
            }
        }
    }

    private boolean isPartOf(BlockState other, Direction facing, int x, int y) {
        return other.is(this) && other.getValue(FACING) == facing && other.getValue(X) == x && other.getValue(Y) == y;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            Direction facing = state.getValue(FACING);
            BlockPos origin = origin(state, pos);
            for (int x = 0; x < 3; x++) {
                for (int y = 0; y < 3; y++) {
                    BlockPos p = part(origin, facing, x, y);
                    if (!p.equals(pos) && isPartOf(level.getBlockState(p), facing, x, y)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 35);
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // Only the controller has loot, so breaking any other cell breaks the controller (dropping the door) first.
        if (!level.isClientSide && !player.isCreative() && (state.getValue(X) != 1 || state.getValue(Y) != 0)) {
            BlockPos origin = origin(state, pos);
            if (isPartOf(level.getBlockState(origin), state.getValue(FACING), 1, 0)) level.destroyBlock(origin, true, player);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            boolean open = !state.getValue(OPEN);
            setAll(level, state, pos, s -> s.setValue(OPEN, open));
            playSound(level, origin(state, pos), open);
            level.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        if (level.isClientSide) return;
        Direction facing = state.getValue(FACING);
        BlockPos origin = origin(state, pos);
        boolean powered = false;
        for (int x = 0; x < 3 && !powered; x++) {
            for (int y = 0; y < 3 && !powered; y++) powered = level.hasNeighborSignal(part(origin, facing, x, y));
        }
        if (powered != state.getValue(POWERED)) {
            boolean p = powered;
            if (state.getValue(OPEN) != powered) {
                playSound(level, origin, powered);
                level.gameEvent(null, powered ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
            }
            setAll(level, state, pos, s -> s.setValue(POWERED, p).setValue(OPEN, p));
        }
    }

    private void setAll(Level level, BlockState state, BlockPos pos, UnaryOperator<BlockState> change) {
        Direction facing = state.getValue(FACING);
        BlockPos origin = origin(state, pos);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                BlockPos p = part(origin, facing, x, y);
                BlockState s = level.getBlockState(p);
                if (isPartOf(s, facing, x, y)) level.setBlock(p, change.apply(s), 10);
            }
        }
    }

    private static void playSound(Level level, BlockPos origin, boolean open) {
        level.playSound(null, origin.above(), open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
                SoundSource.BLOCKS, 1.0F, 0.7F + level.random.nextFloat() * 0.1F);
    }

    /** Outline (what you click): always includes the doorway, so an open door can be shut by clicking where it was. */
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shape(state, false);
    }

    /** Collision: an open door leaves the doorway clear to walk through. */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shape(state, state.getValue(OPEN));
    }

    private VoxelShape shape(BlockState state, boolean open) {
        Direction facing = state.getValue(FACING);
        int x = state.getValue(X), y = state.getValue(Y);
        return SHAPES.computeIfAbsent(shape + "/" + facing + "/" + x + "/" + y + "/" + open, k -> {
            VoxelShape s = buildShape(x, y, open);
            for (int i = 0; i < ShapeUtil.turns(facing); i++) s = ShapeUtil.rotateClockwise(s);
            return s;
        });
    }

    /** The cell's shape facing north: the frame is solid through the whole depth, the closed leaf fills z 13..16. */
    private VoxelShape buildShape(int cx, int cy, boolean open) {
        VoxelShape out = Shapes.empty();
        for (int v = 0; v < 16; v++) {
            int u = 0;
            while (u < 16) {
                int region = shape.region(cx * 16 + u, cy * 16 + v);
                int start = u;
                while (u < 16 && shape.region(cx * 16 + u, cy * 16 + v) == region) u++;
                if (region != HobbitDoorShape.OPENING) {
                    out = Shapes.or(out, Block.box(start, v, 0, u, v + 1, 16));
                } else if (!open) {
                    out = Shapes.or(out, Block.box(start, v, 13, u, v + 1, 16));
                }
            }
        }
        return out.optimize();
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    /** A mirrored door faces the mirrored way and its columns run the other way along it, hinge included. */
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(X, 2 - state.getValue(X))
                .setValue(HINGE, state.getValue(HINGE) == DoorHingeSide.LEFT ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return (type == PathComputationType.LAND || type == PathComputationType.AIR) && state.getValue(OPEN);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(X) == 1 && state.getValue(Y) == 0 ? new HobbitDoorBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, ModBlockEntities.HOBBIT_DOOR.get(), HobbitDoorBlockEntity::clientTick) : null;
    }
}
