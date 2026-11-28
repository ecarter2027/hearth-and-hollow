package com.hearthhollow.block;

import com.hearthhollow.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Lives on the controller cell; only animates the leaf on the client. */
public class HobbitDoorBlockEntity extends BlockEntity {
    private static final float SPEED = 1F / 12F;

    private float progress, prevProgress;
    private boolean started;

    public HobbitDoorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HOBBIT_DOOR.get(), pos, state);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, HobbitDoorBlockEntity be) {
        float target = state.getValue(HobbitDoorBlock.OPEN) ? 1F : 0F;
        if (!be.started) {
            // a door that loads in already open shouldn't swing
            be.started = true;
            be.progress = be.prevProgress = target;
            return;
        }
        be.prevProgress = be.progress;
        if (be.progress < target) be.progress = Math.min(target, be.progress + SPEED);
        else if (be.progress > target) be.progress = Math.max(target, be.progress - SPEED);
    }

    /** 0 closed .. 1 open, eased. */
    public float openness(float partialTick) {
        float t = prevProgress + (progress - prevProgress) * partialTick;
        return t * t * (3 - 2 * t);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(3.5);
    }
}
