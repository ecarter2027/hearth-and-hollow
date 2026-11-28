package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The pit itself (see PitMineStructure), carved a column at a time: the outline is a slightly irregular circle; inside
 * it the ground drops a bench (benchH deep, benchW wide) at a time down to the floor, the bench floors gravelled and
 * the walls left as the bare rock of wherever it is. A haul road runs down round it, each stretch descending one bench
 * across part of one ring. The rim, benches and floor are then dressed from a Blueprint: lantern posts along the
 * benches, rails and ore heaps on the floor, a headframe over the ladder shaft down to the mineshaft room, wooden
 * cranes and miners' huts (with mine loot) about the rim.
 */
public class PitMinePiece extends StructurePiece {
    private static final int QUIET = 2 | 16;
    private static final int MARGIN = 18;
    /** A bench is built up over a dip at most this deep. */
    private static final int EMBANK = 10;
    private static final ResourceLocation HUT_LOOT = new ResourceLocation("minecraft", "chests/abandoned_mineshaft");

    private final BlockPos centre;
    private final int radius, levels, benchH, benchW;
    private final long seed;
    private final int[] rimY;

    public PitMinePiece(BlockPos centre, int radius, int levels, int benchH, int benchW, long seed, int[] rimY) {
        super(ModStructures.PIT_MINE_PIECE.get(), 0, new BoundingBox(centre.getX() - radius - MARGIN, centre.getY() - levels * benchH - 8,
                centre.getZ() - radius - MARGIN, centre.getX() + radius + MARGIN, centre.getY() + 48, centre.getZ() + radius + MARGIN));
        this.centre = centre;
        this.radius = radius;
        this.levels = levels;
        this.benchH = benchH;
        this.benchW = benchW;
        this.seed = seed;
        this.rimY = rimY;
    }

    public PitMinePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(ModStructures.PIT_MINE_PIECE.get(), tag);
        this.centre = new BlockPos(tag.getInt("CX"), tag.getInt("CY"), tag.getInt("CZ"));
        this.radius = tag.getInt("R");
        this.levels = tag.getInt("Levels");
        this.benchH = tag.getInt("BenchH");
        this.benchW = tag.getInt("BenchW");
        this.seed = tag.getLong("Seed");
        this.rimY = tag.getIntArray("RimY");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("CX", centre.getX());
        tag.putInt("CY", centre.getY());
        tag.putInt("CZ", centre.getZ());
        tag.putInt("R", radius);
        tag.putInt("Levels", levels);
        tag.putInt("BenchH", benchH);
        tag.putInt("BenchW", benchW);
        tag.putLong("Seed", seed);
        tag.putIntArray("RimY", rimY);
    }

    /** Where hut i (0..3) or crane i (4..7) stands, relative to the centre. */
    static int[] rimSite(int i, int radius) {
        double a = Math.toRadians(i * 45 + 22.5);
        double d = radius + (i < 4 ? 12 : 3);
        return new int[]{(int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d)};
    }

    /** How far the outline stands out (or in) at an angle: a gentle wobble, so no pit is a perfect circle. */
    private double wobble(double a) {
        double p = (seed & 1023) / 1023.0 * Math.PI * 2, q = ((seed >> 10) & 1023) / 1023.0 * Math.PI * 2;
        return 1 + 0.06 * Math.sin(3 * a + p) + 0.035 * Math.sin(5 * a + q);
    }

    /** The road's stretch on ring k starts at this angle (degrees) and runs ROAD degrees round, a bench down. */
    private static final double ROAD = 50;

    private double roadStart(int k) {
        return Math.floorMod(k * 67 + (seed >> 20) % 360, 360);
    }

    /** The bench floor's height (relative to the rim) at a point, or Integer.MAX_VALUE outside the pit. */
    private int floorAt(int dx, int dz) {
        double a = Math.atan2(dz, dx);
        double r = Math.sqrt(dx * (double) dx + dz * (double) dz) / wobble(a);
        if (r > radius) return Integer.MAX_VALUE;
        int k = Math.min(levels, (int) ((radius - r) / benchW));
        int y = -k * benchH;
        if (k < levels) {
            double deg = Math.floorMod((long) Math.toDegrees(a) * 1000, 360000) / 1000.0;
            double rel = Math.floorMod((long) ((deg - roadStart(k)) * 1000), 360000) / 1000.0;
            if (rel < ROAD) y -= (int) Math.round(rel / ROAD * benchH);
        }
        return y;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Blueprint deco = new Blueprint(seed);
        // carve
        for (int x = chunkBox.minX(); x <= chunkBox.maxX(); x++) {
            for (int z = chunkBox.minZ(); z <= chunkBox.maxZ(); z++) {
                int dx = x - centre.getX(), dz = z - centre.getZ();
                int f = floorAt(dx, dz);
                if (f == Integer.MAX_VALUE) continue;
                int floor = centre.getY() + f;
                int ceiling = Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), centre.getY()) + 1;
                for (int y = floor + 1; y <= ceiling; y++) {
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isAir()) level.setBlock(p, Blueprint.AIR, QUIET);
                }
                // bench floors are gravel and rubble, the walls the bare rock. Where the land dips below a bench, the
                // miners built it up: an embankment of rubble down to the ground (never a floor over thin air); a dip too
                // deep for that is left open
                int ground = groundBelow(level, x, floor, z);
                if (ground < floor - EMBANK) continue;
                for (int y = ground + 1; y <= floor; y++) {
                    double n = deco.noise(x, y, z);
                    level.setBlock(p.set(x, y, z), y == floor ? (n < 0.45 ? Blocks.GRAVEL.defaultBlockState() : n < 0.7 ? Blocks.COARSE_DIRT.defaultBlockState()
                            : n < 0.88 ? Blocks.ANDESITE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState())
                            : n < 0.5 ? Blocks.COBBLESTONE.defaultBlockState() : n < 0.8 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState(), QUIET);
                }
                if (ground >= floor) {
                    double n = deco.noise(x, 0, z);
                    level.setBlock(p.set(x, floor, z), n < 0.45 ? Blocks.GRAVEL.defaultBlockState() : n < 0.7 ? Blocks.COARSE_DIRT.defaultBlockState()
                            : n < 0.88 ? Blocks.ANDESITE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState(), QUIET);
                }
            }
        }
        clearRimTrees(level, chunkBox);
        dress(deco);
        deco.paint(level, chunkBox, centre, Rotation.NONE, random);
        lanternPosts(level, chunkBox);
    }

    /**
     * Trees standing just outside the rim lose their trunks or half their crowns to the cut, which leaves leaves and
     * logs hanging in the air: the miners felled a ring round the pit, so everything woody within a few blocks goes.
     */
    private void clearRimTrees(WorldGenLevel level, BoundingBox chunkBox) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = chunkBox.minX(); x <= chunkBox.maxX(); x++) {
            for (int z = chunkBox.minZ(); z <= chunkBox.maxZ(); z++) {
                int dx = x - centre.getX(), dz = z - centre.getZ();
                double r = Math.sqrt(dx * (double) dx + dz * (double) dz) / wobble(Math.atan2(dz, dx));
                if (r <= radius || r > radius + 8) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
                for (int y = top; y >= centre.getY() - 4; y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    if (s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(Blocks.VINE)
                            || s.is(Blocks.BEE_NEST) || s.is(Blocks.COCOA)) {
                        level.setBlock(p, Blueprint.AIR, QUIET);
                    }
                }
            }
        }
    }

    /**
     * Lantern posts along the benches, just in from each wall foot and clear of the road; only where the bench under the
     * post is solid (a stretch over a deep dip is left open, and a post there would hang in the air).
     */
    private void lanternPosts(WorldGenLevel level, BoundingBox chunkBox) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState fence = Blocks.SPRUCE_FENCE.defaultBlockState(), lantern = Blocks.LANTERN.defaultBlockState();
        for (int k = 1; k < levels; k++) {
            double r = radius - k * benchW - 1.5;
            for (int deg = 0; deg < 360; deg += 20) {
                double rel = Math.floorMod((long) (deg - roadStart(k)), 360L), relUp = Math.floorMod((long) (deg - roadStart(k - 1)), 360L);
                if (rel < ROAD + 6 || relUp < ROAD + 6) continue;
                double a = Math.toRadians(deg);
                int x = (int) Math.round(Math.cos(a) * r * wobble(a)), z = (int) Math.round(Math.sin(a) * r * wobble(a));
                int y = floorAt(x, z);
                if (y == Integer.MAX_VALUE) continue;
                int wx = centre.getX() + x, wy = centre.getY() + y, wz = centre.getZ() + z;
                if (!chunkBox.isInside(p.set(wx, wy, wz))) continue;
                if (!level.getBlockState(p).isFaceSturdy(level, p, Direction.UP)) continue;
                level.setBlock(p.set(wx, wy + 1, wz), fence, 2);
                level.setBlock(p.set(wx, wy + 2, wz), fence, 2);
                level.setBlock(p.set(wx, wy + 3, wz), lantern, 2);
            }
        }
    }

    /** The top solid block at or below y in a column (the ground under a bench, through caves and air). */
    private static int groundBelow(WorldGenLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i <= EMBANK + 1; i++, p.move(0, -1, 0)) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && s.getFluidState().isEmpty() && !s.canBeReplaced()) return p.getY();
        }
        return y - EMBANK - 2;
    }

    private void dress(Blueprint b) {
        BlockState fence = Blocks.SPRUCE_FENCE.defaultBlockState(), log = Blocks.SPRUCE_LOG.defaultBlockState();
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        BlockState hanging = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        // the floor: rails crossing it, heaps of ore and rubble, and the headframe over the shaft down to the mineshaft
        int floor = -levels * benchH;
        int inner = Math.max(6, radius - levels * benchW - 4);
        BlockState railNS = Blocks.RAIL.defaultBlockState().setValue(net.minecraft.world.level.block.RailBlock.SHAPE, RailShape.NORTH_SOUTH);
        BlockState railEW = Blocks.RAIL.defaultBlockState().setValue(net.minecraft.world.level.block.RailBlock.SHAPE, RailShape.EAST_WEST);
        b.box(-inner, floor + 1, 4, -4, floor + 1, 4, railEW);
        b.box(4, floor + 1, -inner, 4, floor + 1, -4, railNS);
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60 + 30);
            int hx = (int) (Math.cos(a) * inner * 0.6), hz = (int) (Math.sin(a) * inner * 0.6);
            heap(b, hx, floor + 1, hz, i);
        }
        // shaft: three by three, down through the floor into the room; a ladder on its north side
        b.box(-1, floor - 3, -1, 1, floor, 1, Blueprint.AIR);
        b.box(0, floor - 4, -1, 0, floor + 1, -1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        b.box(-1, floor - 3, -2, 1, floor, -2, Blocks.COBBLESTONE.defaultBlockState());   // something for the ladder to hang on
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) b.box(c[0], floor + 1, c[1], c[0], floor + 7, c[1], log);
        b.box(-2, floor + 8, -2, 2, floor + 8, 2, (x, y, z) -> Math.abs(x) == 2 || Math.abs(z) == 2 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : null);
        b.set(0, floor + 8, 0, Blocks.SPRUCE_PLANKS.defaultBlockState());
        b.box(0, floor + 4, 0, 0, floor + 7, 0, Blocks.CHAIN.defaultBlockState());
        b.set(0, floor + 3, 0, hanging);
        // cranes over the rim, swinging out across the pit
        for (int i = 4; i < 8; i++) crane(b, i);
        // miners' huts back from the edge
        for (int i = 0; i < 4; i++) hut(b, i);
    }

    private void heap(Blueprint b, int x, int y, int z, int i) {
        BlockState[] ore = {Blocks.COBBLESTONE.defaultBlockState(), Blocks.COAL_ORE.defaultBlockState(), Blocks.IRON_ORE.defaultBlockState(),
                Blocks.GRAVEL.defaultBlockState(), Blocks.COPPER_ORE.defaultBlockState()};
        b.add(x - 2, y, z - 2, x + 2, y + 2, z + 2, (px, py, pz) -> {
            int d = Math.abs(px - x) + Math.abs(pz - z);
            if (d > 3 - (py - y)) return null;
            return ore[(int) (b.noise(px, py, pz) * ore.length) % ore.length];
        });
    }

    private void crane(Blueprint b, int i) {
        int[] at = rimSite(i, radius);
        int y = rimY[i] - centre.getY() + 1;
        int x = at[0], z = at[1];
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState(), fence = Blocks.SPRUCE_FENCE.defaultBlockState();
        b.box(x, y - 3, z, x + 1, y + 1, z + 1, log);                    // a log foot, sunk in the ground
        b.box(x, y + 2, z, x, y + 10, z, fence);                          // the mast
        // the jib, out over the pit (toward the centre)
        int sx = -Integer.signum(x), sz = -Integer.signum(z);
        boolean alongX = Math.abs(x) > Math.abs(z);
        for (int j = 1; j <= 6; j++) {
            b.set(alongX ? x + sx * j : x, y + 10, alongX ? z : z + sz * j, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        int ex = alongX ? x + sx * 6 : x, ez = alongX ? z : z + sz * 6;
        b.box(ex, y + 4, ez, ex, y + 9, ez, Blocks.CHAIN.defaultBlockState());
        b.set(ex, y + 3, ez, Blocks.BARREL.defaultBlockState());
    }

    private void hut(Blueprint b, int i) {
        int[] at = rimSite(i, radius);
        int y = rimY[i] - centre.getY() + 1;
        int x0 = at[0] - 3, x1 = at[0] + 3, z0 = at[1] - 2, z1 = at[1] + 2;
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState(), log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        b.box(x0, y - 4, z0, x1, y - 1, z1, Blocks.COBBLESTONE.defaultBlockState());          // footing
        b.box(x0 - 1, y, z0 - 1, x1 + 1, y + 6, z1 + 1, Blueprint.AIR);                       // clear the site
        b.box(x0, y, z0, x1, y + 3, z1, (x, yy, z) -> {
            boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
            if (!edgeX && !edgeZ) return yy == y ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blueprint.AIR;   // floor, room
            if (edgeX && edgeZ) return log;                                                    // corner posts
            if (yy == y + 1 && (x == at[0] && z == z0)) return Blueprint.AIR;                    // door
            if (yy == y + 2 && (x == at[0] && z == z0)) return Blueprint.AIR;
            if (yy == y + 2 && (x == at[0] + 2 || x == at[0] - 2) && edgeZ) return Blocks.GLASS_PANE.defaultBlockState();
            return planks;
        });
        // a pitched roof of spruce stairs, ridge along x
        for (int j = 0; j <= 3; j++) {
            int zz0 = z0 - 1 + j, zz1 = z1 + 1 - j, yy = y + 4 + j;
            if (zz0 > zz1) break;
            BlockState north = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, Half.BOTTOM);
            BlockState south = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM);
            if (zz0 == zz1) {
                b.box(x0 - 1, yy, zz0, x1 + 1, yy, zz0, Blocks.SPRUCE_SLAB.defaultBlockState());
            } else {
                b.box(x0 - 1, yy, zz0, x1 + 1, yy, zz0, north);
                b.box(x0 - 1, yy, zz1, x1 + 1, yy, zz1, south);
                if (zz1 - zz0 > 1) b.box(x0, yy, zz0 + 1, x0, yy, zz1 - 1, planks);   // gable ends
                if (zz1 - zz0 > 1) b.box(x1, yy, zz0 + 1, x1, yy, zz1 - 1, planks);
            }
        }
        b.chest(x1 - 1, y + 1, z1 - 1, Blocks.CHEST.defaultBlockState(), HUT_LOOT);
        b.set(x0 + 1, y + 1, z1 - 1, Blocks.CRAFTING_TABLE.defaultBlockState());
        b.set(x0 + 1, y + 1, z0 + 1, Blocks.BARREL.defaultBlockState());
        b.set(at[0], y + 3, at[1], Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
}
