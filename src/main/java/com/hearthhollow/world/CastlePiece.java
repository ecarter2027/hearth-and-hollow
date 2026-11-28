package com.hearthhollow.world;

import com.hearthhollow.registry.ModBlocks;
import com.hearthhollow.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * A concentric castle (see CastleStructure), built a chunk at a time. In its own coordinates the courtyard ground is
 * y = 0, the centre (0, 0), and the main gate faces +z.
 * <ul>
 * <li>Land levelled inside the moat and blended out beyond it; a moat four deep and seven wide all round.</li>
 * <li>The outer curtain (120 square, 14 high): a battered stone plinth, buttresses, a corbelled parapet overhanging
 * the face with merlons and crenels, arrow loops, a wall walk with a low inner parapet and lanterns, reached by stair
 * flights from the bailey. Round towers - conical tiled roofs at the corners, battlements between - each with a door
 * at the ground, a spiral stair to the top and doorways onto the walk. A gatehouse of twin drum towers, a raised
 * portcullis, murder holes in the room above, and a drawbridge on chains.</li>
 * <li>The outer bailey: barracks, stables, a smithy, a chapel with stained glass and a bell turret, timber-framed
 * houses with jettied upper floors and chimneys, a well, gardens, lanes and lamp posts.</li>
 * <li>The inner curtain (54 square, 18 high) with its own towers, walk, flights and gate; inside it the great hall
 * (buttressed, tall windows, trestle tables, a hearth with chimney), a kitchen and an herb garden.</li>
 * <li>The keep: 25 square, five floors - hall and throne, armoury, the lord's chamber, library, treasury - joined by
 * stairs along its west wall up to the roof walk; string courses, pilasters, arched windows with sills and hoods,
 * corbelled battlements, and four turrets with conical roofs.</li>
 * </ul>
 * Panes, fences, walls and stairs are joined to their neighbours when painted (Blueprint).
 */
public class CastlePiece extends StructurePiece {
    private static final int QUIET = 2 | 16;
    /** Outer curtain half-width, height; inner curtain centre z, half-width, height; keep centre z, half, height. */
    static final int H = 60, WH = 14, IC = -18, I = 27, IWH = 18, KZ = -24, K = 12, KH = 35;
    private static final ResourceLocation WEAPONS = new ResourceLocation("minecraft", "chests/village/village_weaponsmith");
    private static final ResourceLocation ARMOUR = new ResourceLocation("minecraft", "chests/village/village_armorer");
    private static final ResourceLocation TOOLS = new ResourceLocation("minecraft", "chests/village/village_toolsmith");
    private static final ResourceLocation HOUSE = new ResourceLocation("minecraft", "chests/village/village_plains_house");
    private static final ResourceLocation TREASURY = new ResourceLocation("minecraft", "chests/stronghold_corridor");
    private static final ResourceLocation LIBRARY = new ResourceLocation("minecraft", "chests/stronghold_library");

    private final BlockPos centre;
    private final Rotation rot;
    private final long seed;

    public CastlePiece(BlockPos centre, int half, Rotation rot, long seed) {
        super(ModStructures.CASTLE_PIECE.get(), 0, new BoundingBox(centre.getX() - H - 28, centre.getY() - 10, centre.getZ() - H - 28,
                centre.getX() + H + 28, centre.getY() + KH + 22, centre.getZ() + H + 28));
        this.centre = centre;
        this.rot = rot;
        this.seed = seed;
    }

    public CastlePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(ModStructures.CASTLE_PIECE.get(), tag);
        this.centre = new BlockPos(tag.getInt("CX"), tag.getInt("CY"), tag.getInt("CZ"));
        this.rot = Rotation.valueOf(tag.getString("Rot"));
        this.seed = tag.getLong("Seed");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("CX", centre.getX());
        tag.putInt("CY", centre.getY());
        tag.putInt("CZ", centre.getZ());
        tag.putString("Rot", rot.name());
        tag.putLong("Seed", seed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        Blueprint b = new Blueprint(seed);
        shapeLand(level, chunkBox, b);
        new Plan(b).build();
        b.paint(level, chunkBox, centre, rot, random);
    }

    // ------------------------------------------------------------------------------------------------ the land
    private void shapeLand(WorldGenLevel level, BoundingBox chunkBox, Blueprint b) {
        int base = centre.getY();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = chunkBox.minX(); x <= chunkBox.maxX(); x++) {
            for (int z = chunkBox.minZ(); z <= chunkBox.maxZ(); z++) {
                BlockPos l = Blueprint.toLocal(x, 0, z, centre, rot);
                int d = Math.max(Math.abs(l.getX()), Math.abs(l.getZ()));
                if (d > H + 27) continue;
                int natural = naturalTop(level, x, z);
                BlockState top = level.getBlockState(p.set(x, natural, z));
                if (!top.is(BlockTags.DIRT) && !top.is(BlockTags.SAND) && !top.is(Blocks.SNOW_BLOCK)) top = Blocks.GRASS_BLOCK.defaultBlockState();
                boolean moat = d >= H + 4 && d <= H + 11;
                int ground;
                if (d <= H + 14) {
                    ground = moat ? base - 5 : base;
                } else {
                    double t = (d - (H + 14)) / 13.0;
                    ground = (int) Math.round(base + (natural - base) * t * t * (3 - 2 * t));
                }
                int sky = Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), natural) + 2;
                for (int y = ground + 1; y <= sky; y++) {
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isAir()) level.setBlock(p, Blueprint.AIR, QUIET);
                }
                for (int y = Math.min(natural, ground) - 6; y <= ground; y++) {
                    p.set(x, y, z);
                    BlockState here = level.getBlockState(p);
                    boolean empty = y > natural || here.isAir() || !here.getFluidState().isEmpty();
                    if (y == ground) {
                        level.setBlock(p, moat ? (b.noise(x, y, z) < 0.5 ? Blocks.GRAVEL.defaultBlockState() : Blocks.CLAY.defaultBlockState()) : top, QUIET);
                    } else if (empty) {
                        level.setBlock(p, y > ground - 4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState(), QUIET);
                    }
                }
                if (moat) {
                    for (int y = base - 4; y <= base - 1; y++) level.setBlock(p.set(x, y, z), Blocks.WATER.defaultBlockState(), QUIET);
                    // the banks are faced with stone, so the moat keeps its shape
                    if (d == H + 4 || d == H + 11) {
                        for (int y = base - 5; y <= base - 1; y++) level.setBlock(p.set(x, y, z), Blocks.COBBLESTONE.defaultBlockState(), QUIET);
                    }
                }
            }
        }
    }

    private static int naturalTop(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (p.getY() > level.getMinBuildHeight()) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.canBeReplaced() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && s.getFluidState().isEmpty()) break;
            p.move(0, -1, 0);
        }
        return p.getY();
    }

    // ------------------------------------------------------------------------------------------------ the plan
    private static final class Plan {
        final Blueprint b;
        final BlockState air = Blueprint.AIR;
        final BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState(), darkPlanks = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        final BlockState lantern = Blocks.LANTERN.defaultBlockState(), hanging = lantern.setValue(LanternBlock.HANGING, true);
        final BlockState brickStairs = Blocks.STONE_BRICK_STAIRS.defaultBlockState(), brickSlab = Blocks.STONE_BRICK_SLAB.defaultBlockState();
        final BlockState brickWall = Blocks.STONE_BRICK_WALL.defaultBlockState(), trim = Blocks.POLISHED_ANDESITE.defaultBlockState();
        final BlockState pane = Blocks.GLASS_PANE.defaultBlockState(), log = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
        final BlockState tiles = Blocks.DEEPSLATE_TILES.defaultBlockState(), tileStairs = Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState();

        Plan(Blueprint b) {
            this.b = b;
        }

        /** A Hearth & Hollow block, turned to face `facing` (where it has a facing). */
        static BlockState hh(String name, Direction facing) {
            Block block = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hearthhollow", name));
            BlockState s = block == null ? Blocks.AIR.defaultBlockState() : block.defaultBlockState();
            if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) {
                s = s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, facing);
            }
            return s;
        }

        void furn(int x, int y, int z, String name, Direction facing) {
            b.set(x, y, z, hh(name, facing));
        }

        BlockState chandelier() {
            return hh("chandelier", Direction.NORTH);
        }

        /** Weathered stone: mostly stone brick, some mossy and cracked, a little cobble and andesite. */
        BlockState stone(int x, int y, int z) {
            double n = b.noise(x, y, z);
            if (y <= 1 && n < 0.25) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            return n < 0.66 ? Blocks.STONE_BRICKS.defaultBlockState() : n < 0.78 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
                    : n < 0.89 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : n < 0.95 ? Blocks.ANDESITE.defaultBlockState()
                    : Blocks.COBBLESTONE.defaultBlockState();
        }

        static BlockState stair(BlockState s, Direction facing, boolean upsideDown) {
            return s.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
        }

        static Direction outward(int dx, int dz) {
            return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST) : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
        }

        void build() {
            curtain(0, H, WH, true);
            curtain(IC, I, IWH, false);
            gatehouse(H, WH, true);
            gatehouse(IC + I, IWH, false);
            // outer towers: conical roofs at the corners, battlements between, the twin drums at the gate
            for (int sx : new int[]{-1, 1}) {
                for (int sz : new int[]{-1, 1}) tower(sx * H, sz * H, 7, WH + 12, true, 0, H, WH);
                tower(sx * H, -20, 6, WH + 7, false, 0, H, WH);
                tower(sx * H, 22, 6, WH + 7, false, 0, H, WH);
                tower(sx * 22, -H, 6, WH + 7, false, 0, H, WH);
                tower(sx * 9, H, 6, WH + 9, false, 0, H, WH);
                // inner towers at the inner curtain's corners and gate
                tower(sx * I, IC - I, 6, IWH + 10, true, IC, I, IWH);
                tower(sx * I, IC + I, 6, IWH + 10, true, IC, I, IWH);
                tower(sx * 8, IC + I, 5, IWH + 6, false, IC, I, IWH);
            }
            // stair flights up onto the walks
            flight(-H + 3, 44, 0, -1, -1, 0, WH, Direction.NORTH);
            flight(H - 3, 44, 0, -1, 1, 0, WH, Direction.NORTH);
            flight(-6, -H + 3, 1, 0, 0, -1, WH, Direction.EAST);
            flight(17, H - 3, 1, 0, 0, 1, WH, Direction.EAST);
            flight(-17, H - 3, -1, 0, 0, 1, WH, Direction.WEST);
            // (the inner walk is reached by the spiral stairs of the inner towers, which leaves the inner ward's sides clear)
            lanes();
            keep();
            // the inner ward: a three-wide way is kept all round the keep and along the inside of the inner curtain
            greatHall(16, 21, -8, 5);
            kitchen(-21, -16, -38, -28);
            storehouse(16, 21, -38, -28);
            herbGarden(-21, -16, -24, -10);
            barracks(-48, -36, -40, -12);
            stables(38, 50, -40, -12);
            chapel(39, 52, 16, 30);
            smithy(36, 46, 39, 49);
            house(-50, -42, 18, 26, 0);
            house(-50, -42, 40, 48, 1);
            house(-34, -26, 40, 48, 2);
            well(-14, 26);
            gardens(10, 24, 16, 27);
        }

        // ---------------------------------------------------------------------------------------- walls
        /** A curtain wall round (0, cz), half-width hw, its walk on top at `height`; outer: the gate gap faces +z. */
        void curtain(int cz, int hw, int height, boolean outer) {
            int gateZ = cz + hw;
            b.add(-hw - 1, -3, cz - hw - 1, hw + 1, height + 3, cz + hw + 1, (x, y, z) -> {
                int ax = Math.abs(x), az = Math.abs(z - cz), d = Math.max(ax, az);
                int along = ax >= az ? z - cz : x;
                Direction out = outward(x, z - cz);
                boolean gate = z >= gateZ - 3 && Math.abs(x) <= 3;
                if (d <= hw && d >= hw - 2) {
                    // the wall itself
                    if (y > height) {
                        // the low inner parapet along the walk (gaps where the flights arrive)
                        if (y == height + 1 && d == hw - 2 && !gate && Math.floorMod(along, 22) != 11) return brickWall;
                        if (y == height + 1 && d == hw - 2 && Math.floorMod(along, 12) == 6 && !gate) return lantern;
                        return null;
                    }
                    if (gate && y >= 1 && y <= 7) return null;        // the gatehouse makes the gate
                    if (y == height - 1 && d == hw) return trim;      // a string course under the parapet
                    if (d == hw && (y == 6 || y == 7) && Math.floorMod(along, 10) == 5) return air;   // arrow loops
                    return stone(x, y, z);
                }
                if (d == hw + 1) {
                    // the face: batter at the foot, buttresses, the corbelled overhanging parapet
                    if (gate) return null;
                    if (y == 0) return stone(x, y, z);
                    if (y == 1) return stair(brickStairs, out.getOpposite(), false);
                    boolean buttress = Math.floorMod(along, 10) == 0 || Math.floorMod(along, 10) == 1;
                    if (buttress && y >= 2 && y <= height - 4) return stone(x, y, z);
                    if (buttress && y == height - 3) return stair(brickStairs, out.getOpposite(), false);
                    if (y == height) return Math.floorMod(along, 2) == 0 ? stair(brickStairs, out.getOpposite(), true) : null;   // corbels
                    if (y == height + 1) return stone(x, y, z);                                                                  // parapet
                    if (y == height + 2 || y == height + 3) return Math.floorMod(along, 3) != 0 ? stone(x, y, z) : null;       // merlons
                    if (y == height + 1) return null;
                }
                return null;
            });
            // the walk's floor between the parapets
            b.add(-hw, height, cz - hw, hw, height, cz + hw, (x, y, z) -> {
                int d = Math.max(Math.abs(x), Math.abs(z - cz));
                return d >= hw - 2 && d <= hw && !(z >= gateZ - 3 && Math.abs(x) <= 3) ? Blocks.STONE_BRICKS.defaultBlockState() : null;
            });
        }

        /**
         * A stair flight up to a wall walk: two wide against the wall's inner face (the wall on side (wx, wz) of the cell
         * at (x0, z0)), climbing along (dx, dz) a block a step to the walk's height, a railing on its open side, and the
         * inner parapet opened where it arrives.
         */
        void flight(int x0, int z0, int dx, int dz, int wx, int wz, int height, Direction up) {
            for (int i = 0; i < height; i++) {
                int y = i + 1;
                for (int w = 0; w <= 2; w++) {
                    int x = x0 + dx * i - wx * w, z = z0 + dz * i - wz * w;
                    b.box(x, 1, z, x, y - 1, z, (px, py, pz) -> stone(px, py, pz));
                    if (w == 2) {
                        b.set(x, y, z, stone(x, y, z));
                        b.set(x, y + 1, z, brickWall);                       // the railing
                    } else {
                        b.set(x, y, z, stair(brickStairs, up, false));
                        b.box(x, y + 1, z, x, y + 3, z, air);
                    }
                }
            }
            for (int i = height - 3; i < height; i++) {
                b.box(x0 + dx * i + wx, height + 1, z0 + dz * i + wz, x0 + dx * i + wx, height + 2, z0 + dz * i + wz, air);   // onto the walk
            }
        }

        // ---------------------------------------------------------------------------------------- towers
        /**
         * A round tower about (cx, cz), radius r, its top at `top`: a shell two thick, a spiral stair round a central
         * pillar from the ground to the top, a door at the foot facing the bailey (toward the castle's middle), doorways
         * onto the walks of the curtain (round (0, wcz), half wh, walk at wHeight) wherever it meets the tower, arrow
         * loops, and either a conical tiled roof on corbels or battlements.
         */
        void tower(int cx, int cz, int r, int top, boolean cone, int wcz, int wh, int wHeight) {
            int in = r - 2;
            b.cylinder(cx, cz, -3, top, r, 0, (x, y, z) -> {
                double d = Math.sqrt(sq(x - cx) + sq(z - cz));
                if (d <= in + 0.4 && y >= 1 && y <= top) {
                    if (x == cx && z == cz) return stone(x, y, z);                              // the newel
                    if (y == wHeight || y == top && !cone) return ring(x - cx, z - cz) >= 0 ? null : planks;  // floors, stair holes
                    return null;                                                                  // the stair fills in below
                }
                if (y == 0 && d > in + 0.4) return stone(x, y, z);
                if (d > r - 1 && (y % 6 == 4 || y % 6 == 5) && y > 2 && y < top - 2 && ((x - cx) == 0 || (z - cz) == 0)) return air;   // loops
                return stone(x, y, z);
            });
            // the spiral: one step a block up, round the eight cells about the newel
            int[][] ringXZ = RING;
            for (int y = 1; y <= top; y++) {
                int i = (y - 1) % 8;
                int[] c = ringXZ[i], nxt = ringXZ[(i + 1) % 8];
                Direction up = Direction.fromDelta(nxt[0] - c[0], 0, nxt[1] - c[1]);
                b.set(cx + c[0], y, cz + c[1], stair(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), up == null ? Direction.NORTH : up, false));
                for (int k = 1; k <= 3; k++) {
                    if (y + k <= top) b.set(cx + c[0], y + k, cz + c[1], air);
                }
            }
            // the door at the foot, into the bailey: straight toward the middle, or for a corner tower out of its side,
            // shifted off the wall line into the bailey
            int rx = cx, rz = cz - wcz;
            boolean corner = Math.abs(rx) >= wh - 2 && Math.abs(rz) >= wh - 2;
            Direction doorDir = Math.abs(rx) >= Math.abs(rz) ? (rx > 0 ? Direction.WEST : Direction.EAST) : (rz > 0 ? Direction.NORTH : Direction.SOUTH);
            int offX = 0, offZ = 0;
            if (corner) {
                if (doorDir.getAxis() == Direction.Axis.X) offZ = -Integer.signum(rz) * (in - 1);
                else offX = -Integer.signum(rx) * (in - 1);
            }
            int doorK = 0;
            for (int k = 0; k <= r + 1; k++) {
                int x = cx + doorDir.getStepX() * k + offX, z = cz + doorDir.getStepZ() * k + offZ;
                double d = Math.sqrt(sq(x - cx) + sq(z - cz));
                if (d < in - 0.6) continue;
                b.box(x, 1, z, x, 3, z, air);
                if (d <= r + 0.4) doorK = k;
            }
            int dxx = cx + doorDir.getStepX() * doorK + offX, dzz = cz + doorDir.getStepZ() * doorK + offZ;
            b.door(dxx, 1, dzz, Blocks.SPRUCE_DOOR.defaultBlockState(), doorDir);
            b.set(dxx + doorDir.getStepX() * 2, 3, dzz + doorDir.getStepZ() * 2, Blocks.LANTERN.defaultBlockState());
            // doorways onto the walk where the curtain meets the tower
            for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int wx = cx + dir[0] * (r + 1), wz = cz + dir[1] * (r + 1);
                int dw = Math.max(Math.abs(wx), Math.abs(wz - wcz));
                if (dw < wh - 2 || dw > wh) continue;
                boolean alongX = dir[0] != 0;
                int line = alongX ? (Math.abs(cz - wcz) >= wh - 2 ? wcz + Integer.signum(cz - wcz) * (wh - 1) : cz)
                        : (Math.abs(cx) >= wh - 2 ? Integer.signum(cx) * (wh - 1) : cx);
                for (int k = in; k <= r + 1; k++) {
                    int x = alongX ? cx + dir[0] * k : line, z = alongX ? line : cz + dir[1] * k;
                    if (Math.sqrt(sq(x - cx) + sq(z - cz)) < in + 0.4) continue;
                    b.box(x, wHeight + 1, z, x, wHeight + 3, z, air);
                }
            }
            if (cone) {
                // corbels, an eave and a cone of deepslate tiles, and a finial
                b.cylinder(cx, cz, top, top, r + 1, 1, (x, y, z) -> stair(brickStairs, outward(x - cx, z - cz).getOpposite(), true));
                for (int j = 0; ; j++) {
                    double rr = r + 1 - j * 0.75;
                    if (rr < 0.6) {
                        b.set(cx, top + 1 + j, cz, tiles);
                        b.box(cx, top + 2 + j, cz, cx, top + 3 + j, cz, Blocks.SPRUCE_FENCE.defaultBlockState());
                        b.set(cx, top + 4 + j, cz, Blocks.LIGHTNING_ROD.defaultBlockState());
                        break;
                    }
                    final double outer = rr;
                    final int layer = j;
                    b.cylinder(cx, cz, top + 1 + j, top + 1 + j, outer, 0, (x, y, z) -> {
                        double d = Math.sqrt(sq(x - cx) + sq(z - cz));
                        if (d > outer - 1) return stair(tileStairs, outward(cx - x, cz - z), false);   // tall side toward the middle
                        return layer <= 2 && d <= outer - 2 ? air : tiles;                        // hollow at the bottom
                    });
                }
                b.set(cx, top, cz, hanging);
            } else {
                // a battlemented top, corbelled out a block
                b.cylinder(cx, cz, top - 1, top - 1, r + 1, 1, (x, y, z) -> stair(brickStairs, outward(x - cx, z - cz).getOpposite(), true));
                b.cylinder(cx, cz, top, top, r + 1, 1, (x, y, z) -> stone(x, y, z));
                b.cylinder(cx, cz, top + 1, top + 2, r + 1, 1, (x, y, z) -> ((x + z) & 1) == 0 ? stone(x, y, z) : null);
                b.set(cx + 2, top + 1, cz, lantern);
            }
        }

        static final int[][] RING = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

        static int ring(int dx, int dz) {
            for (int i = 0; i < 8; i++) if (RING[i][0] == dx && RING[i][1] == dz) return i;
            return -1;
        }

        static double sq(double v) {
            return v * v;
        }

        // ---------------------------------------------------------------------------------------- gatehouses
        /** A gatehouse astride the curtain at z = gz: a vaulted passage, portcullis, the room above with murder holes. */
        void gatehouse(int gz, int height, boolean outer) {
            int z0 = gz - 4, z1 = gz + 2, hx = 4;
            b.add(-hx, 0, z0, hx, height + 6, z1, (x, y, z) -> {
                int ax = Math.abs(x);
                if (y == 0) return ax <= 2 ? Blocks.COBBLESTONE.defaultBlockState() : stone(x, y, z);
                if (ax <= 2 && y <= 6 || ax <= 1 && y == 7) return air;                                         // the passage
                if (ax == 2 && y == 7) return stair(brickStairs, x > 0 ? Direction.WEST : Direction.EAST, true);  // the arch
                if (y == height + 6) return ax == hx || z == z0 || z == z1 ? (((x + z) & 1) == 0 ? stone(x, y, z) : null) : null;
                if (y == height + 5) return stone(x, y, z);
                if (ax < hx && z > z0 && z < z1 && y >= 9 && y <= height + 4) return air;                      // the room above
                if (y == 8 && ax == 0 && (z == gz - 2 || z == gz)) return air;                                    // murder holes
                if (z == z1 && y >= 10 && y <= 11 && (ax == 1 || ax == 3)) return air;                            // arrow loops
                return stone(x, y, z);
            });
            b.box(-2, 6, gz + 1, 2, 7, gz + 1, Blocks.IRON_BARS.defaultBlockState());                       // the portcullis, raised
            b.box(3, 9, gz + 1, 3, height + 5, gz + 1, Blocks.LADDER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.NORTH));             // up to the roof
            furn(-3, 9, gz - 2, "dark_oak_bench", Direction.EAST);
            b.chest(-3, 9, gz, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST), WEAPONS);
            b.set(0, height + 4, gz - 1, hanging);
            b.set(-3, 4, gz + 3, Blocks.LANTERN.defaultBlockState());
            b.set(3, 4, gz + 3, Blocks.LANTERN.defaultBlockState());
            if (outer) {
                // the drawbridge, on chains
                b.box(-2, 0, gz + 3, 2, 0, gz + 12, planks);
                for (int x : new int[]{-3, 3}) {
                    b.box(x, 0, gz + 3, x, 0, gz + 12, Blocks.SPRUCE_LOG.defaultBlockState());
                    b.box(x, 1, gz + 3, x, 1, gz + 12, Blocks.SPRUCE_FENCE.defaultBlockState());
                    b.box(x, 2, gz + 2, x, 8, gz + 2, Blocks.CHAIN.defaultBlockState());
                }
            }
        }

        // ---------------------------------------------------------------------------------------- lanes
        void lanes() {
            Blueprint.Fill paving = (x, y, z) -> {
                double n = b.noise(x, y, z);
                return n < 0.5 ? Blocks.COBBLESTONE.defaultBlockState() : n < 0.8 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState();
            };
            b.box(-2, 0, IC + I + 3, 2, 0, H - 4, paving);           // gate to inner gate
            b.box(-2, 0, KZ + K + 1, 2, 0, IC + I - 4, paving);      // inner gate to keep
            b.box(-46, 0, 34, 46, 0, 35, paving);                     // the lane across the outer bailey
            b.box(-38, 0, -10, -36, 0, 34, paving);
            b.box(34, 0, -10, 36, 0, 34, paving);
            for (int z = IC + I + 7; z < H - 4; z += 9) {
                for (int x : new int[]{-4, 4}) lampPost(x, z);
            }
            for (int x = -40; x <= 40; x += 12) if (Math.abs(x) > 6) lampPost(x, 37);
        }

        void lampPost(int x, int z) {
            b.set(x, 1, z, Blocks.COBBLESTONE_WALL.defaultBlockState());
            b.box(x, 2, z, x, 3, z, Blocks.SPRUCE_FENCE.defaultBlockState());
            b.set(x, 4, z, lantern);
        }

        // ---------------------------------------------------------------------------------------- the keep
        void keep() {
            int[] floors = {7, 14, 21, 28};
            int x0 = -K, x1 = K, z0 = KZ - K, z1 = KZ + K;
            b.add(x0 - 1, -3, z0 - 1, x1 + 1, KH + 3, z1 + 1, (x, y, z) -> {
                int ax = Math.abs(x), az = Math.abs(z - KZ), d = Math.max(ax, az);
                int along = ax >= az ? z - KZ : x;
                Direction out = outward(x, z - KZ);
                boolean door = z >= z1 - 2 && Math.abs(x) <= 1 && y >= 1 && y <= 4;
                if (d == K + 1) {
                    // the face: batter, pilasters, string courses, window sills and hoods, corbels and battlements
                    if (Math.abs(x) <= 2 && z > KZ && y <= 5) return y == 5 ? stair(brickStairs, out.getOpposite(), true) : null;
                    if (y == 0) return stone(x, y, z);
                    if (y == 1) return stair(brickStairs, out.getOpposite(), false);
                    for (int f : floors) if (y == f) return stair(brickStairs, out.getOpposite(), true);
                    int w = window(along, y);
                    if (w == 1) return brickSlab.setValue(SlabBlock.TYPE, SlabType.TOP);
                    if (w == 5) return stair(brickStairs, out.getOpposite(), true);
                    if (Math.floorMod(along, 8) == 0 && y < KH - 1) return trim;
                    if (y == KH) return Math.floorMod(along, 2) == 0 ? stair(brickStairs, out.getOpposite(), true) : null;
                    if (y == KH + 1) return stone(x, y, z);
                    if (y == KH + 2 || y == KH + 3) return Math.floorMod(along, 3) != 0 ? stone(x, y, z) : null;
                    return null;
                }
                if (d > K) return null;
                boolean shell = d >= K - 2;
                if (shell) {
                    if (y > KH) return null;
                    if (door) return air;
                    int w = window(along, y);
                    if (w >= 2 && w <= 4) return d == K ? pane : air;
                    return stone(x, y, z);
                }
                if (y <= 0) return y == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : stone(x, y, z);
                if (y == KH) return stairHole(x, z, KH) ? air : stone(x, y, z);
                if (y > KH) return null;
                for (int f : floors) if (y == f) return stairHole(x, z, f) ? air : darkPlanks;
                return air;
            });
            // the stairs, all up the west wall: seven steps a floor, the same footprint each time
            for (int f = 0; f < KH; f += 7) {
                for (int i = 1; i <= 7; i++) {
                    int z = KZ + 6 - i;
                    for (int x = -K + 3; x <= -K + 4; x++) {
                        b.set(x, f + i, z, stair(brickStairs, Direction.NORTH, false));
                        if (i > 1) b.set(x, f + i - 1, z, stone(x, f + i - 1, z));    // each step on the one before
                    }
                }
            }
            b.door(-1, 1, z1, Blocks.DARK_OAK_DOOR.defaultBlockState(), Direction.SOUTH);
            b.door(1, 1, z1, Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HINGE,
                    net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT), Direction.SOUTH);
            b.box(-2, 0, z1 + 2, 2, 0, z1 + 3, Blocks.STONE_BRICKS.defaultBlockState());   // the threshold
            // corner turrets, carried up past the roof with conical caps
            for (int sx : new int[]{-1, 1}) {
                for (int sz : new int[]{-1, 1}) {
                    int tx = sx * K, tz = KZ + sz * K;
                    b.cylinder(tx, tz, -3, KH + 6, 3, 0, (x, y, z) -> stone(x, y, z));
                    b.cylinder(tx, tz, KH + 6, KH + 6, 4, 1, (x, y, z) -> stair(brickStairs, outward(x - tx, z - tz).getOpposite(), true));
                    for (int j = 0; j < 6; j++) {
                        double rr = 4 - j * 0.75;
                        if (rr < 0.6) {
                            b.set(tx, KH + 7 + j, tz, tiles);
                            b.set(tx, KH + 8 + j, tz, Blocks.LIGHTNING_ROD.defaultBlockState());
                            break;
                        }
                        final double outer = rr;
                        b.cylinder(tx, tz, KH + 7 + j, KH + 7 + j, outer, 0, (x, y, z) ->
                                Math.sqrt(sq(x - tx) + sq(z - tz)) > outer - 1 ? stair(tileStairs, outward(tx - x, tz - z), false) : tiles);
                    }
                }
            }
            // the flag on the roof
            b.box(0, KH + 1, KZ, 0, KH + 9, KZ, Blocks.SPRUCE_FENCE.defaultBlockState());
            b.box(1, KH + 6, KZ, 5, KH + 8, KZ, (x, y, z) -> y == KH + 7 && x % 2 == 0 ? Blocks.YELLOW_WOOL.defaultBlockState() : Blocks.RED_WOOL.defaultBlockState());

            // the stairwell stays clear on every floor: x -9..-8, z KZ-2 .. KZ+6
            // ground floor: the hall and throne - a runner to the dais, pillars, benches down the side, chandeliers
            b.box(-1, 1, z0 + 4, 1, 1, z1 - 3, Blocks.RED_CARPET.defaultBlockState());
            b.box(-2, 1, z0 + 3, 2, 1, z0 + 3, Blocks.POLISHED_ANDESITE.defaultBlockState());              // the dais
            b.set(0, 2, z0 + 3, stair(Blocks.QUARTZ_STAIRS.defaultBlockState(), Direction.NORTH, false));
            b.set(-1, 2, z0 + 3, Blocks.GOLD_BLOCK.defaultBlockState());
            b.set(1, 2, z0 + 3, Blocks.GOLD_BLOCK.defaultBlockState());
            b.box(-2, 3, z0 + 3, 2, 6, z0 + 3, (x, y, z) -> Math.abs(x) <= 1 ? (y >= 5 || Math.abs(x) == 1 ? Blocks.RED_WOOL.defaultBlockState()
                    : Blocks.YELLOW_WOOL.defaultBlockState()) : null);   // the cloth of estate behind the throne
            furn(-2, 2, z0 + 3, "candelabra", Direction.SOUTH);
            furn(2, 2, z0 + 3, "candelabra", Direction.SOUTH);
            for (int px : new int[]{-5, 5}) {
                for (int pz = z0 + 6; pz <= z1 - 5; pz += 5) b.box(px, 1, pz, px, 6, pz, Blocks.POLISHED_ANDESITE.defaultBlockState());
            }
            for (int pz = z0 + 6; pz <= z1 - 5; pz += 5) b.set(0, 6, pz, chandelier());
            for (int pz = z0 + 5; pz <= z1 - 4; pz += 2) furn(8, 1, pz, "dark_oak_bench", Direction.WEST);
            furn(-7, 1, z0 + 4, "dark_oak_table", Direction.NORTH);
            furn(-7, 2, z0 + 4, "teapot", Direction.SOUTH);
            furn(-6, 1, z0 + 4, "dark_oak_chair", Direction.WEST);
            // armoury: weapon chests along the north wall, a map table, the smith's corner
            for (int i = -6; i <= 6; i += 3) {
                b.chest(i, 8, z0 + 3, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), i % 2 == 0 ? WEAPONS : ARMOUR);
            }
            furn(0, 8, KZ, "dark_oak_table", Direction.NORTH);
            furn(1, 8, KZ, "dark_oak_table", Direction.NORTH);
            furn(0, 9, KZ, "candelabra", Direction.NORTH);
            furn(1, 9, KZ, "tankards", Direction.NORTH);
            furn(0, 8, KZ + 1, "dark_oak_chair", Direction.NORTH);
            furn(1, 8, KZ + 1, "dark_oak_chair", Direction.NORTH);
            furn(0, 8, KZ - 1, "dark_oak_chair", Direction.SOUTH);
            furn(1, 8, KZ - 1, "dark_oak_chair", Direction.SOUTH);
            b.set(6, 8, KZ, Blocks.ANVIL.defaultBlockState());
            b.set(6, 8, KZ + 2, Blocks.SMITHING_TABLE.defaultBlockState());
            b.set(6, 8, KZ - 2, Blocks.GRINDSTONE.defaultBlockState());
            b.box(8, 8, KZ - 6, 8, 9, KZ + 6, Blocks.BARREL.defaultBlockState());
            b.set(0, 13, KZ, chandelier());
            // the lord's chamber: the bed against the north wall between nightstands, a hearth with armchairs, a desk
            bed(0, 15, z0 + 4, Direction.NORTH, Blocks.RED_BED.defaultBlockState());
            furn(-1, 15, z0 + 3, "dark_oak_nightstand", Direction.SOUTH);
            furn(1, 15, z0 + 3, "dark_oak_nightstand", Direction.SOUTH);
            furn(-1, 16, z0 + 3, "candelabra", Direction.SOUTH);
            furn(1, 16, z0 + 3, "firefly_jar", Direction.SOUTH);
            b.box(-1, 15, z0 + 6, 1, 15, z0 + 7, hh("red_woven_rug", Direction.NORTH));
            furn(-4, 15, z0 + 3, "dark_oak_cupboard", Direction.SOUTH);
            b.chest(4, 15, z0 + 3, hh("dark_oak_dresser", Direction.SOUTH), HOUSE);
            furn(-3, 15, z0 + 3, "dark_oak_bookshelf", Direction.SOUTH);
            furn(3, 15, z0 + 3, "dark_oak_bookshelf", Direction.SOUTH);
            furn(9, 15, KZ, "cottage_hearth", Direction.WEST);
            furn(9, 15, KZ + 2, "firewood_stack", Direction.WEST);
            furn(7, 15, KZ, "dark_oak_coffee_table", Direction.NORTH);
            furn(7, 16, KZ, "teapot", Direction.WEST);
            furn(6, 15, KZ - 1, "red_armchair", Direction.EAST);
            furn(6, 15, KZ + 1, "green_armchair", Direction.EAST);
            b.box(8, 15, KZ - 1, 8, 15, KZ + 1, hh("red_woven_rug", Direction.NORTH));
            furn(0, 15, z1 - 3, "dark_oak_writing_desk", Direction.NORTH);
            furn(0, 16, z1 - 3, "candelabra", Direction.NORTH);
            furn(0, 15, z1 - 4, "dark_oak_chair", Direction.SOUTH);
            b.set(0, 20, KZ, chandelier());
            // library: shelves all round, reading desks, armchairs, the lectern
            b.add(-K + 3, 22, z0 + 3, K - 3, 23, z1 - 3, (x, y, z) -> {
                boolean edge = Math.abs(x) == K - 3 || z == z0 + 3 || z == z1 - 3;
                if (!edge || x <= -K + 5) return null;
                return Math.abs(x) <= 1 ? null : Blocks.BOOKSHELF.defaultBlockState();
            });
            b.set(0, 22, KZ, Blocks.LECTERN.defaultBlockState());
            for (int dz : new int[]{-4, 4}) {
                furn(4, 22, KZ + dz, "dark_oak_writing_desk", Direction.WEST);
                furn(4, 23, KZ + dz, "candelabra", Direction.WEST);
                furn(3, 22, KZ + dz, "dark_oak_chair", Direction.EAST);
            }
            furn(-3, 22, KZ - 3, "red_armchair", Direction.SOUTH);
            furn(-3, 22, KZ + 3, "green_armchair", Direction.NORTH);
            b.box(-1, 22, KZ - 2, 1, 22, KZ + 2, hh("blue_woven_rug", Direction.NORTH));
            b.box(-1, 22, KZ, -1, 22, KZ, Blocks.AIR.defaultBlockState());
            b.chest(6, 22, KZ, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST), LIBRARY);
            b.set(0, 27, KZ, chandelier());
            // treasury: the strongboxes, kegs and crates
            b.chest(-2, 29, z0 + 3, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), TREASURY);
            b.chest(2, 29, z0 + 3, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), TREASURY);
            b.box(-1, 29, z0 + 3, 1, 29, z0 + 3, Blocks.GOLD_BLOCK.defaultBlockState());
            for (int x = 4; x <= 8; x += 2) furn(x, 29, z0 + 3, "keg", Direction.SOUTH);
            for (int z = KZ - 2; z <= KZ + 6; z += 2) furn(8, 29, z, "wooden_crate", Direction.WEST);
            b.set(0, 34, KZ, chandelier());
        }

        /** The keep's stairwell: the cells of a floor left open over the flight below it. */
        static boolean stairHole(int x, int z, int floorY) {
            return x >= -K + 3 && x <= -K + 4 && z <= KZ + 5 && z >= KZ - 1;
        }

        /** Keep windows: arched, three tall, a sill below and a hood above. 1 = sill, 2..4 = glass, 5 = hood, 0 none. */
        static int window(int along, int y) {
            if (Math.floorMod(along, 8) != 4 || Math.abs(along) > K - 3) return 0;
            int f = Math.floorMod(y, 7);
            return f >= 1 && f <= 5 && y < KH - 1 ? f : 0;
        }

        void bed(int x, int y, int z, Direction facing, BlockState bed) {
            BlockState s = bed.setValue(BedBlock.FACING, facing);
            b.set(x, y, z, s.setValue(BedBlock.PART, BedPart.FOOT));
            b.set(x + facing.getStepX(), y, z + facing.getStepZ(), s.setValue(BedBlock.PART, BedPart.HEAD));
        }

        // ---------------------------------------------------------------------------------------- buildings
        /** A stone hall (ridge along z): walls `wall` high with buttresses, tall windows, a roof of dark oak. */
        void hall(int x0, int x1, int z0, int z1, int wall, Direction doorSide, BlockState glass) {
            int mz = (z0 + z1) / 2, doorX = doorSide == Direction.EAST ? x1 : x0;
            b.box(x0, 0, z0, x1, 0, z1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            b.add(x0 - 1, 1, z0, x1 + 1, wall, z1, (x, y, z) -> {
                boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
                if (x < x0 || x > x1) {
                    // buttresses on the long sides, stepping in at the top
                    if (Math.floorMod(z - z0, 4) != 0 || z == z0 || z == z1) return null;
                    return y < wall - 1 ? stone(x, y, z) : y == wall - 1 ? stair(brickStairs, x < x0 ? Direction.EAST : Direction.WEST, false) : null;
                }
                if (!ex && !ez) return air;
                if (ex && ez) return stone(x, y, z);
                if (x == doorX && z == mz && y <= 2) return null;
                if (ex && Math.floorMod(z - z0, 4) == 2 && y >= 2 && y <= wall - 2) return glass;
                return stone(x, y, z);
            });
            b.door(doorX, 1, mz, Blocks.OAK_DOOR.defaultBlockState(), doorSide);
            roof(x0, x1, z0, z1, wall, Blocks.DARK_OAK_STAIRS.defaultBlockState(), Blocks.DARK_OAK_SLAB.defaultBlockState(), darkPlanks);
        }

        /** A pitched roof, ridge along z, overhanging a block, gable ends filled. */
        void roof(int x0, int x1, int z0, int z1, int wallTop, BlockState stairs, BlockState slab, BlockState gable) {
            for (int j = 0; ; j++) {
                int xa = x0 - 1 + j, xb = x1 + 1 - j, y = wallTop + 1 + j;
                if (xa > xb) break;
                if (xa == xb) {
                    b.box(xa, y, z0 - 1, xa, y, z1 + 1, slab);
                    break;
                }
                b.box(xa, y, z0 - 1, xa, y, z1 + 1, stair(stairs, Direction.EAST, false));
                b.box(xb, y, z0 - 1, xb, y, z1 + 1, stair(stairs, Direction.WEST, false));
                if (xb - xa > 1) {
                    b.box(xa + 1, y, z0, xb - 1, y, z0, gable);
                    b.box(xa + 1, y, z1, xb - 1, y, z1, gable);
                }
            }
        }

        void greatHall(int x0, int x1, int z0, int z1) {
            hall(x0, x1, z0, z1, 8, Direction.WEST, Blocks.GLASS_PANE.defaultBlockState());
            int tx = x0 + 3;
            // the high table down the hall, chairs either side, the hearth at its head, tie beams carrying chandeliers
            for (int z = z0 + 3; z <= z1 - 2; z++) {
                furn(tx, 1, z, "dark_oak_table", Direction.NORTH);
                furn(tx - 1, 1, z, "dark_oak_chair", Direction.EAST);
                furn(tx + 1, 1, z, "dark_oak_chair", Direction.WEST);
            }
            String[] dishes = {"berry_pie", "bread_basket", "cheese_wheel", "tankards", "apple_basket", "teapot"};
            for (int z = z0 + 3, i = 0; z <= z1 - 2; z += 2, i++) furn(tx, 2, z, dishes[i % dishes.length], Direction.NORTH);
            furn(tx, 1, z0 + 1, "cottage_hearth", Direction.SOUTH);
            furn(tx + 1, 1, z0 + 1, "firewood_stack", Direction.SOUTH);
            b.box(tx, 2, z0, tx, 16, z0, (x, y, z) -> stone(x, y, z));          // the chimney stack in the end wall
            b.set(tx, 17, z0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            for (int z = z0 + 3; z <= z1 - 2; z += 5) {
                b.box(x0 + 1, 8, z, x1 - 1, 8, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
                b.set(tx, 7, z, chandelier());
            }
        }

        void kitchen(int x0, int x1, int z0, int z1) {
            hall(x0, x1, z0, z1, 5, Direction.WEST, Blocks.GLASS_PANE.defaultBlockState());
            String[] food = {"cheese_wheel", "bread_basket", "apple_basket", "berry_pie", "teapot"};
            for (int z = z0 + 1, i = 0; z <= z1 - 3; z++, i++) {
                furn(x1 - 1, 1, z, "dark_oak_kitchen_counter", Direction.WEST);
                if (i % 2 == 0) furn(x1 - 1, 2, z, food[(i / 2) % food.length], Direction.WEST);
            }
            furn(x0 + 1, 1, z0 + 1, "iron_stove", Direction.SOUTH);
            furn(x0 + 2, 1, z0 + 1, "stew_pot", Direction.SOUTH);
            b.box(x0 + 1, 2, z0, x0 + 1, 12, z0, (x, y, z) -> stone(x, y, z));
            b.set(x0 + 1, 13, z0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            furn(x0 + 1, 1, z1 - 1, "keg", Direction.EAST);
            furn(x0 + 1, 1, z1 - 2, "keg", Direction.EAST);
            furn(x0 + 2, 1, (z0 + z1) / 2, "dark_oak_table", Direction.NORTH);
            furn(x0 + 2, 2, (z0 + z1) / 2, "bread_basket", Direction.NORTH);
            furn(x0 + 2, 1, (z0 + z1) / 2 + 1, "dark_oak_stool", Direction.NORTH);
            b.box(x0 + 1, 5, (z0 + z1) / 2, x1 - 1, 5, (z0 + z1) / 2, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
            b.set(x0 + 3, 4, (z0 + z1) / 2, hanging);
        }

        void storehouse(int x0, int x1, int z0, int z1) {
            hall(x0, x1, z0, z1, 5, Direction.EAST, Blocks.GLASS_PANE.defaultBlockState());
            for (int z = z0 + 1; z <= z1 - 1; z += 2) {
                b.box(x0 + 1, 1, z, x0 + 1, 2, z, Blocks.BARREL.defaultBlockState());
                furn(x0 + 2, 1, z, "wooden_crate", Direction.EAST);
            }
            furn(x1 - 1, 1, z0 + 1, "keg", Direction.WEST);
            furn(x1 - 1, 1, z0 + 2, "keg", Direction.WEST);
            furn(x1 - 1, 1, z1 - 1, "firewood_stack", Direction.WEST);
            b.set(x1 - 1, 1, z1 - 2, Blocks.HAY_BLOCK.defaultBlockState());
            b.box(x0 + 1, 5, (z0 + z1) / 2, x1 - 1, 5, (z0 + z1) / 2, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
            b.set(x0 + 3, 4, (z0 + z1) / 2, hanging);
        }

        void herbGarden(int x0, int x1, int z0, int z1) {
            b.add(x0, 0, z0, x1, 1, z1, (x, y, z) -> {
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                if (y == 1) return edge ? Blocks.SPRUCE_FENCE.defaultBlockState() : z % 4 == 0 ? null : crop(x, z);
                return edge ? null : z % 4 == 0 ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState();
            });
            b.set((x0 + x1) / 2, 1, z1, Blocks.SPRUCE_FENCE_GATE.defaultBlockState());
        }

        BlockState crop(int x, int z) {
            double n = b.noise(x, 3, z);
            BlockState c = n < 0.35 ? Blocks.WHEAT.defaultBlockState() : n < 0.6 ? Blocks.CARROTS.defaultBlockState() : n < 0.85
                    ? Blocks.POTATOES.defaultBlockState() : Blocks.BEETROOTS.defaultBlockState();
            int max = c.getBlock() instanceof CropBlock crop ? crop.getMaxAge() : 3;
            return c.getBlock() instanceof CropBlock crop ? crop.getStateForAge((int) (b.noise(x, 5, z) * (max + 1)) % (max + 1)) : c;
        }

        void gardens(int x0, int x1, int z0, int z1) {
            herbGarden(x0, x1, z0, z1);
            b.set(x1 + 1, 1, z0, Blocks.COMPOSTER.defaultBlockState());
            b.set(x1 + 1, 1, z0 + 2, Blocks.HAY_BLOCK.defaultBlockState());
        }

        void barracks(int x0, int x1, int z0, int z1) {
            hall(x0, x1, z0, z1, 5, Direction.EAST, Blocks.GLASS_PANE.defaultBlockState());
            // bunks along the back wall with a footlocker each, the mess table down the middle, the weapons by the door
            for (int z = z0 + 2; z <= z1 - 3; z += 3) {
                bed(x0 + 2, 1, z, Direction.WEST, Blocks.BLUE_BED.defaultBlockState());
                furn(x0 + 1, 1, z + 1, "spruce_nightstand", Direction.EAST);
            }
            int tx = (x0 + x1) / 2 + 1;
            for (int z = z0 + 4; z <= z1 - 4; z++) {
                furn(tx, 1, z, "spruce_table", Direction.NORTH);
                if (z % 2 == 0) {
                    furn(tx - 1, 1, z, "spruce_bench", Direction.EAST);
                    furn(tx + 1, 1, z, "spruce_bench", Direction.WEST);
                }
            }
            furn(tx, 2, z0 + 5, "tankards", Direction.NORTH);
            furn(tx, 2, z1 - 5, "bread_basket", Direction.NORTH);
            b.chest(x1 - 1, 1, z0 + 1, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST), WEAPONS);
            b.chest(x1 - 1, 1, z1 - 1, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST), ARMOUR);
            b.box(x0 + 1, 5, z0 + 6, x1 - 1, 5, z0 + 6, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
            b.box(x0 + 1, 5, z1 - 6, x1 - 1, 5, z1 - 6, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
            b.set(tx, 4, z0 + 6, chandelier());
            b.set(tx, 4, z1 - 6, chandelier());
        }

        void stables(int x0, int x1, int z0, int z1) {
            BlockState fence = Blocks.SPRUCE_FENCE.defaultBlockState();
            b.box(x0, 0, z0, x1, 0, z1, Blocks.COARSE_DIRT.defaultBlockState());
            b.box(x0, 1, z0, x1, 5, z1, air);
            b.box(x1, 1, z0, x1, 4, z1, (x, y, z) -> stone(x, y, z));
            b.box(x0, 1, z0, x1, 4, z0, (x, y, z) -> stone(x, y, z));
            b.box(x0, 1, z1, x1, 4, z1, (x, y, z) -> stone(x, y, z));
            for (int z = z0 + 4; z < z1; z += 4) {
                b.box(x0, 1, z, x0, 4, z, Blocks.SPRUCE_LOG.defaultBlockState());
                b.box(x0 + 1, 1, z, x1 - 1, 1, z, fence);
                b.set(x1 - 1, 1, z - 2, Blocks.HAY_BLOCK.defaultBlockState());
                b.set(x1 - 1, 1, z - 1, Blocks.WATER_CAULDRON.defaultBlockState());
                b.set(x0 + 1, 4, z - 2, hanging);
            }
            b.box(x0 - 1, 5, z0 - 1, x1, 5, z1 + 1, Blocks.SPRUCE_SLAB.defaultBlockState());
        }

        void smithy(int x0, int x1, int z0, int z1) {
            BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
            b.box(x0, 0, z0, x1, 0, z1, Blocks.STONE.defaultBlockState());
            b.box(x0, 1, z0, x1, 5, z1, air);
            b.box(x1, 1, z0, x1, 4, z1, cobble);
            b.box(x0, 1, z0, x1, 4, z0, cobble);
            b.box(x0, 1, z1, x1, 4, z1, cobble);
            for (int[] c : new int[][]{{x0, z0}, {x0, z1}, {x0, (z0 + z1) / 2}}) b.box(c[0], 1, c[1], c[0], 4, c[1], log);
            roof(x0, x1, z0, z1, 4, Blocks.SPRUCE_STAIRS.defaultBlockState(), Blocks.SPRUCE_SLAB.defaultBlockState(), planks);
            b.set(x1 - 1, 1, z0 + 1, Blocks.FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
            b.set(x1 - 1, 1, z0 + 2, Blocks.BLAST_FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
            b.set(x1 - 1, 1, z0 + 3, Blocks.LAVA_CAULDRON.defaultBlockState());
            b.box(x1, 5, z0 + 2, x1, 10, z0 + 2, cobble);
            b.set(x1 - 4, 1, z0 + 4, Blocks.ANVIL.defaultBlockState());
            b.set(x1 - 1, 1, z1 - 1, Blocks.SMITHING_TABLE.defaultBlockState());
            b.set(x1 - 1, 1, z1 - 2, Blocks.GRINDSTONE.defaultBlockState());
            b.chest(x1 - 1, 1, z1 - 3, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST), TOOLS);
            b.set((x0 + x1) / 2, 4, (z0 + z1) / 2, hanging);
        }

        /** A chapel: stone walls with stained glass, pews facing the altar, a bell turret over the door end. */
        void chapel(int x0, int x1, int z0, int z1) {
            BlockState[] glass = {Blocks.BLUE_STAINED_GLASS_PANE.defaultBlockState(), Blocks.RED_STAINED_GLASS_PANE.defaultBlockState(),
                    Blocks.YELLOW_STAINED_GLASS_PANE.defaultBlockState()};
            int mz = (z0 + z1) / 2;
            b.box(x0, 0, z0, x1, 0, z1, Blocks.POLISHED_ANDESITE.defaultBlockState());
            b.add(x0, 1, z0, x1, 8, z1, (x, y, z) -> {
                boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
                if (!ex && !ez) return air;
                if (ex && ez) return stone(x, y, z);
                if (x == x0 && Math.abs(z - mz) <= 1 && y <= 4) return y == 4 ? (z == mz ? air : stair(brickStairs, z < mz ? Direction.SOUTH : Direction.NORTH, true)) : air;
                if (ez && Math.floorMod(x - x0, 4) == 2 && y >= 3 && y <= 6) return glass[(int) (b.noise(x, y, z) * 3) % 3];
                if (x == x1 && Math.abs(z - mz) <= 1 && y >= 3 && y <= 7) return glass[Math.abs(z - mz) == 0 ? 2 : 0];
                return stone(x, y, z);
            });
            roofZ(x0, x1, z0, z1, 8);
            // pews and the altar
            for (int x = x0 + 3; x <= x1 - 5; x += 2) {
                for (int z = z0 + 2; z <= z1 - 2; z++) if (Math.abs(z - mz) > 1) furn(x, 1, z, "oak_bench", Direction.EAST);
            }
            b.box(x1 - 2, 1, mz - 1, x1 - 2, 1, mz + 1, Blocks.QUARTZ_BLOCK.defaultBlockState());
            furn(x1 - 2, 2, mz, "candelabra", Direction.WEST);
            furn(x1 - 2, 2, mz - 1, "candelabra", Direction.WEST);
            furn(x1 - 2, 2, mz + 1, "candelabra", Direction.WEST);
            b.box(x0 + 1, 1, mz - 1, x1 - 3, 1, mz + 1, Blocks.RED_CARPET.defaultBlockState());
            for (int x = x0 + 4; x < x1 - 2; x += 5) b.set(x, 8, mz, hanging);
            // the bell turret
            b.box(x0, 9, mz - 1, x0 + 2, 13, mz + 1, (x, y, z) -> (x == x0 + 1 && z == mz) ? (y == 12 ? Blocks.BELL.defaultBlockState() : air)
                    : y <= 10 || y == 13 || (x != x0 + 1 && z != mz) ? stone(x, y, z) : air);
            b.box(x0 + 1, 14, mz, x0 + 1, 16, mz, (x, y, z) -> y < 16 ? tiles : Blocks.LIGHTNING_ROD.defaultBlockState());
            b.door(x0, 1, mz, Blocks.OAK_DOOR.defaultBlockState(), Direction.WEST);
        }

        /** A roof with its ridge along x (gables at the x ends), for the chapel. */
        void roofZ(int x0, int x1, int z0, int z1, int wallTop) {
            for (int j = 0; ; j++) {
                int za = z0 - 1 + j, zb = z1 + 1 - j, y = wallTop + 1 + j;
                if (za > zb) break;
                if (za == zb) {
                    b.box(x0 - 1, y, za, x1 + 1, y, za, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
                    break;
                }
                b.box(x0 - 1, y, za, x1 + 1, y, za, stair(tileStairs, Direction.SOUTH, false));
                b.box(x0 - 1, y, zb, x1 + 1, y, zb, stair(tileStairs, Direction.NORTH, false));
                if (zb - za > 1) {
                    b.box(x0, y, za + 1, x0, y, zb - 1, (x, yy, z) -> stone(x, yy, z));
                    b.box(x1, y, za + 1, x1, y, zb - 1, (x, yy, z) -> stone(x, yy, z));
                }
            }
        }

        /** A timber-framed house: stone ground floor, a jettied plastered upper floor, a steep roof and a chimney. */
        void house(int x0, int x1, int z0, int z1, int variant) {
            BlockState plaster = ModBlocks.WATTLE_AND_DAUB.get().defaultBlockState();
            int mz = (z0 + z1) / 2;
            b.box(x0, 0, z0, x1, 0, z1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            b.add(x0, 1, z0, x1, 4, z1, (x, y, z) -> {
                boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
                if (!ex && !ez) return y == 4 ? planks : air;
                if (ex && ez) return log;
                if (x == x1 && z == mz && y <= 2) return null;
                if (y == 2 && (ez && Math.floorMod(x - x0, 3) == 1 || ex && Math.floorMod(z - z0, 3) == 1)) return pane;
                if (y == 4) return log;
                return stone(x, y, z);
            });
            // the upper floor juts out a block on the long sides, on the floor beams
            b.add(x0 - 1, 4, z0, x1 + 1, 8, z1, (x, y, z) -> {
                boolean ex = x == x0 - 1 || x == x1 + 1, ez = z == z0 || z == z1;
                if (y == 4) return x == x0 - 1 || x == x1 + 1 ? stair(Blocks.DARK_OAK_STAIRS.defaultBlockState(), x < x0 ? Direction.EAST : Direction.WEST, true) : null;
                if (!ex && !ez) return y == 8 ? null : air;
                if (ex && ez || y == 8 || Math.floorMod(ex ? z - z0 : x - x0, 3) == 0) return log;
                if (y == 6 && Math.floorMod(ex ? z - z0 : x - x0, 3) == 2) return pane;
                return plaster;
            });
            roof(x0 - 1, x1 + 1, z0, z1, 8, Blocks.DARK_OAK_STAIRS.defaultBlockState(), Blocks.DARK_OAK_SLAB.defaultBlockState(), plaster);
            b.door(x1, 1, mz, Blocks.SPRUCE_DOOR.defaultBlockState(), Direction.EAST);
            // inside: a hearth and chimney, a ladder to the loft, a bed, a chest
            b.box(x0 + 1, 1, z0 + 1, x0 + 1, 14, z0 + 1, (x, y, z) -> y == 1 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false)
                    : y <= 3 ? air : Blocks.BRICKS.defaultBlockState());
            b.set(x0 + 1, 15, z0 + 1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            b.box(x1 - 1, 1, z1 - 1, x1 - 1, 4, z1 - 1, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.NORTH));
            bed(x0 + 2, 5, z1 - 2, Direction.WEST, variant == 1 ? Blocks.GREEN_BED.defaultBlockState() : Blocks.YELLOW_BED.defaultBlockState());
            b.chest(x0 + 1, 1, z1 - 1, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST), HOUSE);
            b.set(x1 - 2, 1, z0 + 1, Blocks.CRAFTING_TABLE.defaultBlockState());
            // a table and chairs, a cupboard, a counter with bread; upstairs a nightstand and rug by the bed
            furn(x0 + 3, 1, mz, "oak_table", Direction.NORTH);
            furn(x0 + 3, 2, mz, variant == 2 ? "teapot" : "berry_pie", Direction.NORTH);
            furn(x0 + 3, 1, mz - 1, "oak_chair", Direction.SOUTH);
            furn(x0 + 3, 1, mz + 1, "oak_chair", Direction.NORTH);
            furn(x0 + 1, 1, mz, "oak_cupboard", Direction.EAST);
            furn(x0 + 2, 1, z0 + 1, "oak_kitchen_counter", Direction.SOUTH);
            furn(x0 + 2, 2, z0 + 1, "bread_basket", Direction.SOUTH);
            furn(x0 + 1, 5, z1 - 3, "oak_nightstand", Direction.EAST);
            furn(x0 + 1, 6, z1 - 3, "firefly_jar", Direction.EAST);
            b.box(x0 + 3, 5, z1 - 3, x0 + 4, 5, z1 - 2, hh(variant == 1 ? "green_woven_rug" : "red_woven_rug", Direction.NORTH));
            b.set((x0 + x1) / 2, 3, mz, hanging);
            b.set((x0 + x1) / 2, 7, mz, hanging);
            b.set(x1 + 1, 1, z0, Blocks.BARREL.defaultBlockState());
        }

        void well(int cx, int cz) {
            BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
            b.box(cx - 2, -5, cz - 2, cx + 2, 1, cz + 2, (x, y, z) -> Math.abs(x - cx) == 2 || Math.abs(z - cz) == 2 ? (y <= 1 ? cobble : null)
                    : y <= -5 ? cobble : y <= 0 ? Blocks.WATER.defaultBlockState() : air);
            for (int[] c : new int[][]{{cx - 2, cz - 2}, {cx + 2, cz - 2}, {cx - 2, cz + 2}, {cx + 2, cz + 2}}) {
                b.box(c[0], 2, c[1], c[0], 3, c[1], Blocks.SPRUCE_FENCE.defaultBlockState());
            }
            roof(cx - 2, cx + 2, cz - 2, cz + 2, 3, Blocks.SPRUCE_STAIRS.defaultBlockState(), Blocks.SPRUCE_SLAB.defaultBlockState(), planks);
            b.set(cx, 3, cz, Blocks.CHAIN.defaultBlockState());
        }
    }
}
