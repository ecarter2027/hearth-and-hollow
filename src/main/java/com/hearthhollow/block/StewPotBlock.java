package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An iron pot of stew: ladle out servings, top it up with a bowl of stew or soup. Bubbles while there's stew in it. */
public class StewPotBlock extends FoodBlock {
    public StewPotBlock(Properties props, VoxelShape north, ItemStack crumbs, Item... refills) {
        super(props, north, 4, 6, 0.6F, 4.0F, true, crumbs, refills);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (isEmpty(state)) return;
        // the stew sinks a pixel per serving
        double surface = (9.6 - state.getValue(BITES)) / 16.0 + state.getOffset(level, pos).y;   // + resting on a low table
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.4;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4;
        level.addParticle(ParticleTypes.BUBBLE_POP, x, pos.getY() + surface, z, 0, 0.01, 0);
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.CLOUD, x, pos.getY() + surface + 0.15, z, 0, 0.02, 0);
        }
    }
}
