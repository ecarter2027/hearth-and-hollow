package com.hearthhollow.world;

import com.hearthhollow.block.ChimneyBlock;
import com.hearthhollow.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;

/**
 * One piece of a hobbit warren. The surface piece (the entrance with its garden) is settled into the land after
 * placing: dressed in the local ground, earth packed under anything left hanging over a dip, and its knoll shaped
 * there and then from the ground it landed on (see shapeKnoll). Underground pieces are simply placed. In both, the
 * jigsaw markers on the openings become their final state (air, or a cap's filling).
 */
public class HobbitHolePiece extends TemplateStructurePiece {
    private static final int MAX_FILL = 12;
    private static final int MAX_CHIMNEY = 12;
    /** Send to clients, but no neighbour updates (so nothing gets knocked off and dropped). */
    private static final int QUIET = 2 | 16;

    /** The knoll reaches this far past the template's own box as it slopes down to meet the ground. */
    private static final int MARGIN = 8;
    /** How fast the knoll falls away from what it covers, per block. */
    private static final double SLOPE = 0.6;
    /** How steeply the bank cut back in front of the house rises away from the garden, per block. */
    private static final double CUT = 0.45;
    /** Template z of the house's front wall: columns before it are "in front". */
    private static final int FRONT = 4;
    private static final int GARDEN = -1, OPEN = -99;

    private final int floor;
    private final boolean surface;
    /** The entrance's cover map (gen_warren.py's Entrance.cover), or null: per template column (x + z * width), the
     *  least ground height over it relative to the floor, GARDEN, or OPEN. */
    private final int[] cover;

    public HobbitHolePiece(StructureTemplateManager manager, ResourceLocation template, BlockPos origin, Rotation rotation,
                           BlockPos pivot, int floor, boolean surface, int[] cover) {
        super(ModStructures.HOBBIT_HOLE_PIECE.get(), 0, manager, template, template.toString(), settings(rotation, pivot), origin);
        this.floor = floor;
        this.surface = surface;
        this.cover = cover;
        if (cover != null) boundingBox = widen(boundingBox, MARGIN);
    }

    public HobbitHolePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(ModStructures.HOBBIT_HOLE_PIECE.get(), tag, ctx.structureTemplateManager(),
                id -> settings(Rotation.valueOf(tag.getString("Rot")), new BlockPos(tag.getInt("PX"), 0, tag.getInt("PZ"))));
        this.floor = tag.getInt("Floor");
        this.surface = !tag.contains("Surface") || tag.getBoolean("Surface");
        this.cover = tag.contains("Cover") ? tag.getIntArray("Cover") : null;
    }

    private static StructurePlaceSettings settings(Rotation rotation, BlockPos pivot) {
        // known shape: skip the template's own pass of shape updates too; the states are already right
        return new StructurePlaceSettings().setRotation(rotation).setMirror(Mirror.NONE).setRotationPivot(pivot)
                .setKnownShape(true).addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
                .addProcessor(JigsawReplacementProcessor.INSTANCE);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super.addAdditionalSaveData(ctx, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putInt("PX", placeSettings.getRotationPivot().getX());
        tag.putInt("PZ", placeSettings.getRotationPivot().getZ());
        tag.putInt("Floor", floor);
        tag.putBoolean("Surface", surface);
        if (cover != null) tag.putIntArray("Cover", cover);
    }

    /** The commonest top block, the soil three blocks under it and the stone eight under it across a chunk:
     *  {top, soil, deep}. */
    private static BlockState[] localGround(WorldGenLevel level, BoundingBox chunkBox) {
        Map<BlockState, Integer> tops = new HashMap<>(), soils = new HashMap<>(), deeps = new HashMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = chunkBox.minX(); x <= chunkBox.maxX(); x += 2) {
            for (int z = chunkBox.minZ(); z <= chunkBox.maxZ(); z += 2) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                p.set(x, y, z);
                BlockState top = level.getBlockState(p);
                if (top.is(Blocks.SNOW)) top = level.getBlockState(p.move(0, -1, 0));   // the snow on top comes back by itself
                if (!isGround(level, p, top)) continue;
                tops.merge(top, 1, Integer::sum);
                BlockState soil = level.getBlockState(p.move(0, -3, 0));
                if (isGround(level, p, soil)) soils.merge(soil, 1, Integer::sum);
                BlockState deep = level.getBlockState(p.move(0, -5, 0));
                if (isGround(level, p, deep)) deeps.merge(deep, 1, Integer::sum);
            }
        }
        BlockState top = tops.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Blocks.GRASS_BLOCK.defaultBlockState());
        BlockState soil = soils.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Blocks.DIRT.defaultBlockState());
        // grass reads best over plain dirt even if the sample hit some stone; sand keeps its sandstone, and so on
        if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.PODZOL) || top.is(Blocks.MYCELIUM)) soil = Blocks.DIRT.defaultBlockState();
        if (top.hasProperty(BlockStateProperties.SNOWY)) top = top.setValue(BlockStateProperties.SNOWY, false);
        BlockState deep = deeps.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Blocks.STONE.defaultBlockState());
        return new BlockState[]{top, soil, deep};
    }

    private static boolean isGround(WorldGenLevel level, BlockPos pos, BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(level, pos) && !s.is(BlockTags.LOGS)
                && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.PLANKS) && !s.hasBlockEntity();
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {}

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        // Every block's state (connections, halves, facings) is baked into the template, so place it without neighbour
        // updates: with them, carving the rooms out of terrain grass knocked plants and carpets off as item drops.
        // The hill is dressed in this chunk's own ground (sand, terracotta, podzol, grass...), sampled before placing.
        // Chunks of one piece are placed on separate threads, so each gets its own copy of the settings.
        if (!surface) {
            StructurePlaceSettings settings = placeSettings.copy().setBoundingBox(chunkBox);
            template.placeInWorld(level, templatePosition, pivot, settings, random, QUIET);
            return;
        }
        BlockState[] local = localGround(level, chunkBox);
        StructurePlaceSettings settings = placeSettings.copy().setBoundingBox(chunkBox).addProcessor(new LocalGroundProcessor(local[0], local[1]));
        boundingBox = template.getBoundingBox(settings, templatePosition);
        if (cover != null) boundingBox = widen(boundingBox, MARGIN);
        int[][] land = cover != null ? groundHeights(level, chunkBox) : null;   // the land as it was, before building
        template.placeInWorld(level, templatePosition, pivot, settings, random, QUIET);
        BoundingBox box = cover != null ? widen(getBoundingBox(), -MARGIN) : getBoundingBox();   // the template's own footprint
        int floorY = templatePosition.getY() + floor;
        // columns where the template itself carves out space below the floor (a cellar and its stairs): never fill those
        Set<Long> dug = new HashSet<>();
        for (StructureTemplate.StructureBlockInfo info : template.filterBlocks(templatePosition, settings, Blocks.AIR)) {
            if (info.pos().getY() < floorY) dug.add(ChunkPos.asLong(info.pos().getX(), info.pos().getZ()));
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = Math.max(box.minX(), chunkBox.minX()); x <= Math.min(box.maxX(), chunkBox.maxX()); x++) {
            for (int z = Math.max(box.minZ(), chunkBox.minZ()); z <= Math.min(box.maxZ(), chunkBox.maxZ()); z++) {
                // pack earth under the ground floor of the plot wherever the land dips away beneath it
                p.set(x, floorY, z);
                BlockState ground = level.getBlockState(p);
                if (!ground.isAir() && ground.getFluidState().isEmpty() && !dug.contains(ChunkPos.asLong(x, z))) {
                    for (int i = 1; i <= MAX_FILL; i++) {
                        p.set(x, floorY - i, z);
                        BlockState below = level.getBlockState(p);
                        if (!below.isAir() && !below.canBeReplaced() && below.getFluidState().isEmpty()) break;
                        level.setBlock(p, local[1], QUIET);
                    }
                }
                // a chimney the hillside buried keeps going up until it reaches open air
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    p.set(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (!(s.getBlock() instanceof ChimneyBlock) || !s.getValue(ChimneyBlock.TOP)) continue;
                    int added = 0;
                    BlockPos.MutableBlockPos up = p.mutable().move(0, 1, 0);
                    while (added < MAX_CHIMNEY && !level.getBlockState(up).isAir() && !level.getBlockState(up).canBeReplaced()) {
                        added++;
                        up.move(0, 1, 0);
                    }
                    if (added == 0) break;
                    level.setBlock(p, s.setValue(ChimneyBlock.TOP, false), QUIET);
                    for (int i = 1; i <= added + 1; i++) {
                        BlockState piece = s.setValue(ChimneyBlock.TOP, i == added + 1);
                        if (i == added + 1) {
                            // the part standing in the open has nothing beside it to reach out to
                            for (Direction d : Direction.Plane.HORIZONTAL) piece = piece.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), false);
                        }
                        level.setBlock(p.offset(0, i, 0), piece, QUIET);
                    }
                    break;
                }
                // terrain plants the template cut in half (the top of tall grass whose stem became a room) go quietly
                for (int y = box.minY(); y <= box.maxY() + 1; y++) {
                    p.set(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof BushBlock && !(s.getBlock() instanceof CropBlock) && !s.canSurvive(level, p)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
                    }
                }
            }
        }
        if (cover != null) shapeKnoll(level, chunkBox, land, local);
    }

    /** The box grown sideways by m blocks (shrunk, for m < 0). */
    static BoundingBox widen(BoundingBox b, int m) {
        return new BoundingBox(b.minX() - m, b.minY(), b.minZ() - m, b.maxX() + m, b.maxY(), b.maxZ() + m);
    }

    /** The top of the natural ground in each column of this chunk (under trees, plants and snow), x then z. */
    private static int[][] groundHeights(WorldGenLevel level, BoundingBox chunkBox) {
        int[][] out = new int[16][16];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = chunkBox.minX() + i, z = chunkBox.minZ() + j;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                p.set(x, y, z);
                while (y > level.getMinBuildHeight()) {
                    BlockState s = level.getBlockState(p);
                    if (!s.isAir() && !s.canBeReplaced() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && s.getFluidState().isEmpty()) break;
                    p.move(0, -1, 0);
                    y--;
                }
                out[i][j] = y;
            }
        }
        return out;
    }

    /**
     * Shapes the land round the entrance to the ground it landed on. Every column the template builds in ends up under
     * its cover height; from there the knoll falls away at SLOPE per block (with a little noise, so no two are alike)
     * until it meets the natural ground - so on a hillside it is just a bulge in the slope, and in a dip the ground rises
     * to it on every side. The garden stays level with the floor; in front of the house (and only there) the ground -
     * the knoll's slope and the land alike - rises away from the garden no faster than CUT per block, cut back where
     * it stood higher, so the garden opens onto the land instead of sitting in a pit. The result is smoothed over each column's neighbours. The earth is the chunk's own:
     * its top block (grass, sand, podzol...), a few blocks of its soil, then its stone; grass gets tufts and the odd
     * flower, and snow falls where the biome is cold.
     */
    private void shapeKnoll(WorldGenLevel level, BoundingBox chunkBox, int[][] ground, BlockState[] local) {
        Rotation rot = placeSettings.getRotation();
        Rotation back = switch (rot) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rot;
        };
        BlockPos pv = placeSettings.getRotationPivot();
        net.minecraft.core.Vec3i size = template.getSize();
        int w = size.getX(), d = size.getZ();
        int floorY = templatePosition.getY() + floor;
        // the columns that set a height, in world coordinates: x, z, least height (y), garden?
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        java.util.Map<Long, Integer> need = new java.util.HashMap<>();
        for (int lz = 0; lz < d; lz++) {
            for (int lx = 0; lx < w; lx++) {
                int h = cover[lx + lz * w];
                if (h == OPEN) continue;
                BlockPos at = StructureTemplate.transform(new BlockPos(lx, 0, lz), Mirror.NONE, rot, pv).offset(templatePosition);
                cells.add(new int[]{at.getX(), at.getZ(), floorY + Math.max(0, h), h == GARDEN ? 1 : 0});
                need.put(ChunkPos.asLong(at.getX(), at.getZ()), h == GARDEN ? Integer.MIN_VALUE : floorY + h);
            }
        }
        java.util.Map<Long, Integer> landCache = new java.util.HashMap<>();
        java.util.function.BiFunction<Integer, Integer, Integer> land = (x, z) -> {
            int i = x - chunkBox.minX(), j = z - chunkBox.minZ();
            if (i >= 0 && i < 16 && j >= 0 && j < 16) return ground[i][j];
            return landCache.computeIfAbsent(ChunkPos.asLong(x, z), k -> naturalTop(level, x, z));
        };
        // what the ground should be at a column, before smoothing
        java.util.function.BiFunction<Integer, Integer, Double> raw = (x, z) -> {
            Integer n = need.get(ChunkPos.asLong(x, z));
            if (n != null && n == Integer.MIN_VALUE) return (double) floorY;      // garden
            double cover = Double.NEGATIVE_INFINITY, toGarden = Double.POSITIVE_INFINITY;
            for (int[] c : cells) {
                double dx = x - c[0], dz = z - c[1], dist = Math.sqrt(dx * dx + dz * dz);
                cover = Math.max(cover, c[2] - SLOPE * dist);
                if (c[3] == 1) toGarden = Math.min(toGarden, dist);
            }
            double natural = land.apply(x, z), shaped = Math.max(cover + noise(x, z), natural);
            // in front of the house the garden's level rules: knoll and land alike rise from it no faster than CUT
            BlockPos l = StructureTemplate.transform(new BlockPos(x, 0, z).subtract(templatePosition), Mirror.NONE, back, pv);
            return l.getZ() < FRONT ? Math.min(shaped, floorY + CUT * toGarden) : shaped;
        };
        BoundingBox area = getBoundingBox();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = chunkBox.minX() + i, z = chunkBox.minZ() + j;
                if (x < area.minX() || x > area.maxX() || z < area.minZ() || z > area.maxZ()) continue;
                Integer n = need.get(ChunkPos.asLong(x, z));
                if (n != null && n == Integer.MIN_VALUE) continue;                 // the garden is the template's
                double sum = 0;
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) sum += raw.apply(x + a, z + b);
                }
                int top = (int) Math.round(sum / 9);
                if (n != null) top = Math.max(top, n);                              // never less cover than it needs
                int base = ground[i][j];
                long seed = net.minecraft.util.Mth.getSeed(x, 7, z);
                if (top > base) {
                    int soilDepth = 2 + (int) Math.floorMod(seed >> 8, 3L);
                    // where the house stands, earth only goes above its top block (n is that + 2): its rooms are air
                    // the template put there, not open ground to fill
                    int from = n != null ? Math.max(base + 1, n - 1) : base + 1;
                    for (int y = from; y <= top; y++) {
                        p.set(x, y, z);
                        BlockState here = level.getBlockState(p);
                        if (!here.isAir() && !here.canBeReplaced() || !here.getFluidState().isEmpty()) continue;   // the house itself
                        level.setBlock(p, y == top ? local[0] : top - y <= soilDepth ? local[1] : local[2], QUIET);
                    }
                } else if (top < base && n == null) {
                    // cut back (only ever natural ground in front of the house: n == null means the template has nothing here)
                    for (int y = base + 3; y > top; y--) {
                        p.set(x, y, z);
                        BlockState here = level.getBlockState(p);
                        if (here.isAir() || !here.getFluidState().isEmpty()) continue;
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
                    }
                    p.set(x, top, z);
                    if (!level.getBlockState(p).isAir()) level.setBlock(p, local[0], QUIET);
                } else {
                    continue;
                }
                // dress the new top: tufts and flowers on grass, snow where it's cold
                p.set(x, top, z);
                if (!level.getBlockState(p).equals(local[0])) continue;
                p.move(0, 1, 0);
                if (!level.getBlockState(p).isAir()) continue;
                if (level.getBiome(p).value().coldEnoughToSnow(p)) {
                    level.setBlock(p, Blocks.SNOW.defaultBlockState(), QUIET);
                    if (local[0].hasProperty(BlockStateProperties.SNOWY)) level.setBlock(p.below(), local[0].setValue(BlockStateProperties.SNOWY, true), QUIET);
                } else if (local[0].is(Blocks.GRASS_BLOCK)) {
                    int r = (int) Math.floorMod(seed >> 16, 1000L);
                    BlockState plant = r < 120 ? Blocks.GRASS.defaultBlockState() : r < 135 ? FLOWERS[r % FLOWERS.length].defaultBlockState() : null;
                    if (plant != null) level.setBlock(p, plant, QUIET);
                }
            }
        }
    }

    /** The top of the natural ground at a column (under trees, plants and snow). */
    private static int naturalTop(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (p.getY() > level.getMinBuildHeight()) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.canBeReplaced() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && s.getFluidState().isEmpty()) break;
            p.move(0, -1, 0);
        }
        return p.getY();
    }

    private static final net.minecraft.world.level.block.Block[] FLOWERS = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER,
            Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET};

    /** Smooth value noise in -1..1, about six blocks across. */
    private static double noise(int x, int z) {
        double fx = x / 6.0, fz = z / 6.0;
        int x0 = (int) Math.floor(fx), z0 = (int) Math.floor(fz);
        double tx = fx - x0, tz = fz - z0;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = rnd(x0, z0), b = rnd(x0 + 1, z0), c = rnd(x0, z0 + 1), e = rnd(x0 + 1, z0 + 1);
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + e * tx) * tz;
    }

    private static double rnd(int x, int z) {
        return (Math.floorMod(net.minecraft.util.Mth.getSeed(x, 113, z), 2001L) - 1000) / 1000.0;
    }
}