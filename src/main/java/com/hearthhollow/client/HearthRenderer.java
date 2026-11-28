package com.hearthhollow.client;

import com.hearthhollow.block.HearthBlock;
import com.hearthhollow.block.HearthBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** The food cooking on a hearth, lying on the grate over the logs. */
public class HearthRenderer implements BlockEntityRenderer<HearthBlockEntity> {
    /** Where each slot's food lies on the north-facing model, in pixels (x, z). */
    private static final double[][] SPOTS = {{5.5, 5.5}, {10.5, 5.5}, {5.5, 9.5}, {10.5, 9.5}};
    private static final double GRATE = 4.6;

    private final ItemRenderer items;

    public HearthRenderer(BlockEntityRendererProvider.Context ctx) {
        this.items = ctx.getItemRenderer();
    }

    @Override
    public void render(HearthBlockEntity hearth, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = hearth.getBlockState().getValue(HearthBlock.FACING);
        int turns = (facing.get2DDataValue() + 2) % 4;   // north 0, east 1, south 2, west 3: the blockstate's y rotation / 90
        int seed = (int) hearth.getBlockPos().asLong();
        for (int i = 0; i < HearthBlockEntity.SLOTS; i++) {
            ItemStack stack = hearth.getItems().get(i);
            if (stack.isEmpty()) continue;
            double x = SPOTS[i][0] - 8, z = SPOTS[i][1] - 8;
            for (int t = 0; t < turns; t++) {   // a quarter turn clockwise seen from above: (x, z) -> (-z, x)
                double nx = -z;
                z = x;
                x = nx;
            }
            pose.pushPose();
            pose.translate(0.5 + x / 16.0, GRATE / 16.0, 0.5 + z / 16.0);
            pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + i * 37));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(0.3F, 0.3F, 0.3F);
            items.renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, hearth.getLevel(), seed + i);
            pose.popPose();
        }
    }
}
