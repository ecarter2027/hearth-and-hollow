package com.hearthhollow.block;

import com.hearthhollow.entity.SeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Chairs, stools, benches and armchairs: right-click to sit. */
public class SeatBlock extends FacingShapedBlock {
    /** Height of the sitting surface, in blocks. */
    private final double seatHeight;

    public SeatBlock(Properties props, VoxelShape north, double seatPixels) {
        super(props, north);
        this.seatHeight = seatPixels / 16.0;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isPassenger() || !player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (!level.getEntitiesOfClass(SeatEntity.class, new AABB(pos)).isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            SeatEntity seat = SeatEntity.create(level, pos, seatHeight, state.getValue(FACING));
            level.addFreshEntity(seat);
            player.startRiding(seat);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
