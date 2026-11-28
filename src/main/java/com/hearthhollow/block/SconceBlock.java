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

/** An iron candle sconce hung on a wall. */
public class SconceBlock extends WallMountedBlock {
    public SconceBlock(Properties props, VoxelShape north) {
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
        Direction facing = state.getValue(FACING);
        // the candle stands 5 pixels out from the wall (3 behind the block's middle), its wick 12 pixels up
        double x = pos.getX() + 0.5 - facing.getStepX() * 3 / 16.0;
        double z = pos.getZ() + 0.5 - facing.getStepZ() * 3 / 16.0;
        level.addParticle(ParticleTypes.SMALL_FLAME, x, pos.getY() + 12.5 / 16.0, z, 0, 0, 0);
        if (random.nextInt(4) == 0) level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 13 / 16.0, z, 0, 0, 0);
    }
}
