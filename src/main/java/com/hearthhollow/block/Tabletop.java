package com.hearthhollow.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block whose top surface sits below the top of its block space (coffee tables, nightstands). Anything that isn't a
 * full cube placed directly on top of one is drawn, outlined and collided lower down, resting on the surface instead of
 * floating over it - see mixin.BlockStateBaseMixin.
 */
public interface Tabletop {
    /** Height of the surface things rest on, in blocks (0..1). */
    double surfaceHeight(BlockState state);

    /** How far a block at pos should sink to sit on a tabletop below it: 0 when there is none. */
    static double drop(BlockState state, BlockGetter level, BlockPos pos) {
        if (level == null || pos == null || state.isAir() || level instanceof EmptyBlockGetter) return 0;
        if (state.getBlock() instanceof Tabletop) return 0;
        // full cubes stay put (cheap, and most blocks are); checked in the empty world so it can't come back here
        if (state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return 0;
        BlockState below = belowWithoutLoading(level, pos.below());
        if (below == null || !(below.getBlock() instanceof Tabletop table)) return 0;
        double drop = 1 - table.surfaceHeight(below);
        return drop > 0.001 ? drop : 0;
    }

    /**
     * Shapes are asked for on all sorts of threads (the light engine's, for one). On a whole level, only look at chunks
     * already loaded and reachable from this thread - getChunkNow never loads, and gives nothing off the server thread -
     * because forcing a chunk load from a background thread stalls the server. Region readers (world generation,
     * chunk meshing) only hold what they can serve, so they're asked directly.
     */
    @Nullable
    private static BlockState belowWithoutLoading(BlockGetter level, BlockPos below) {
        if (level instanceof Level lvl) {
            LevelChunk chunk = lvl.getChunkSource().getChunkNow(below.getX() >> 4, below.getZ() >> 4);
            return chunk == null ? null : chunk.getBlockState(below);
        }
        return level.getBlockState(below);
    }
}
