package com.hearthhollow.block;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Low furniture (coffee tables) that things can be set down on. */
public class TabletopBlock extends FacingShapedBlock implements Tabletop {
    private final double surface;

    public TabletopBlock(Properties props, VoxelShape north, double surfacePixels) {
        super(props, north);
        this.surface = surfacePixels / 16.0;
    }

    @Override
    public double surfaceHeight(BlockState state) {
        return surface;
    }
}
