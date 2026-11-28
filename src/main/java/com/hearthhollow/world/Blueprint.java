package com.hearthhollow.world;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * A building plan made of shapes in local coordinates (x across, z front to back, y up from the ground), painted into the
 * world a chunk at a time: only the cells of each shape inside the chunk being generated are ever touched, so a plan
 * can be far bigger than a template. Later shapes overwrite earlier ones; a shape answering null leaves a cell alone.
 * The plan is turned by a rotation about its origin, block states with it.
 */
public final class Blueprint {
    /** What a shape puts at a local cell (null: leave it). */
    public interface Fill {
        BlockState at(int x, int y, int z);
    }

    private record Shape(int x0, int y0, int z0, int x1, int y1, int z1, Fill fill) {}

    private record Loot(int x, int y, int z, ResourceLocation table) {}

    private final List<Shape> shapes = new ArrayList<>();
    private final List<Loot> loot = new ArrayList<>();
    private final long seed;

    public Blueprint(long seed) {
        this.seed = seed;
    }

    /** A fill over a box (corners in any order). */
    public void add(int x0, int y0, int z0, int x1, int y1, int z1, Fill fill) {
        shapes.add(new Shape(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), fill));
    }

    public void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        add(x0, y0, z0, x1, y1, z1, (x, y, z) -> state);
    }

    public void box(int x0, int y0, int z0, int x1, int y1, int z1, Fill fill) {
        add(x0, y0, z0, x1, y1, z1, fill);
    }

    public void set(int x, int y, int z, BlockState state) {
        add(x, y, z, x, y, z, (a, b, c) -> state);
    }

    /** A chest (or barrel) at a cell, filled from a loot table when it is placed. */
    public void chest(int x, int y, int z, BlockState state, ResourceLocation table) {
        set(x, y, z, state);
        loot.add(new Loot(x, y, z, table));
    }

    /** A vertical cylinder about (cx, cz): solid when thickness <= 0, else a shell that thick. */
    public void cylinder(int cx, int cz, int y0, int y1, double r, double thickness, Fill fill) {
        int ri = (int) Math.ceil(r);
        double outer = r * r + r * 0.8, inner = thickness <= 0 ? -1 : (r - thickness) * (r - thickness) + (r - thickness) * 0.8;
        add(cx - ri, y0, cz - ri, cx + ri, y1, cz + ri, (x, y, z) -> {
            double d = (x - cx) * (double) (x - cx) + (z - cz) * (double) (z - cz);
            return d <= outer && d > inner ? fill.at(x, y, z) : null;
        });
    }

    /** A number 0..1 that is the same for a cell every time (for weathering, scatter...). */
    public double noise(int x, int y, int z) {
        return Math.floorMod(Mth.getSeed(x, y, z) ^ seed * 0x9E3779B97F4A7C15L, 10007L) / 10007.0;
    }

    /** Paints the part of the plan inside a chunk. origin is local (0, 0, 0) in the world; rot turns the plan. */
    public void paint(WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot, RandomSource random) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        List<BlockPos> joins = new ArrayList<>();
        // the chunk in local coordinates
        BlockPos a = toLocal(chunkBox.minX(), chunkBox.minY(), chunkBox.minZ(), origin, rot);
        BlockPos b = toLocal(chunkBox.maxX(), chunkBox.maxY(), chunkBox.maxZ(), origin, rot);
        int lx0 = Math.min(a.getX(), b.getX()), lx1 = Math.max(a.getX(), b.getX());
        int lz0 = Math.min(a.getZ(), b.getZ()), lz1 = Math.max(a.getZ(), b.getZ());
        int ly0 = chunkBox.minY() - origin.getY(), ly1 = chunkBox.maxY() - origin.getY();
        for (Shape s : shapes) {
            int x0 = Math.max(s.x0, lx0), x1 = Math.min(s.x1, lx1), z0 = Math.max(s.z0, lz0), z1 = Math.min(s.z1, lz1);
            int y0 = Math.max(s.y0, ly0), y1 = Math.min(s.y1, ly1);
            if (x0 > x1 || z0 > z1 || y0 > y1) continue;
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = y0; y <= y1; y++) {
                        BlockState st = s.fill.at(x, y, z);
                        if (st == null) continue;
                        toWorld(p, x, y, z, origin, rot);
                        if (!chunkBox.isInside(p)) continue;
                        BlockState placed = st.rotate(rot);
                        level.setBlock(p, placed, 2 | 16);
                        if (joins(placed)) joins.add(p.immutable());
                    }
                }
            }
        }
        // panes, bars, fences, walls and stairs join up with what is round them (placed quietly, nothing told them)
        for (BlockPos at : joins) {
            BlockState st = level.getBlockState(at);
            if (!joins(st)) continue;
            BlockState joined = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(st, level, at);
            if (joined != st) level.setBlock(at, joined, 2 | 16);
        }
        for (Loot l : loot) {
            toWorld(p, l.x, l.y, l.z, origin, rot);
            if (chunkBox.isInside(p)) RandomizableContainerBlockEntity.setLootTable(level, random, p.immutable(), l.table);
        }
    }

    public static void toWorld(BlockPos.MutableBlockPos out, int x, int y, int z, BlockPos origin, Rotation rot) {
        int wx, wz;
        switch (rot) {
            case CLOCKWISE_90 -> { wx = -z; wz = x; }
            case CLOCKWISE_180 -> { wx = -x; wz = -z; }
            case COUNTERCLOCKWISE_90 -> { wx = z; wz = -x; }
            default -> { wx = x; wz = z; }
        }
        out.set(origin.getX() + wx, origin.getY() + y, origin.getZ() + wz);
    }

    public static BlockPos toLocal(int wx, int wy, int wz, BlockPos origin, Rotation rot) {
        int x = wx - origin.getX(), z = wz - origin.getZ();
        return switch (rot) {
            case CLOCKWISE_90 -> new BlockPos(z, wy - origin.getY(), -x);
            case CLOCKWISE_180 -> new BlockPos(-x, wy - origin.getY(), -z);
            case COUNTERCLOCKWISE_90 -> new BlockPos(-z, wy - origin.getY(), x);
            default -> new BlockPos(x, wy - origin.getY(), z);
        };
    }

    private static boolean joins(BlockState s) {
        var b = s.getBlock();
        return b instanceof net.minecraft.world.level.block.IronBarsBlock || b instanceof net.minecraft.world.level.block.FenceBlock
                || b instanceof net.minecraft.world.level.block.WallBlock || b instanceof net.minecraft.world.level.block.StairBlock;
    }

    /** A door (two blocks: lower at y) facing out toward `facing`. */
    public void door(int x, int y, int z, BlockState door, net.minecraft.core.Direction facing) {
        BlockState d = door.setValue(net.minecraft.world.level.block.DoorBlock.FACING, facing);
        set(x, y, z, d.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        set(x, y + 1, z, d.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
    }

    /** Air, for carving. */
    public static final BlockState AIR = Blocks.AIR.defaultBlockState();
}
