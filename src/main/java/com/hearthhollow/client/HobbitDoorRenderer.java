package com.hearthhollow.client;

import com.hearthhollow.HearthHollow;
import com.hearthhollow.block.HobbitDoorBlock;
import com.hearthhollow.block.HobbitDoorBlockEntity;
import com.hearthhollow.block.HobbitDoorShape;
import com.hearthhollow.block.ShapeUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the round/octagonal leaf of a hobbit door, swinging on its hinge. Units are pixels of the north-facing model
 * (the frame models' space): the 48x48 face grid starts at x = -16 (column 0), the leaf sits at z 13..16 behind the
 * frame and turns about a vertical axis at its hinge edge, z = 16, so it swings into the room.
 *
 * The leaf texture (textures/door_leaf/<door>.png, 64x64) paints the face in its top-left 48x48; the 4x4 swatch at
 * (52, 0) is brass (the knob), (52, 4) dark iron (the knocker) and (56, 0) the leaf's edge.
 */
public class HobbitDoorRenderer implements BlockEntityRenderer<HobbitDoorBlockEntity> {
    private static final float Z_FRONT = 13, Z_BACK = 16;
    private static final Map<HobbitDoorShape, List<int[]>> LEAF_RECTS = new EnumMap<>(HobbitDoorShape.class);

    public HobbitDoorRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(HobbitDoorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof HobbitDoorBlock door)) return;
        Direction facing = state.getValue(HobbitDoorBlock.FACING);
        boolean hingeLow = state.getValue(HobbitDoorBlock.HINGE) == DoorHingeSide.LEFT;
        float open = be.openness(partialTick);

        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(door);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(new ResourceLocation(HearthHollow.MOD_ID, "door_leaf/" + id.getPath()));
        if (be.getLevel() != null) light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * ShapeUtil.turns(facing)));
        pose.translate(-0.5, 0, -0.5);
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);

        float pivotX = (float) ((hingeLow ? HobbitDoorShape.CENTER - HobbitDoorShape.LEAF_R : HobbitDoorShape.CENTER + HobbitDoorShape.LEAF_R) - 16);
        pose.translate(pivotX, 0, Z_BACK);
        pose.mulPose(Axis.YP.rotationDegrees((hingeLow ? -90F : 90F) * open));
        pose.translate(-pivotX, 0, -Z_BACK);

        PoseStack.Pose last = pose.last();
        for (int[] r : leafRects(door.doorShape())) {
            // face pixels -> texture pixels (v runs up the door, the texture runs down)
            box(vc, last, sprite, light, r[0] - 16, r[1], Z_FRONT, r[2] - 16, r[3], Z_BACK,
                    r[0], 48 - r[3], r[2], 48 - r[1], 56, 0);
        }
        // a round brass knob on both faces, out on the side away from the hinge: back plate, neck, knob
        // out near the rim, just inside the ring of studs, a little below the middle
        float ku = hingeLow ? 39 : 9, kv = 23;
        for (int side = -1; side <= 1; side += 2) {
            float face = side < 0 ? Z_FRONT : Z_BACK;
            brass(vc, last, sprite, light, ku - 3, kv - 3, ku + 3, kv + 3, face, side, 0, 0.6F);
            brass(vc, last, sprite, light, ku - 1, kv - 1, ku + 1, kv + 1, face, side, 0.6F, 1.6F);
            brass(vc, last, sprite, light, ku - 2, kv - 2, ku + 2, kv + 2, face, side, 1.6F, 3.4F);
            brass(vc, last, sprite, light, ku - 1.5F, kv - 1.5F, ku + 1.5F, kv + 1.5F, face, side, 3.4F, 3.9F);
        }
        // and a hanging ring knocker above it on the front
        iron(vc, last, sprite, light, 22.5F, 35, 25.5F, 37, 0, 1.2F);
        iron(vc, last, sprite, light, 23.5F, 34, 24.5F, 35, 0, 0.9F);
        iron(vc, last, sprite, light, 21, 33, 27, 34, 0.2F, 1.0F);
        iron(vc, last, sprite, light, 21, 28, 22, 33, 0.2F, 1.0F);
        iron(vc, last, sprite, light, 26, 28, 27, 33, 0.2F, 1.0F);
        iron(vc, last, sprite, light, 21, 27, 27, 28, 0.2F, 1.0F);
        iron(vc, last, sprite, light, 23, 26.5F, 25, 27, 0.2F, 1.0F);
        pose.popPose();
    }

    /** A brass piece on face-grid rect (u1,v1)-(u2,v2), from `from` to `to` pixels proud of a leaf face (side -1 front, +1 back). */
    private static void brass(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, int light,
                              float u1, float v1, float u2, float v2, float face, int side, float from, float to) {
        float za = face + side * from, zb = face + side * to;
        box(vc, pose, sp, light, u1 - 16, v1, Math.min(za, zb), u2 - 16, v2, Math.max(za, zb), 52, 0, 56, 4, 52, 0);
    }

    /** Dark iron on the front face. */
    private static void iron(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, int light,
                             float u1, float v1, float u2, float v2, float from, float to) {
        box(vc, pose, sp, light, u1 - 16, v1, Z_FRONT - to, u2 - 16, v2, Z_FRONT - from, 52, 4, 56, 8, 52, 4);
    }

    /** The leaf as rectangles {u1, v1, u2, v2} on the face grid: runs per row, merged upward while identical. */
    private static List<int[]> leafRects(HobbitDoorShape shape) {
        return LEAF_RECTS.computeIfAbsent(shape, s -> {
            List<int[]> done = new ArrayList<>();
            List<int[]> open = new ArrayList<>();
            for (int v = 0; v <= HobbitDoorShape.SIZE; v++) {
                List<int[]> runs = new ArrayList<>();
                if (v < HobbitDoorShape.SIZE) {
                    int u = 0;
                    while (u < HobbitDoorShape.SIZE) {
                        if (s.region(u, v) != HobbitDoorShape.OPENING) { u++; continue; }
                        int start = u;
                        while (u < HobbitDoorShape.SIZE && s.region(u, v) == HobbitDoorShape.OPENING) u++;
                        runs.add(new int[]{start, u});
                    }
                }
                List<int[]> next = new ArrayList<>();
                for (int[] run : runs) {
                    int[] match = null;
                    for (int[] o : open) if (o[0] == run[0] && o[2] == run[1]) match = o;
                    if (match != null) {
                        open.remove(match);
                        match[3] = v + 1;
                        next.add(match);
                    } else {
                        next.add(new int[]{run[0], v, run[1], v + 1});
                    }
                }
                done.addAll(open);
                open = next;
            }
            done.addAll(open);
            return done;
        });
    }

    /**
     * A box with its north and south faces textured from texture pixels (tu1, tv1)-(tu2, tv2) and its four edges
     * from the 4x4 swatch at (eu, ev).
     */
    private static void box(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, int light,
                            float x1, float y1, float z1, float x2, float y2, float z2,
                            float tu1, float tv1, float tu2, float tv2, float eu, float ev) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float u1 = sp.getU(tu1 / 4F), u2 = sp.getU(tu2 / 4F), v1 = sp.getV(tv1 / 4F), v2 = sp.getV(tv2 / 4F);
        float eu1 = sp.getU(eu / 4F), eu2 = sp.getU((eu + 4) / 4F), ev1 = sp.getV(ev / 4F), ev2 = sp.getV((ev + 4) / 4F);
        // north (front)
        quad(vc, m, n, light, 0, 0, -1,
                x2, y2, z1, u1, v1, x1, y2, z1, u2, v1, x1, y1, z1, u2, v2, x2, y1, z1, u1, v2);
        // south (back)
        quad(vc, m, n, light, 0, 0, 1,
                x1, y2, z2, u1, v1, x2, y2, z2, u2, v1, x2, y1, z2, u2, v2, x1, y1, z2, u1, v2);
        // edges
        quad(vc, m, n, light, 0, 1, 0,
                x1, y2, z1, eu1, ev1, x2, y2, z1, eu2, ev1, x2, y2, z2, eu2, ev2, x1, y2, z2, eu1, ev2);
        quad(vc, m, n, light, 0, -1, 0,
                x1, y1, z2, eu1, ev1, x2, y1, z2, eu2, ev1, x2, y1, z1, eu2, ev2, x1, y1, z1, eu1, ev2);
        quad(vc, m, n, light, -1, 0, 0,
                x1, y2, z2, eu1, ev1, x1, y2, z1, eu2, ev1, x1, y1, z1, eu2, ev2, x1, y1, z2, eu1, ev2);
        quad(vc, m, n, light, 1, 0, 0,
                x2, y2, z1, eu1, ev1, x2, y2, z2, eu2, ev1, x2, y1, z2, eu2, ev2, x2, y1, z1, eu1, ev2);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz,
                             float ax, float ay, float az, float au, float av,
                             float bx, float by, float bz, float bu, float bv,
                             float cx, float cy, float cz, float cu, float cv,
                             float dx, float dy, float dz, float du, float dv) {
        vertex(vc, m, n, light, nx, ny, nz, ax, ay, az, au, av);
        vertex(vc, m, n, light, nx, ny, nz, bx, by, bz, bu, bv);
        vertex(vc, m, n, light, nx, ny, nz, cx, cy, cz, cu, cv);
        vertex(vc, m, n, light, nx, ny, nz, dx, dy, dz, du, dv);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz,
                               float x, float y, float z, float u, float v) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    @Override
    public boolean shouldRenderOffScreen(HobbitDoorBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
