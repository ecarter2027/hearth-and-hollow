package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An open cottage bookshelf; counts as a bookshelf for enchanting tables. */
public class BookshelfBlock extends FacingShapedBlock {
    public BookshelfBlock(Properties props, VoxelShape north) {
        super(props, north);
    }

    @Override
    public float getEnchantPowerBonus(BlockState state, LevelReader level, BlockPos pos) {
        return 1.0F;
    }
}
