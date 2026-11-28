package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

/**
 * One island of a floating archipelago (see FloatingIslandStructure): a cap of soil on an inverted, jagged cone of
 * banded rock that tapers to a long spike, hung underneath with whatever suits its theme (glow berries, spore
 * blossoms, dripstone, icicles, amethyst). The theme sets the materials and the planting - blossom (cherry), lush
 * (dark oak, moss, ferns), frost (spruce, snow, ice), mesa (acacia, banded terracotta), amethyst - and the kind what
 * stands on top: a main island carries a grand tree and some of a stone ring, a ruined tower and a lake; groves a
 * smaller tree, crystal islands amethyst spires, ruins a broken colonnade; rocks are bare debris. Springs at the
 * edges of main islands and groves spill off as waterfalls. Bridges between islands are separate pieces
 * (FloatingIslandBridgePiece); `avoid` holds the directions (degrees) they leave in, kept clear of springs and the ring.
 */
public class FloatingIslandPiece extends StructurePiece {
    public static final int MAIN = 0, GROVE = 1, CRYSTAL = 2, RUIN = 3, ROCK = 4;
    public static final int BLOSSOM = 0, LUSH = 1, FROST = 2, MESA = 3, AMETHYST = 4;
    public static final int TREE = 1, RING = 2, TOWER = 4, LAKE = 8;
    private static final int QUIET = 2 | 16;
    static final ResourceLocation LOOT = new ResourceLocation("hearthhollow", "chests/floating_island");

    private final BlockPos centre;
    private final int radius, depth, kind, theme, features;
    private final long seed;
    private final int[] avoid;

    public FloatingIslandPiece(BlockPos centre, int radius, int depth, int kind, int theme, int features, long seed, int[] avoid) {
        super(ModStructures.FLOATING_ISLAND_PIECE.get(), 0, box(centre, radius, depth, kind, theme));
        this.centre = centre;
        this.radius = radius;
        this.depth = depth;
        this.kind = kind;
        this.theme = theme;
        this.features = features;
        this.seed = seed;
        this.avoid = avoid;
    }

    public FloatingIslandPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(ModStructures.FLOATING_ISLAND_PIECE.get(), tag);
        this.centre = new BlockPos(tag.getInt("CX"), tag.getInt("CY"), tag.getInt("CZ"));
        this.radius = tag.getInt("R");
        this.depth = tag.getInt("D");
        this.kind = tag.getInt("Kind");
        this.theme = tag.getInt("Theme");
        this.features = tag.getInt("Features");
        this.seed = tag.getLong("Seed");
        this.avoid = tag.getIntArray("Avoid");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("CX", centre.getX());
        tag.putInt("CY", centre.getY());
        tag.putInt("CZ", centre.getZ());
        tag.putInt("R", radius);
        tag.putInt("D", depth);
        tag.putInt("Kind", kind);
        tag.putInt("Theme", theme);
        tag.putInt("Features", features);
        tag.putLong("Seed", seed);
        tag.putIntArray("Avoid", avoid);
    }

    /** How far the island and everything on it can reach. */
    public static int reach(int r) {
        return (int) Math.ceil(r * 1.25) + 3;
    }

    private static BoundingBox box(BlockPos c, int r, int d, int kind, int theme) {
        int reach = reach(r) + (kind == MAIN && theme == FROST ? 4 : 0);
        int up = kind == MAIN ? (theme == FROST ? 52 : 46) : 30;
        return new BoundingBox(c.getX() - reach, c.getY() - (int) (d * 1.9) - 18, c.getZ() - reach, c.getX() + reach, c.getY() + up, c.getZ() + reach);
    }

    // ------------------------------------------------------------------------------------------------ the shape

    /** The island's shape, the same wherever it's asked for (the structure uses it too, to find bridge ends). */
    public static final class Geo {
        final int r, d;
        final ImprovedNoise noise;
        final double p, q, s;
        final double[][] spikes;

        public Geo(long seed, int r, int d) {
            this.r = r;
            this.d = d;
            RandomSource rnd = RandomSource.create(seed);
            noise = new ImprovedNoise(rnd);
            p = rnd.nextDouble() * Math.PI * 2;
            q = rnd.nextDouble() * Math.PI * 2;
            s = rnd.nextDouble() * Math.PI * 2;
            int n = r < 6 ? 0 : 2 + rnd.nextInt(r > 30 ? 4 : 2);
            spikes = new double[n][];
            for (int i = 0; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2, at = r * (0.35 + rnd.nextDouble() * 0.3);
                spikes[i] = new double[]{Math.cos(a) * at, Math.sin(a) * at, r * (0.18 + rnd.nextDouble() * 0.12), 0.35 + rnd.nextDouble() * 0.35};
            }
        }

        double wob(double a) {
            return 1 + 0.11 * Math.sin(3 * a + p) + 0.07 * Math.sin(5 * a + q) + 0.04 * Math.sin(8 * a + s);
        }

        /** 0 at the middle, 1 at the edge, more outside. */
        public double rn(int dx, int dz) {
            return Math.sqrt(dx * (double) dx + dz * (double) dz) / (r * wob(Math.atan2(dz, dx)));
        }

        /** The surface's height above the centre. */
        public int top(int dx, int dz) {
            double x = rn(dx, dz);
            if (r <= 3) return x < 0.5 ? 1 : 0;
            double h = 2.4 * (1 - x * x) + 1.7 * noise.noise(dx * 0.07, 3.1, dz * 0.07) * (1 - x * 0.5);
            if (x > 0.8) h -= (x - 0.8) * 9;
            return Mth.floor(h);
        }

        /** The underside's height below the centre (negative). */
        int bottom(int dx, int dz, int top) {
            double x = rn(dx, dz);
            double base = d * Math.pow(Math.max(0, 1 - x), 1.1) * (0.8 + 0.35 * noise.noise(dx * 0.11, 7.7, dz * 0.11));
            base += d * 0.85 * Math.pow(Math.max(0, 1 - x / 0.32), 2);                          // the long tip
            for (double[] sp : spikes) {
                double k = Math.sqrt(sq(dx - sp[0]) + sq(dz - sp[1])) / sp[2];
                base += d * sp[3] * Math.pow(Math.max(0, 1 - k), 2);
            }
            long h = hash(dx, 0, dz, 77);
            if (h % 19 == 0) base += 2 + h % 4;                                                   // jags
            return Math.min(top - 2, -(int) Math.round(base) - 1);
        }

        /** The last column inside the island walking out from the middle along (ux, uz). */
        public int[] edge(double ux, double uz) {
            int[] last = {0, 0};
            for (double t = 0; t < r * 2; t += 0.5) {
                int x = (int) Math.round(ux * t), z = (int) Math.round(uz * t);
                if (rn(x, z) > 0.97) break;
                last = new int[]{x, z};
            }
            return last;
        }
    }

    static double sq(double v) {
        return v * v;
    }

    static long hash(int x, int y, int z, long salt) {
        return Math.floorMod(Mth.getSeed(x, y, z) * 31 + salt * 0x9E3779B97F4A7C15L, 1_000_003L);
    }

    // ------------------------------------------------------------------------------------------------ materials by theme

    static BlockState surface(int theme, long h) {
        return switch (theme) {
            case LUSH -> h % 3 == 0 ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            case FROST -> h % 6 == 0 ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState().setValue(BlockStateProperties.SNOWY, true);
            case MESA -> h % 4 == 0 ? Blocks.ORANGE_TERRACOTTA.defaultBlockState() : h % 4 == 1 ? Blocks.GRASS_BLOCK.defaultBlockState()
                    : Blocks.COARSE_DIRT.defaultBlockState();
            case AMETHYST -> h % 5 == 0 ? Blocks.CALCITE.defaultBlockState() : h % 5 < 3 ? Blocks.MOSS_BLOCK.defaultBlockState()
                    : Blocks.GRASS_BLOCK.defaultBlockState();
            default -> Blocks.GRASS_BLOCK.defaultBlockState();
        };
    }

    static BlockState soil(int theme, long h, boolean rim) {
        if (theme == MESA) return h % 3 == 0 ? Blocks.TERRACOTTA.defaultBlockState() : Blocks.ORANGE_TERRACOTTA.defaultBlockState();
        return rim && h % 3 == 0 ? Blocks.ROOTED_DIRT.defaultBlockState() : Blocks.DIRT.defaultBlockState();
    }

    private static final BlockState[] BANDS = {Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.ORANGE_TERRACOTTA.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(), Blocks.YELLOW_TERRACOTTA.defaultBlockState(), Blocks.RED_TERRACOTTA.defaultBlockState(),
            Blocks.BROWN_TERRACOTTA.defaultBlockState(), Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState()};

    /** The body of the rock: v is smooth noise (-1..1), deep the bottom quarter, y the world height (for banding). */
    static BlockState stone(int theme, long h, double v, boolean deep, int y) {
        if (h % 89 == 0 && theme != MESA) {
            BlockState[] ores = deep ? new BlockState[]{Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState(),
                    Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState(), Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState()}
                    : new BlockState[]{Blocks.COAL_ORE.defaultBlockState(), Blocks.IRON_ORE.defaultBlockState(), Blocks.COPPER_ORE.defaultBlockState(),
                    Blocks.EMERALD_ORE.defaultBlockState()};
            return ores[(int) (h / 89 % ores.length)];
        }
        switch (theme) {
            case MESA -> {
                if (h % 97 == 0) return Blocks.GOLD_ORE.defaultBlockState();
                if (deep) return v > 0 ? Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState() : Blocks.RED_SANDSTONE.defaultBlockState();
                return BANDS[Math.floorMod(y + (int) Math.round(v * 2.5), BANDS.length)];
            }
            case FROST -> {
                if (h % 61 == 0) return Blocks.BLUE_ICE.defaultBlockState();
                if (deep) return v > 0.1 ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
                if (v > 0.3) return Blocks.PACKED_ICE.defaultBlockState();
                if (v < -0.35) return Blocks.CALCITE.defaultBlockState();
                return Blocks.STONE.defaultBlockState();
            }
            case AMETHYST -> {
                if (h % 23 == 0) return Blocks.AMETHYST_BLOCK.defaultBlockState();
                if (deep) return Blocks.SMOOTH_BASALT.defaultBlockState();
                if (v > 0.3) return Blocks.CALCITE.defaultBlockState();
                return v < -0.2 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.TUFF.defaultBlockState();
            }
            default -> {
                if (deep) return v > 0.2 ? Blocks.TUFF.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
                if (v > 0.38) return Blocks.CALCITE.defaultBlockState();
                if (v < -0.38) return Blocks.ANDESITE.defaultBlockState();
                if (v > 0.18) return Blocks.TUFF.defaultBlockState();
                if (theme == LUSH && v < -0.2) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                return Blocks.STONE.defaultBlockState();
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the rock

    /** Where the lake is (relative to the centre), its radius and its water level; null without a lake. */
    private int[] lake(Geo g) {
        if ((features & LAKE) == 0) return null;
        RandomSource rnd = RandomSource.create(seed ^ 0x1A4E);
        double a = rnd.nextDouble() * Math.PI * 2;
        int lx = (int) Math.round(Math.cos(a) * radius * 0.2), lz = (int) Math.round(Math.sin(a) * radius * 0.2);
        int lr = Math.max(4, (int) (radius * 0.3));
        return new int[]{lx, lz, lr, g.top(lx, lz) - 1};
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        Geo g = new Geo(seed, radius, depth);
        int[] lake = lake(g);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int reach = (int) Math.ceil(radius * 1.25) + 1;
        int cx = centre.getX(), cy = centre.getY(), cz = centre.getZ();
        for (int x = Math.max(chunkBox.minX(), cx - reach); x <= Math.min(chunkBox.maxX(), cx + reach); x++) {
            for (int z = Math.max(chunkBox.minZ(), cz - reach); z <= Math.min(chunkBox.maxZ(), cz + reach); z++) {
                int dx = x - cx, dz = z - cz;
                double rn = g.rn(dx, dz);
                if (rn > 1) continue;
                int top = g.top(dx, dz), bottom = g.bottom(dx, dz, top);
                int water = Integer.MIN_VALUE;
                if (lake != null) {
                    double ld = Math.sqrt(sq(dx - lake[0]) + sq(dz - lake[1])) / lake[2];
                    if (ld < 1) {
                        water = lake[3];
                        top = Math.min(top, water - 1 - (int) Math.round(3 * (1 - ld * ld)));
                    } else if (ld < 1 + 2.5 / lake[2]) {
                        top = Math.max(top, lake[3]);    // the bank holds it in
                    }
                }
                for (int y = bottom; y <= top; y++) {
                    level.setBlock(p.set(x, cy + y, z), rock(g, dx, y, dz, top, bottom, rn, water != Integer.MIN_VALUE), QUIET);
                }
                if (water != Integer.MIN_VALUE) {
                    for (int y = top + 1; y <= water; y++) level.setBlock(p.set(x, cy + y, z), Blocks.WATER.defaultBlockState(), QUIET);
                    if (hash(dx, 9, dz, seed) % 11 == 0 && theme != FROST) {
                        level.setBlock(p.set(x, cy + water + 1, z), Blocks.LILY_PAD.defaultBlockState(), QUIET);
                    } else if (theme == FROST && hash(dx, 9, dz, seed) % 3 == 0) {
                        level.setBlock(p.set(x, cy + water, z), Blocks.ICE.defaultBlockState(), QUIET);
                    }
                } else {
                    surface(level, p, x, cy + top, z, dx, dz, rn);
                }
                underside(level, p, x, cy + bottom - 1, z, dx, dz, rn);
            }
        }
        Blueprint deco = plan(g, lake);
        deco.paint(level, chunkBox, centre, Rotation.NONE, random);
        for (BlockPos spring : springs(g)) {
            BlockPos w = centre.offset(spring);
            if (chunkBox.isInside(w)) level.scheduleTick(w, Fluids.WATER, 1);
        }
    }

    private BlockState rock(Geo g, int dx, int y, int dz, int top, int bottom, double rn, boolean lakebed) {
        int fromTop = top - y;
        long h = hash(dx, y, dz, seed);
        if (fromTop == 0) {
            if (lakebed) return h % 3 == 0 ? Blocks.CLAY.defaultBlockState() : Blocks.MUD.defaultBlockState();
            if (kind == ROCK) return h % 3 == 0 ? surface(theme, h) : stone(theme, h, 0, false, centre.getY() + y);
            if (kind == CRYSTAL) return h % 4 == 0 ? Blocks.CALCITE.defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState();
            if (kind == RUIN && h % 5 == 0) return Blocks.COARSE_DIRT.defaultBlockState();
            return surface(theme, h);
        }
        if (fromTop <= 2 + h % 2 && kind != ROCK) return soil(theme, h, rn > 0.9);
        double frac = (y - bottom) / (double) Math.max(1, top - bottom);
        double v = g.noise.noise(dx * 0.09, y * 0.22, dz * 0.09);
        if (kind == CRYSTAL && h % 41 == 0) return Blocks.AMETHYST_BLOCK.defaultBlockState();
        return stone(theme, h, v, frac < 0.25, centre.getY() + y);
    }

    /** Hung from the underside, by theme. */
    private void underside(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int y, int z, int dx, int dz, double rn) {
        long h = hash(dx, 1, dz, seed + 5);
        if (kind == ROCK && h % 3 != 0) return;
        boolean vines = theme == BLOSSOM || theme == LUSH || theme == AMETHYST;
        int vineEvery = theme == LUSH ? 11 : theme == AMETHYST ? 31 : 19;
        if (theme == FROST && h % 9 == 0) {
            int len = 1 + (int) (h / 9 % 5);
            for (int i = 0; i < len; i++) {
                level.setBlock(p.set(x, y - i, z), i == len - 1 && len > 2 ? Blocks.ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState(), QUIET);
            }
        } else if (vines && rn > 0.35 && h % vineEvery == 0) {
            int len = 3 + (int) (h / vineEvery % 9);
            for (int i = 0; i < len; i++) {
                boolean end = i == len - 1;
                BlockState vine = (end ? Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.AGE_25, 25) : Blocks.CAVE_VINES_PLANT.defaultBlockState())
                        .setValue(CaveVines.BERRIES, hash(dx, i, dz, seed) % 5 < 2);
                level.setBlock(p.set(x, y - i, z), vine, QUIET);
            }
        } else if (theme == LUSH && h % 37 == 1) {
            level.setBlock(p.set(x, y, z), Blocks.SPORE_BLOSSOM.defaultBlockState(), QUIET);
        } else if (theme != FROST && rn < 0.85 && h % (theme == MESA ? 13 : 23) == 1) {
            int len = 2 + (int) (h / 23 % 5);
            for (int i = 0; i < len; i++) {
                DripstoneThickness t = i == len - 1 ? DripstoneThickness.TIP : i == len - 2 ? DripstoneThickness.FRUSTUM : i == 0 ? DripstoneThickness.BASE
                        : DripstoneThickness.MIDDLE;
                level.setBlock(p.set(x, y - i, z), Blocks.POINTED_DRIPSTONE.defaultBlockState()
                        .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, t), QUIET);
            }
        } else if (h % (theme == MESA ? 41 : 17) == 2) {
            level.setBlock(p.set(x, y, z), Blocks.GLOW_LICHEN.defaultBlockState().setValue(BlockStateProperties.UP, true), QUIET);
        } else if (rn > 0.6 && h % (theme == MESA ? 9 : 29) == 3) {
            level.setBlock(p.set(x, y, z), Blocks.HANGING_ROOTS.defaultBlockState(), QUIET);
        } else if ((kind == CRYSTAL || theme == AMETHYST || kind == MAIN && theme != MESA) && h % (theme == AMETHYST ? 9 : 31) == 4) {
            level.setBlock(p.set(x, y, z), Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.DOWN), QUIET);
        } else if ((kind == MAIN || kind == GROVE) && rn > 0.3 && rn < 0.7 && h % 307 == 5) {
            int len = 4 + (int) (h / 307 % 9);
            for (int i = 0; i < len; i++) level.setBlock(p.set(x, y - i, z), Blocks.CHAIN.defaultBlockState(), QUIET);
            level.setBlock(p.set(x, y - len, z), (theme == AMETHYST ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()
                    .setValue(LanternBlock.HANGING, true), QUIET);
        }
    }

    private void doublePlant(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int y, int z, Block plant) {
        level.setBlock(p.set(x, y, z), plant.defaultBlockState(), QUIET);
        level.setBlock(p.set(x, y + 1, z), plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), QUIET);
    }

    /** Planting on top, by theme. */
    private void surface(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int top, int z, int dx, int dz, double rn) {
        long h = hash(dx, 2, dz, seed + 11);
        int roll = (int) (h % 100);
        BlockState state = null;
        if (kind == CRYSTAL || theme == AMETHYST && kind == ROCK) {
            if (roll < 18) state = Blocks.MOSS_CARPET.defaultBlockState();
            else if (roll < 24) state = Blocks.AMETHYST_CLUSTER.defaultBlockState();
            else if (roll < 30) state = Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState();
        } else if (kind == ROCK) {
            if (roll < 10) state = theme == FROST ? Blocks.SNOW.defaultBlockState() : theme == MESA ? Blocks.DEAD_BUSH.defaultBlockState()
                    : Blocks.GRASS.defaultBlockState();
        } else if (theme == FROST) {
            if (roll < 68) state = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + (int) (h / 100 % 2));
            else if (roll < 74) state = Blocks.FERN.defaultBlockState();
            else if (roll < 76) state = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
        } else if (theme == MESA) {
            if (roll < 9) state = Blocks.DEAD_BUSH.defaultBlockState();
            else if (roll < 22) state = Blocks.GRASS.defaultBlockState();
            else if (roll < 24) state = Blocks.ORANGE_TULIP.defaultBlockState();
        } else if (theme == LUSH) {
            if (roll < 30) state = Blocks.GRASS.defaultBlockState();
            else if (roll < 40) state = Blocks.FERN.defaultBlockState();
            else if (roll < 45) {
                doublePlant(level, p, x, top + 1, z, Blocks.LARGE_FERN);
                return;
            } else if (roll < 54) state = Blocks.MOSS_CARPET.defaultBlockState();
            else if (roll < 57) state = (h % 2 == 0 ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA).defaultBlockState();
            else if (roll < 61) state = (h % 2 == 0 ? Blocks.BLUE_ORCHID : Blocks.LILY_OF_THE_VALLEY).defaultBlockState();
        } else {
            boolean petals = theme == AMETHYST ? roll % 2 == 0 : kind == MAIN ? rn < 0.55 : kind == GROVE;
            if (petals && roll < 22) {
                state = Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + (int) (h / 100 % 4))
                        .setValue(PinkPetalsBlock.FACING, Direction.from2DDataValue((int) (h / 400 % 4)));
            } else if (roll < 50) {
                state = Blocks.GRASS.defaultBlockState();
            } else if (roll < 56) {
                doublePlant(level, p, x, top + 1, z, Blocks.TALL_GRASS);
                return;
            } else if (roll < 63) {
                Block[] flowers = {Blocks.ALLIUM, Blocks.CORNFLOWER, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.LILY_OF_THE_VALLEY, Blocks.PINK_TULIP};
                state = flowers[(int) (h / 100 % flowers.length)].defaultBlockState();
            } else if (roll < 64 && kind != RUIN) {
                state = (h % 2 == 0 ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA).defaultBlockState();
            }
        }
        if (state != null) level.setBlock(p.set(x, top + 1, z), state, QUIET);
    }

    // ------------------------------------------------------------------------------------------------ what stands on it

    static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    static BlockState log(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private boolean nearAvoid(double a, double degrees) {
        for (int av : avoid) if (Math.abs(Mth.wrapDegrees(Math.toDegrees(a) - av)) < degrees) return true;
        return false;
    }

    /** Where each waterfall's spring sits, relative to the centre. */
    private List<BlockPos> springs(Geo g) {
        List<BlockPos> out = new ArrayList<>();
        if (theme == FROST) return out;
        int n = kind == MAIN ? (radius > 30 ? 3 : radius > 18 ? 2 : 1) : kind == GROVE && (seed & 1) == 0 ? 1 : 0;
        RandomSource rnd = RandomSource.create(seed ^ 0x5EA1);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            for (int k = 0; k < 6 && nearAvoid(a, 40); k++) a += 0.9;
            int[] e = g.edge(Math.cos(a), Math.sin(a));
            out.add(new BlockPos(e[0], g.top(e[0], e[1]), e[1]));
        }
        return out;
    }

    private Blueprint plan(Geo g, int[] lake) {
        Blueprint b = new Blueprint(seed);
        RandomSource rnd = RandomSource.create(seed ^ 0x7A11);
        switch (kind) {
            case MAIN -> main(b, g, rnd, lake);
            case GROVE -> {
                if (theme == AMETHYST) crystals(b, g, rnd, 0.4);
                else smallTree(b, g, rnd, 0, 0);
            }
            case CRYSTAL -> crystals(b, g, rnd, 0.55);
            case RUIN -> ruin(b, g, rnd);
            default -> { }
        }
        // the springs: a source at the edge, banked on its sides, the lip cut away so it spills over
        BlockState bank = theme == MESA ? Blocks.TERRACOTTA.defaultBlockState() : Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        for (BlockPos s : springs(g)) {
            int x = s.getX(), y = s.getY(), z = s.getZ();
            double len = Math.sqrt(x * (double) x + z * (double) z);
            int ox = (int) Math.round(x / Math.max(1, len)), oz = (int) Math.round(z / Math.max(1, len));
            b.set(x, y, z, Blocks.WATER.defaultBlockState());
            b.set(x, y + 1, z, Blueprint.AIR);
            for (int[] side : new int[][]{{-oz, ox}, {oz, -ox}, {-ox, -oz}}) {
                if (side[0] == 0 && side[1] == 0) continue;
                b.set(x + side[0], y, z + side[1], bank);
            }
            for (int k = 1; k <= 2; k++) b.box(x + ox * k, y, z + oz * k, x + ox * k, y + 1, z + oz * k, Blueprint.AIR);
        }
        return b;
    }

    // the main island: its grand tree, ring, tower, lantern posts

    private void main(Blueprint b, Geo g, RandomSource rnd, int[] lake) {
        // the tree away from the lake (if any)
        int tx = rnd.nextInt(5) - 2, tz = rnd.nextInt(5) - 2;
        if (lake != null) {
            double la = Math.atan2(lake[1], lake[0]) + Math.PI;
            tx = (int) Math.round(Math.cos(la) * radius * 0.45);
            tz = (int) Math.round(Math.sin(la) * radius * 0.45);
        }
        if (theme == AMETHYST) crystals(b, g, rnd, 0.5);
        else grandTree(b, tx, g.top(tx, tz) + 1, tz, rnd);
        double base = avoid.length > 0 ? Math.toRadians(avoid[0]) + Math.PI : rnd.nextDouble() * Math.PI * 2;
        if ((features & RING) != 0) {
            double a = base + (rnd.nextDouble() - 0.5);
            for (int k = 0; k < 6 && nearAvoid(a, 35); k++) a += 0.8;
            double ux = Math.cos(a), uz = Math.sin(a);
            int[] e = g.edge(ux, uz);
            int rx = (int) Math.round(e[0] * 0.78), rz = (int) Math.round(e[1] * 0.78);
            int ground = g.top(rx, rz);
            ring(b, rx, ground, rz, ux, uz);
            path(b, g, rnd, tx, tz, rx, rz);
            b.chest(rx - (int) Math.round(ux * 2), ground + 1, rz - (int) Math.round(uz * 2), Blocks.CHEST.defaultBlockState()
                    .setValue(ChestBlock.FACING, Direction.getNearest(-ux, 0, -uz)), LOOT);
        }
        if ((features & TOWER) != 0) {
            double a = base + Math.PI * (0.55 + rnd.nextDouble() * 0.9);
            for (int k = 0; k < 6 && nearAvoid(a, 35); k++) a += 0.8;
            int[] e = g.edge(Math.cos(a), Math.sin(a));
            int wx = (int) Math.round(e[0] * 0.55), wz = (int) Math.round(e[1] * 0.55);
            tower(b, g, rnd, wx, wz);
            path(b, g, rnd, tx, tz, wx, wz);
        }
        // lantern posts about the meadow
        int posts = 3 + radius / 10;
        for (int i = 0; i < posts; i++) {
            double la = base + Math.PI / 4 + i * Math.PI * 2 / posts;
            int[] le = g.edge(Math.cos(la), Math.sin(la));
            int lx = (int) Math.round(le[0] * 0.62), lz = (int) Math.round(le[1] * 0.62);
            if (lake != null && Math.sqrt(sq(lx - lake[0]) + sq(lz - lake[1])) < lake[2] + 2) continue;
            int ly = g.top(lx, lz);
            BlockState fence = (theme == MESA ? Blocks.ACACIA_FENCE : theme == LUSH ? Blocks.DARK_OAK_FENCE : Blocks.SPRUCE_FENCE).defaultBlockState();
            b.box(lx, ly + 1, lz, lx, ly + 2, lz, fence);
            b.set(lx, ly + 3, lz, (theme == AMETHYST ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState());
        }
    }

    private void path(Blueprint b, Geo g, RandomSource rnd, int x0, int z0, int x1, int z1) {
        int steps = (int) Math.sqrt(sq(x1 - x0) + sq(z1 - z0));
        BlockState way = theme == FROST ? Blocks.PACKED_ICE.defaultBlockState() : theme == MESA ? Blocks.RED_SANDSTONE.defaultBlockState()
                : Blocks.DIRT_PATH.defaultBlockState();
        for (int i = 3; i <= steps - 2; i++) {
            int x = x0 + (int) Math.round((x1 - x0) * i / (double) steps), z = z0 + (int) Math.round((z1 - z0) * i / (double) steps);
            int y = g.top(x, z);
            b.set(x, y, z, rnd.nextInt(4) == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : way);
            b.set(x, y + 1, z, Blueprint.AIR);
        }
    }

    /** The main island's tree, by theme. */
    private void grandTree(Blueprint b, int x, int y, int z, RandomSource rnd) {
        switch (theme) {
            case FROST -> spruce(b, x, y, z, rnd, radius > 30 ? 30 + rnd.nextInt(6) : 22 + rnd.nextInt(6), true);
            case MESA -> acacia(b, x, y, z, rnd, 9 + rnd.nextInt(4), radius > 30 ? 8.5 : 6.5);
            case LUSH -> broadTree(b, x, y, z, rnd, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_LEAVES, Blocks.AZALEA_LEAVES, 0.025);
            default -> broadTree(b, x, y, z, rnd, Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.CHERRY_LEAVES, null, 0.035);
        }
    }

    /** A grove's tree, by theme. */
    private void smallTree(Blueprint b, Geo g, RandomSource rnd, int x, int z) {
        int y = g.top(x, z) + 1;
        switch (theme) {
            case FROST -> spruce(b, x, y, z, rnd, 9 + rnd.nextInt(5), false);
            case MESA -> acacia(b, x, y, z, rnd, 5 + rnd.nextInt(2), 3.5);
            default -> azalea(b, g, rnd, x, z);
        }
    }

    /** A broad tree: a thick trunk, boughs reaching out and up, a canopy lit from within by shroomlights. */
    private void broadTree(Blueprint b, int x, int y, int z, RandomSource rnd, Block logB, Block woodB, Block leafB, Block alt, double glow) {
        int h = (radius > 30 ? 16 : radius > 18 ? 14 : 10) + rnd.nextInt(5);
        List<int[]> ends = new ArrayList<>();
        ends.add(new int[]{x, y + h + 1, z});
        int boughs = 6 + rnd.nextInt(2) + (radius > 30 ? 2 : 0);
        double turn = rnd.nextDouble() * Math.PI * 2;
        int reachOut = radius > 30 ? 11 : radius > 18 ? 8 : 6;
        for (int i = 0; i < boughs; i++) {
            double a = turn + i * Math.PI * 2 / boughs + (rnd.nextDouble() - 0.5) * 0.6;
            int len = reachOut + rnd.nextInt(4), from = y + (int) (h * (0.45 + rnd.nextDouble() * 0.35));
            ends.add(new int[]{x + (int) Math.round(Math.cos(a) * len), from + 3 + rnd.nextInt(3), z + (int) Math.round(Math.sin(a) * len), from});
        }
        double blobR = radius > 30 ? 7 : radius > 18 ? 5.5 : 4.2;
        for (int[] e : ends) blob(b, e[0], e[1], e[2], blobR + rnd.nextDouble() * 2, leafB, alt, glow);
        b.box(x, y, z, x + 1, y + h, z + 1, log(logB, Direction.Axis.Y));
        for (int[] r : new int[][]{{-1, 0}, {2, 1}, {0, 2}, {1, -1}}) b.set(x + r[0], y, z + r[1], log(woodB, Direction.Axis.Y));
        for (int i = 1; i < ends.size(); i++) {
            int[] e = ends.get(i);
            line(b, x + (e[0] > x ? 1 : 0), e[3], z + (e[2] > z ? 1 : 0), e[0], e[1], e[2], logB);
        }
    }

    /** A spruce: a straight trunk under tiers of boughs that narrow to a spire. */
    private void spruce(Blueprint b, int x, int y, int z, RandomSource rnd, int h, boolean big) {
        int start = y + (int) (h * (big ? 0.2 : 0.3)), tip = y + h + 2;
        double maxR = big ? 7.5 : 3.4;
        b.add(x - 9, start, z - 9, x + 9, tip, z + 9, (px, py, pz) -> {
            double t = (py - start) / (double) (tip - start);
            double r = maxR * (1 - t) + 0.7;
            if (((py - start) % 3) == 2) r *= 0.62;                  // the gaps between tiers
            double cx = big ? x + 0.5 : x, cz = big ? z + 0.5 : z;
            double d = Math.sqrt(sq(px - cx) + sq(pz - cz));
            if (d > r - hash(px, py, pz, seed) % 5 * 0.15) return null;
            return leaves(Blocks.SPRUCE_LEAVES);
        });
        if (big) b.box(x, y, z, x + 1, y + h, z + 1, log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        else b.box(x, y, z, x, y + h, z, log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        if (big) {
            for (int[] r : new int[][]{{-1, 0}, {2, 1}, {0, 2}, {1, -1}}) b.set(x + r[0], y, z + r[1], log(Blocks.SPRUCE_WOOD, Direction.Axis.Y));
            b.set(x, y + (int) (h * 0.6), z - 1, Blocks.SHROOMLIGHT.defaultBlockState());
            b.set(x + 1, y + (int) (h * 0.4), z + 2, Blocks.SHROOMLIGHT.defaultBlockState());
        }
    }

    /** An acacia: a trunk that forks and leans, and flat spreading crowns. */
    private void acacia(Blueprint b, int x, int y, int z, RandomSource rnd, int h, double r) {
        int fork = y + h / 2;
        b.box(x, y, z, x, fork, z, log(Blocks.ACACIA_LOG, Direction.Axis.Y));
        int forks = r > 5 ? 3 : 2;
        double turn = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < forks; i++) {
            double a = turn + i * Math.PI * 2 / forks + (rnd.nextDouble() - 0.5) * 0.5;
            int out = (int) Math.round(r * 0.55), up = h - h / 2 - i;
            int ex = x + (int) Math.round(Math.cos(a) * out), ez = z + (int) Math.round(Math.sin(a) * out), ey = fork + up;
            final double cr = r - i * 0.8;
            b.add(ex - (int) cr - 1, ey, ez - (int) cr - 1, ex + (int) cr + 1, ey + 1, ez + (int) cr + 1, (px, py, pz) -> {
                double d = Math.sqrt(sq(px - ex) + sq(pz - ez));
                double lim = py == ey ? cr : cr - 1.6;
                return d <= lim - hash(px, py, pz, seed) % 4 * 0.2 ? leaves(Blocks.ACACIA_LEAVES) : null;
            });
            line(b, x, fork, z, ex, ey, ez, Blocks.ACACIA_LOG);
        }
    }

    /** A flowering azalea: a crooked trunk and a round crown of leaves and blossom. */
    private void azalea(Blueprint b, Geo g, RandomSource rnd, int x, int z) {
        int y = g.top(x, z) + 1, h = 5 + rnd.nextInt(3);
        int lx = x, lz = z;
        for (int i = 0; i < h; i++) {
            if (i > 1 && rnd.nextInt(3) == 0) {
                lx += rnd.nextInt(3) - 1;
                lz += rnd.nextInt(3) - 1;
            }
            b.set(lx, y + i, lz, log(Blocks.OAK_LOG, Direction.Axis.Y));
        }
        blob(b, lx, y + h, lz, 3.5 + rnd.nextDouble(), Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, 0.0);
        b.box(lx, y + h - 1, lz, lx, y + h, lz, log(Blocks.OAK_LOG, Direction.Axis.Y));
        b.set(lx, y + h - 2, lz + 1, Blocks.SHROOMLIGHT.defaultBlockState());
    }

    /** An ellipsoid of leaves with a ragged edge and strands drooping from its underside. */
    private void blob(Blueprint b, int cx, int cy, int cz, double r, Block leaf, Block alt, double glow) {
        int ri = (int) Math.ceil(r);
        b.add(cx - ri, cy - ri - 3, cz - ri, cx + ri, cy + ri, cz + ri, (x, y, z) -> {
            double dy = (y - cy) / 0.65;
            double d = Math.sqrt(sq(x - cx) + sq(dy) + sq(z - cz));
            long h = hash(x, y, z, seed + 3);
            boolean inside = d <= r - (h % 7) * 0.18;
            if (!inside) {
                if (y < cy && Math.sqrt(sq(x - cx) + sq(z - cz)) < r * 0.9 && hash(x, 0, z, seed + 9) % 6 == 0) {
                    int under = (int) Math.floor(cy - Math.sqrt(Math.max(0, sq(r) - sq(x - cx) - sq(z - cz))) * 0.65);
                    long drop = hash(x, 0, z, seed + 9) / 6 % 4;
                    if (y < under && y >= under - drop) return leaves(leaf);
                }
                return null;
            }
            if (glow > 0 && d < r - 1.5 && h % 1000 < glow * 1000) return Blocks.SHROOMLIGHT.defaultBlockState();
            return leaves(alt != null && h % 3 == 0 ? alt : leaf);
        });
    }

    /** Logs along a line, turned to run its way. */
    static void line(Blueprint b, int x0, int y0, int z0, int x1, int y1, int z1, Block wood) {
        int n = Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0)));
        int ax = Math.abs(x1 - x0), ay = Math.abs(y1 - y0), az = Math.abs(z1 - z0);
        Direction.Axis axis = ay >= ax && ay >= az ? Direction.Axis.Y : ax >= az ? Direction.Axis.X : Direction.Axis.Z;
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : i / (double) n;
            b.set((int) Math.round(x0 + (x1 - x0) * t), (int) Math.round(y0 + (y1 - y0) * t), (int) Math.round(z0 + (z1 - z0) * t), log(wood, axis));
        }
    }

    /** A standing ring of dark stone set with amethyst, its plane across the way out (ux, uz), lanterns at its feet. */
    private void ring(Blueprint b, int x, int ground, int z, double ux, double uz) {
        double R = radius > 30 ? 7.5 : 5.5, cy = ground + R - 1;
        double tx = -uz, tz = ux;
        int span = (int) R + 2;
        BlockState body = theme == MESA ? Blocks.CUT_RED_SANDSTONE.defaultBlockState() : theme == FROST ? Blocks.PACKED_ICE.defaultBlockState()
                : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState accent = theme == MESA ? Blocks.GOLD_BLOCK.defaultBlockState() : theme == FROST ? Blocks.BLUE_ICE.defaultBlockState()
                : Blocks.AMETHYST_BLOCK.defaultBlockState();
        b.add(x - span, ground - 2, z - span, x + span, ground + (int) (2 * R) + 1, z + span, (px, py, pz) -> {
            double rx = px - x, rz = pz - z;
            if (Math.abs(rx * ux + rz * uz) > 0.55) return null;
            double along = rx * tx + rz * tz, up = py - cy;
            double d = Math.sqrt(along * along + up * up);
            if (Math.abs(d - R) > 0.7) return null;
            double ang = Math.toDegrees(Math.atan2(up, along));
            if (Math.abs(ang - 90) < 9) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
            if (Math.floorMod((int) Math.round(ang), 36) < 7) return accent;
            return hash(px, py, pz, seed) % 5 == 0 && theme != FROST && theme != MESA ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState() : body;
        });
        b.set(x, (int) Math.round(cy + R) - 1, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int s = -1; s <= 1; s += 2) {
            int fx = x + (int) Math.round(tx * (R + 1.5) * s), fz = z + (int) Math.round(tz * (R + 1.5) * s);
            b.set(fx, ground + 1, fz, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
            b.set(fx, ground + 2, fz, Blocks.SOUL_LANTERN.defaultBlockState());
        }
        for (int k = -2; k <= 2; k++) {
            for (int w = -1; w <= 1; w++) {
                int fx = x + (int) Math.round(ux * k + tx * w), fz = z + (int) Math.round(uz * k + tz * w);
                b.set(fx, ground, fz, hash(fx, 0, fz, seed) % 3 == 0 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                b.set(fx, ground + 1, fz, Blueprint.AIR);
            }
        }
    }

    /** A ruined round tower: broken at the top, a ladder up the inside past two floors to a lookout with a cache. */
    private void tower(Blueprint b, Geo g, RandomSource rnd, int x, int z) {
        int ground = g.top(x, z);
        int h = (radius > 30 ? 22 : 15) + rnd.nextInt(6);
        BlockState[] mats = theme == MESA ? new BlockState[]{Blocks.CUT_RED_SANDSTONE.defaultBlockState(), Blocks.RED_SANDSTONE.defaultBlockState(),
                Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState()}
                : theme == AMETHYST ? new BlockState[]{Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
                Blocks.AMETHYST_BLOCK.defaultBlockState()}
                : new BlockState[]{Blocks.STONE_BRICKS.defaultBlockState(), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
                Blocks.CRACKED_STONE_BRICKS.defaultBlockState()};
        double R = 3.6;
        // footing down into the island, walls, broken crown
        b.add(x - 4, ground - 3, z - 4, x + 4, ground + h + 2, z + 4, (px, py, pz) -> {
            double d = Math.sqrt(sq(px - x) + sq(pz - z));
            if (d > R + 0.3) return null;
            if (py <= ground) return mats[0];
            double ang = Math.atan2(pz - z, px - x);
            int crown = ground + h - (int) Math.round(3 + 3 * Math.sin(ang * 2 + seed % 7) + hash(px, 0, pz, seed) % 3);
            if (py > crown) return null;
            if (d < R - 1.1) return Blueprint.AIR;
            if (py % 5 == 3 && hash(px, py, pz, seed) % 3 == 0) return Blueprint.AIR;           // windows
            return mats[(int) (hash(px, py, pz, seed + 1) % 3)];
        });
        // the door, facing the middle of the island
        double len = Math.max(1, Math.sqrt(sq(x) + sq(z)));
        int dx = (int) Math.round(-x / len * 3), dz = (int) Math.round(-z / len * 3);
        b.box(x + dx, ground + 1, z + dz, x + dx, ground + 2, z + dz, Blueprint.AIR);
        // floors and the ladder on the far wall
        int lx = x - Integer.signum(dx) * 2, lz = z - Integer.signum(dz) * 2;
        if (lx == x && lz == z) lx = x + 2;
        Direction ladderFacing = Direction.getNearest(x - lx, 0, z - lz);
        for (int fy = ground + 6; fy < ground + h - 4; fy += 6) {
            final int floorY = fy;
            final int hx = lx, hz = lz;
            b.add(x - 3, fy, z - 3, x + 3, fy, z + 3, (px, py, pz) -> sq(px - x) + sq(pz - z) < sq(R - 1) && !(px == hx && pz == hz)
                    ? Blocks.SPRUCE_PLANKS.defaultBlockState() : null);
            b.set(x, floorY + 1, z, Blocks.LANTERN.defaultBlockState());
        }
        int top = ground + h - 6;
        b.box(lx, ground + 1, lz, lx, top + 1, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladderFacing));
        final int hx2 = lx, hz2 = lz;
        b.add(x - 3, top + 2, z - 3, x + 3, top + 2, z + 3, (px, py, pz) -> sq(px - x) + sq(pz - z) < sq(R - 1) && !(px == hx2 && pz == hz2)
                ? Blocks.SPRUCE_SLAB.defaultBlockState() : null);
        b.chest(x, top + 3, z, Blocks.CHEST.defaultBlockState(), LOOT);
    }

    /** Amethyst spires leaning out of a mossy crown, with budding cores and clusters at their tips. */
    private void crystals(Blueprint b, Geo g, RandomSource rnd, double spread) {
        int n = 3 + rnd.nextInt(3) + (kind == MAIN ? 3 : 0);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, at = radius * rnd.nextDouble() * spread;
            int x = (int) Math.round(Math.cos(a) * at), z = (int) Math.round(Math.sin(a) * at);
            int y = g.top(x, z);
            int len = 6 + rnd.nextInt(radius > 9 ? 9 : 5) + (kind == MAIN ? 6 : 0);
            double lean = 0.15 + rnd.nextDouble() * 0.45, la = rnd.nextDouble() * Math.PI * 2;
            double thick = 1.2 + len / 10.0;
            for (int k = 0; k <= len; k++) {
                double t = k / (double) len, r = thick * (1 - t) + 0.45;
                double sx = x + Math.cos(la) * lean * k, sz = z + Math.sin(la) * lean * k;
                int ri = (int) Math.ceil(r);
                for (int ox = -ri; ox <= ri; ox++) {
                    for (int oz = -ri; oz <= ri; oz++) {
                        double px = Math.round(sx) + ox, pz = Math.round(sz) + oz;
                        if (sq(px - sx) + sq(pz - sz) > r * r) continue;
                        boolean core = sq(px - sx) + sq(pz - sz) < 0.5 && k < len - 2 && k > 0;
                        b.set((int) px, y + k, (int) pz, core ? Blocks.BUDDING_AMETHYST.defaultBlockState() : Blocks.AMETHYST_BLOCK.defaultBlockState());
                    }
                }
                if (k == len) b.set((int) Math.round(sx), y + k + 1, (int) Math.round(sz), Blocks.AMETHYST_CLUSTER.defaultBlockState());
            }
        }
        for (int i = 0; i < 4; i++) {
            int x = rnd.nextInt(radius * 2 + 1) - radius, z = rnd.nextInt(radius * 2 + 1) - radius;
            int y = g.top(Mth.clamp(x, -radius / 2, radius / 2), Mth.clamp(z, -radius / 2, radius / 2)) + 8 + rnd.nextInt(6);
            b.box(x, y, z, x + rnd.nextInt(2), y + 1 + rnd.nextInt(2), z, Blocks.TINTED_GLASS.defaultBlockState());
            b.set(x, y - 1, z, Blocks.CALCITE.defaultBlockState());
        }
    }

    /** A broken colonnade round an altar set with candles, a cache beneath its stone. */
    private void ruin(Blueprint b, Geo g, RandomSource rnd) {
        int n = 6;
        double rr = Math.max(3, radius * 0.5);
        BlockState[] mats = theme == MESA ? new BlockState[]{Blocks.CUT_RED_SANDSTONE.defaultBlockState(), Blocks.RED_SANDSTONE.defaultBlockState(),
                Blocks.CHISELED_RED_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState()}
                : new BlockState[]{Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(),
                Blocks.STONE_BRICKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState()};
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int x = (int) Math.round(Math.cos(a) * rr), z = (int) Math.round(Math.sin(a) * rr), y = g.top(x, z);
            int h = 1 + rnd.nextInt(6);
            for (int k = 1; k <= h; k++) b.set(x, y + k, z, mats[(int) (hash(x, k, z, seed) % 4)]);
            if (h >= 5) b.set(x, y + h + 1, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
            if (h <= 2) b.set(x + 1, g.top(x + 1, z) + 1, z, Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
            if (i % 3 == 0) b.set(x, y + h + 1, z, Blocks.LANTERN.defaultBlockState());
        }
        int y = g.top(0, 0);
        b.box(-1, y, -1, 1, y, 1, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        b.chest(0, y + 1, 0, Blocks.CHEST.defaultBlockState(), LOOT);
        b.set(1, y + 1, 0, Blocks.PURPLE_CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
        b.set(-1, y + 1, 0, Blocks.MAGENTA_CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 2).setValue(BlockStateProperties.LIT, true));
    }
}
