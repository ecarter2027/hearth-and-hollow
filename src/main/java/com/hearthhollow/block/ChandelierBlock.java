package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An iron candle chandelier hung from the ceiling on a short chain: four candles round a ring and one in the middle. */
public class ChandelierBlock extends HangingBlock {
    /** {x, wick y, z} of each candle flame, in pixels. */
    private static final double[][] WICKS = {{3, 7.5, 8}, {13, 7.5, 8}, {8, 7.5, 3}, {8, 7.5, 13}, {8, 9.5, 8}};

    public ChandelierBlock(Properties props, VoxelShape north) {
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
        for (double[] w : WICKS) {
            double x = pos.getX() + w[0] / 16.0, y = pos.getY() + (w[1] + 0.5) / 16.0, z = pos.getZ() + w[2] / 16.0;
            level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0, 0);
            if (random.nextInt(8) == 0) level.addParticle(ParticleTypes.SMOKE, x, y + 0.05, z, 0, 0, 0);
        }
    }
}
