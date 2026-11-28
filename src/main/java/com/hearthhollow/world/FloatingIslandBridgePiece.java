package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import static com.hearthhollow.world.FloatingIslandPiece.hash;
import static com.hearthhollow.world.FloatingIslandPiece.sq;

/**
 * A crossing between two floating islands, from just off one edge (a) to just off the other (b):
 * a ROPE bridge (a sagging slab deck between fence rails, lanterns on posts), a STONE bridge (a gently humped deck
 * between parapet walls on an arch that thins to the middle of the span, lanterns on the walls) or an ARCH, a natural
 * land bridge of the islands' own rock, thick at the ends and thin in the middle, grassed on top and hung with vines.
 */
public class FloatingIslandBridgePiece extends StructurePiece {
    public static final int ROPE = 0, STONE = 1, ARCH = 2;

    private final BlockPos a, b;
    private final int style, theme;
    private final long seed;

    public FloatingIslandBridgePiece(BlockPos a, BlockPos b, int style, int theme, long seed) {
        super(ModStructures.FLOATING_ISLAND_BRIDGE.get(), 0, new BoundingBox(Math.min(a.getX(), b.getX()) - 4, Math.min(a.getY(), b.getY()) - 20,
                Math.min(a.getZ(), b.getZ()) - 4, Math.max(a.getX(), b.getX()) + 4, Math.max(a.getY(), b.getY()) + 5, Math.max(a.getZ(), b.getZ()) + 4));
        this.a = a;
        this.b = b;
        this.style = style;
        this.theme = theme;
        this.seed = seed;
    }

    public FloatingIslandBridgePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(ModStructures.FLOATING_ISLAND_BRIDGE.get(), tag);
        int[] pa = tag.getIntArray("A"), pb = tag.getIntArray("B");
        this.a = new BlockPos(pa[0], pa[1], pa[2]);
        this.b = new BlockPos(pb[0], pb[1], pb[2]);
        this.style = tag.getInt("Style");
        this.theme = tag.getInt("Theme");
        this.seed = tag.getLong("Seed");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putIntArray("A", new int[]{a.getX(), a.getY(), a.getZ()});
        tag.putIntArray("B", new int[]{b.getX(), b.getY(), b.getZ()});
        tag.putInt("Style", style);
        tag.putInt("Theme", theme);
        tag.putLong("Seed", seed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        Blueprint plan = new Blueprint(seed);
        switch (style) {
            case STONE -> stone(plan);
            case ARCH -> arch(plan);
            default -> rope(plan);
        }
        plan.paint(level, chunkBox, a, Rotation.NONE, random);
    }

    private interface Step {
        void at(int i, double t, double x, double y, double z, double px, double pz);
    }

    /** Walks the span from a to b (in a's local coordinates), with the deck's height at each step. */
    private void walk(double lift, Step step) {
        int bx = b.getX() - a.getX(), by = b.getY() - a.getY(), bz = b.getZ() - a.getZ();
        double len = Math.max(1, Math.sqrt(bx * (double) bx + bz * (double) bz));
        double px = -bz / len, pz = bx / len;
        int n = (int) Math.ceil(len * 2);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            step.at(i, t, bx * t, by * t + lift * 4 * t * (1 - t), bz * t, px, pz);
        }
    }

    private double span() {
        return Math.sqrt(sq(b.getX() - a.getX()) + sq(b.getZ() - a.getZ()));
    }

    private void rope(Blueprint p) {
        BlockState slab = (theme == FloatingIslandPiece.MESA ? Blocks.ACACIA_SLAB : Blocks.SPRUCE_SLAB).defaultBlockState();
        BlockState fence = (theme == FloatingIslandPiece.MESA ? Blocks.ACACIA_FENCE : Blocks.SPRUCE_FENCE).defaultBlockState();
        BlockState planks = (theme == FloatingIslandPiece.MESA ? Blocks.ACACIA_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState();
        int[] last = {-99};
        walk(-Math.min(6, span() * 0.08), (i, t, x, y, z, px, pz) -> {
            int fy = Mth.floor(y);
            BlockState deck = slab.setValue(SlabBlock.TYPE, y - fy >= 0.5 ? SlabType.TOP : SlabType.BOTTOM);
            for (int w = -1; w <= 1; w++) {
                int cx = (int) Math.round(x + px * w), cz = (int) Math.round(z + pz * w);
                p.set(cx, fy, cz, deck);
                p.box(cx, fy + 1, cz, cx, fy + 2, cz, Blueprint.AIR);
            }
            for (int s = -1; s <= 1; s += 2) {
                int rx = (int) Math.round(x + px * 2 * s), rz = (int) Math.round(z + pz * 2 * s);
                p.set(rx, fy, rz, planks);
                p.set(rx, fy + 1, rz, fence);
                if (i - last[0] >= 12) {
                    p.set(rx, fy + 2, rz, fence);
                    p.set(rx, fy + 3, rz, Blocks.LANTERN.defaultBlockState());
                    if (s == 1) last[0] = i;
                }
            }
        });
    }

    private BlockState[] masonry() {
        return switch (theme) {
            case FloatingIslandPiece.MESA -> new BlockState[]{Blocks.CUT_RED_SANDSTONE.defaultBlockState(), Blocks.RED_SANDSTONE.defaultBlockState(),
                    Blocks.RED_SANDSTONE_WALL.defaultBlockState(), Blocks.CUT_RED_SANDSTONE_SLAB.defaultBlockState()};
            case FloatingIslandPiece.FROST, FloatingIslandPiece.AMETHYST -> new BlockState[]{Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
                    Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState(), Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(),
                    Blocks.DEEPSLATE_BRICK_SLAB.defaultBlockState()};
            default -> new BlockState[]{Blocks.STONE_BRICKS.defaultBlockState(), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
                    Blocks.STONE_BRICK_WALL.defaultBlockState(), Blocks.STONE_BRICK_SLAB.defaultBlockState()};
        };
    }

    private void stone(Blueprint p) {
        BlockState[] m = masonry();
        int[] last = {-99};
        walk(Math.min(2.5, span() * 0.06), (i, t, x, y, z, px, pz) -> {
            int fy = Mth.floor(y);
            BlockState deck = m[3].setValue(SlabBlock.TYPE, y - fy >= 0.5 ? SlabType.TOP : SlabType.BOTTOM);
            int under = 1 + (int) Math.round(7 * sq(2 * t - 1));            // the arch: deep at the ends, thin mid-span
            for (int w = -2; w <= 2; w++) {
                int cx = (int) Math.round(x + px * w), cz = (int) Math.round(z + pz * w);
                boolean edge = Math.abs(w) == 2;
                p.set(cx, fy, cz, edge ? m[0] : deck);
                for (int k = 1; k <= under - (edge ? 0 : 0); k++) {
                    p.set(cx, fy - k, cz, hash(cx, fy - k, cz, seed) % 4 == 0 ? m[1] : m[0]);
                }
                if (edge) p.set(cx, fy + 1, cz, m[2]);
                else p.box(cx, fy + 1, cz, cx, fy + 2, cz, Blueprint.AIR);
            }
            if (i - last[0] >= 10) {
                for (int s = -1; s <= 1; s += 2) {
                    int rx = (int) Math.round(x + px * 2 * s), rz = (int) Math.round(z + pz * 2 * s);
                    p.set(rx, fy + 1, rz, m[0]);
                    p.set(rx, fy + 2, rz, Blocks.LANTERN.defaultBlockState());
                }
                int mx = (int) Math.round(x), mz = (int) Math.round(z);
                if (under <= 3) {
                    p.set(mx, fy - under - 1, mz, Blocks.CHAIN.defaultBlockState());
                    p.set(mx, fy - under - 2, mz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                }
                last[0] = i;
            }
        });
    }

    private void arch(Blueprint p) {
        walk(Math.min(2, span() * 0.05), (i, t, x, y, z, px, pz) -> {
            int fy = Mth.floor(y);
            double mid = sq(2 * t - 1);                                        // 0 mid-span, 1 at the ends
            double half = 1.6 + 1.8 * mid + (hash((int) x, 0, (int) z, seed) % 5) * 0.15;
            int thick = 2 + (int) Math.round(6 * mid) + (int) (hash((int) x, 1, (int) z, seed) % 3);
            int wi = (int) Math.ceil(half);
            for (int w = -wi; w <= wi; w++) {
                double side = Math.abs(w) / half;
                if (side > 1) continue;
                int cx = (int) Math.round(x + px * w), cz = (int) Math.round(z + pz * w);
                int top = fy - (side > 0.8 ? 1 : 0);
                int bottom = top - (int) Math.round(thick * Math.sqrt(1 - side * side));
                for (int yy = bottom; yy <= top; yy++) {
                    long h = hash(cx, yy, cz, seed);
                    BlockState s = yy == top ? FloatingIslandPiece.surface(theme, h)
                            : yy >= top - 2 ? FloatingIslandPiece.soil(theme, h, false)
                            : FloatingIslandPiece.stone(theme, h, (h % 200) / 100.0 - 1, false, a.getY() + yy);
                    p.set(cx, yy, cz, s);
                }
                p.box(cx, top + 1, cz, cx, top + 2, cz, Blueprint.AIR);
                long h = hash(cx, 5, cz, seed);
                // a little planting on top, something hanging underneath
                if (h % 4 == 0) p.set(cx, top + 1, cz, plant(h));
                if (h % 9 == 1) hang(p, cx, bottom - 1, cz, h);
            }
        });
    }

    private BlockState plant(long h) {
        return switch (theme) {
            case FloatingIslandPiece.FROST -> Blocks.SNOW.defaultBlockState();
            case FloatingIslandPiece.MESA -> h % 3 == 0 ? Blocks.DEAD_BUSH.defaultBlockState() : Blocks.GRASS.defaultBlockState();
            case FloatingIslandPiece.LUSH -> h % 3 == 0 ? Blocks.FERN.defaultBlockState() : Blocks.MOSS_CARPET.defaultBlockState();
            default -> h % 3 == 0 ? Blocks.CORNFLOWER.defaultBlockState() : Blocks.GRASS.defaultBlockState();
        };
    }

    private void hang(Blueprint p, int x, int y, int z, long h) {
        if (theme == FloatingIslandPiece.FROST) {
            p.box(x, y - 1 - (int) (h % 3), z, x, y, z, Blocks.PACKED_ICE.defaultBlockState());
        } else if (theme == FloatingIslandPiece.MESA) {
            p.set(x, y, z, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                    .setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP));
        } else {
            int len = 2 + (int) (h % 6);
            for (int i = 0; i < len; i++) {
                Block block = i == len - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT;
                BlockState s = block.defaultBlockState().setValue(CaveVines.BERRIES, (h >> i & 1) == 0);
                if (i == len - 1) s = s.setValue(BlockStateProperties.AGE_25, 25);
                p.set(x, y - i, z, s);
            }
        }
    }
}
