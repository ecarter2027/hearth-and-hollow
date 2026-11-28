package com.hearthhollow.block;

import com.hearthhollow.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Puffs smoke from the top of a chimney every tick on the client (random block ticks are far too rare for a plume). */
public class ChimneyBlockEntity extends BlockEntity {
    private boolean fire;
    private int recheck;

    public ChimneyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHIMNEY.get(), pos, state);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, ChimneyBlockEntity be) {
        if (!(state.getBlock() instanceof ChimneyBlock chimney) || !state.getValue(ChimneyBlock.TOP)) return;
        if (--be.recheck <= 0) {
            be.recheck = 20;
            be.fire = chimney.hasFireBelow(level, pos);
        }
        BlockPos above = pos.above();
        if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) return;
        RandomSource random = level.random;
        if (be.fire) {
            if (random.nextFloat() < 0.45F) {
                for (int i = random.nextInt(2) + 1; i > 0; i--) cosy(level, pos, random, 0.07);
            }
            if (random.nextFloat() < 0.15F) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.4, pos.getY() + 1.05,
                        pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4, 0, 0.05, 0);
            }
        } else if (random.nextFloat() < 0.08F) {
            cosy(level, pos, random, 0.04);
        }
    }

    private static void cosy(Level level, BlockPos pos, RandomSource random, double speed) {
        level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.45, pos.getY() + 1.0 + random.nextDouble() * 0.3,
                pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.45, 0, speed, 0);
    }
}
