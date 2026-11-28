package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A three-candle iron candelabra for tables and mantels. Candles stand along the model's x axis. */
public class CandelabraBlock extends FacingShapedBlock {
    /** {offset along +x of the north model from the middle, wick height}, in pixels */
    private static final double[][] WICKS = {{-4.5, 13.5}, {0, 15.5}, {4.5, 13.5}};

    public CandelabraBlock(Properties props, VoxelShape north) {
        super(props, north);
        registerDefaultState(defaultBlockState().setValue(Candles.LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Candles.LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return Candles.placed(super.getStateForPlacement(ctx));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Candles.use(state, level, pos, player, hand);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(WATERLOGGED) || !state.getValue(Candles.LIT)) return;
        Direction right = state.getValue(FACING).getClockWise();
        double sink = state.getOffset(level, pos).y;   // resting on a low table
        for (double[] w : WICKS) {
            double x = pos.getX() + 0.5 + right.getStepX() * w[0] / 16.0;
            double z = pos.getZ() + 0.5 + right.getStepZ() * w[0] / 16.0;
            level.addParticle(ParticleTypes.SMALL_FLAME, x, pos.getY() + sink + (w[1] + 0.5) / 16.0, z, 0, 0, 0);
            if (random.nextInt(6) == 0) level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + sink + (w[1] + 1) / 16.0, z, 0, 0, 0);
        }
    }
}
