package com.hearthhollow.mixin;

import com.hearthhollow.block.Tabletop;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Lets any block that isn't a full cube rest on a low {@link Tabletop} below it: its model offset (which the block
 * renderers apply), outline and collision all move down to the table's surface.
 *
 * Renderers like Embeddium only ask for a model offset when the state says it has one, so every state that could rest
 * on a table says so. Blocks with a real offset function (flowers, grass) already move their shapes by getOffset,
 * which now includes the drop, so their shapes are left alone here to avoid moving them twice.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Shadow
    @Final
    private Optional<BlockBehaviour.OffsetFunction> offsetFunction;

    /** True while this thread builds a state's shape cache (see hearthhollow$mayRestOnTable). */
    private static final ThreadLocal<Boolean> hearthhollow$buildingCache = ThreadLocal.withInitial(() -> false);

    private BlockState hearthhollow$self() {
        return (BlockState) (Object) this;
    }

    @Inject(method = "initCache", at = @At("HEAD"))
    private void hearthhollow$cacheStart(CallbackInfo ci) {
        hearthhollow$buildingCache.set(true);
    }

    @Inject(method = "initCache", at = @At("RETURN"))
    private void hearthhollow$cacheEnd(CallbackInfo ci) {
        hearthhollow$buildingCache.set(false);
    }

    /**
     * Not while the state's shape cache is being built: there vanilla treats "has a collision shape and an offset" as an
     * error unless the block is marked dynamicShape, so that check must get the real answer.
     */
    @Inject(method = "hasOffsetFunction", at = @At("RETURN"), cancellable = true)
    private void hearthhollow$mayRestOnTable(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || hearthhollow$buildingCache.get()) return;
        BlockState self = hearthhollow$self();
        if (!self.isAir() && !(self.getBlock() instanceof Tabletop)
                && !self.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getOffset", at = @At("RETURN"), cancellable = true)
    private void hearthhollow$restOnTable(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Vec3> cir) {
        double drop = Tabletop.drop(hearthhollow$self(), level, pos);
        if (drop != 0) cir.setReturnValue(cir.getReturnValue().add(0, -drop, 0));
    }

    @Inject(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"), cancellable = true)
    private void hearthhollow$lowerOutline(BlockGetter level, BlockPos pos, CollisionContext ctx, CallbackInfoReturnable<VoxelShape> cir) {
        lower(level, pos, cir);
    }

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"), cancellable = true)
    private void hearthhollow$lowerCollision(BlockGetter level, BlockPos pos, CollisionContext ctx, CallbackInfoReturnable<VoxelShape> cir) {
        lower(level, pos, cir);
    }

    private void lower(BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
        // the block's own offset function (not hasOffsetFunction, which now answers yes for anything that could rest)
        if (offsetFunction.isPresent()) return;
        VoxelShape shape = cir.getReturnValue();
        if (shape.isEmpty()) return;
        double drop = Tabletop.drop(hearthhollow$self(), level, pos);
        if (drop != 0) cir.setReturnValue(shape.move(0, -drop, 0));
    }
}
