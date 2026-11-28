package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** A corked jar of fireflies: a soft light with little golden motes drifting about inside. */
public class FireflyJarBlock extends FacingShapedBlock {
    private static final DustParticleOptions GLOW = new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.3F), 0.45F);

    public FireflyJarBlock(Properties props, VoxelShape north) {
        super(props, north);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(2) != 0) return;
        double sink = state.getOffset(level, pos).y;   // resting on a low table
        level.addParticle(GLOW, pos.getX() + 0.38 + random.nextDouble() * 0.24, pos.getY() + sink + 0.08 + random.nextDouble() * 0.38,
                pos.getZ() + 0.38 + random.nextDouble() * 0.24, 0, 0, 0);
    }
}
