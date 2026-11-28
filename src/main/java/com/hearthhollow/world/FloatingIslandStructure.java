package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.hearthhollow.world.FloatingIslandPiece.*;

/**
 * A floating archipelago high over whatever lies below, in one of five layouts:
 * SMALL - a modest island with a satellite or two;
 * MEDIUM - a main island ringed by groves, crystal islands and a ruin, one or two bridged;
 * LARGE - a great island (a big tree, ring, tower, lake) amid many satellites, several bridged;
 * TWIN - two big islands joined by a long bridge, satellites about them;
 * CHAIN - a meandering string of islands, each bridged to the next.
 * The theme (blossom, lush, frost, mesa, amethyst) follows the biome beneath where it can. Drifting rocks scatter
 * round every layout, at staggered heights. See FloatingIslandPiece and FloatingIslandBridgePiece.
 */
public class FloatingIslandStructure extends Structure {
    public static final Codec<FloatingIslandStructure> CODEC = simpleCodec(FloatingIslandStructure::new);
    /** Everything stays within this of the start, so every chunk that needs a piece knows about it. */
    private static final int REACH = 118;

    public FloatingIslandStructure(StructureSettings settings) {
        super(settings);
    }

    private static final class Isle {
        final int x, y, z, r, d, kind, features;
        final long seed;
        final List<Integer> avoid = new ArrayList<>();

        Isle(int x, int y, int z, int r, int d, int kind, int features, long seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
            this.d = d;
            this.kind = kind;
            this.features = features;
            this.seed = seed;
        }
    }

    private record Link(Isle from, Isle to, int style) {}

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        WorldgenRandom random = ctx.random();
        ChunkPos chunk = ctx.chunkPos();
        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();
        int ground = 0;
        for (int ring = 0; ring <= 2; ring++) {
            int dist = ring * 50;
            for (int k = 0; k < (ring == 0 ? 1 : 8); k++) {
                double a = k * Math.PI / 4;
                ground = Math.max(ground, ctx.chunkGenerator().getFirstOccupiedHeight(cx + (int) (Math.cos(a) * dist), cz + (int) (Math.sin(a) * dist),
                        Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState()));
            }
        }
        int top = ctx.heightAccessor().getMaxBuildHeight() - 60;
        int cy = Math.min(top, Math.max(ground + 70 + random.nextInt(26), 150));
        if (cy - ground < 45) return Optional.empty();
        int theme = theme(ctx, cx, ground, cz, random);

        List<Isle> isles = new ArrayList<>();
        List<Link> links = new ArrayList<>();
        int roll = random.nextInt(100);
        if (roll < 26) small(random, cx, cy, cz, isles, links);
        else if (roll < 52) medium(random, cx, cy, cz, isles, links);
        else if (roll < 66) large(random, cx, cy, cz, isles, links);
        else if (roll < 83) twin(random, cx, cy, cz, isles, links);
        else chain(random, cx, cy, cz, isles, links);
        rocks(random, cx, cy, cz, isles, isles.size() < 4 ? 4 + random.nextInt(4) : 6 + random.nextInt(7));

        // keep everything in reach of the start
        isles.removeIf(s -> Math.max(Math.abs(s.x - cx), Math.abs(s.z - cz)) + reach(s.r) > REACH);
        links.removeIf(l -> !isles.contains(l.from) || !isles.contains(l.to));

        // the bridges, from edge to facing edge
        List<FloatingIslandBridgePiece> bridges = new ArrayList<>();
        for (Link l : links) {
            Isle p = l.from, q = l.to;
            double len = Math.sqrt(sq(q.x - p.x) + sq(q.z - p.z)), ux = (q.x - p.x) / len, uz = (q.z - p.z) / len;
            Geo gp = new Geo(p.seed, p.r, p.d), gq = new Geo(q.seed, q.r, q.d);
            int[] ea = gp.edge(ux, uz), eb = gq.edge(-ux, -uz);
            BlockPos a = new BlockPos(p.x + ea[0], p.y + gp.top(ea[0], ea[1]), p.z + ea[1]);
            BlockPos b = new BlockPos(q.x + eb[0], q.y + gq.top(eb[0], eb[1]), q.z + eb[1]);
            double gap = Math.sqrt(sq(b.getX() - a.getX()) + sq(b.getZ() - a.getZ()));
            int style = l.style;
            if (style == FloatingIslandBridgePiece.ARCH && gap > 26) style = FloatingIslandBridgePiece.STONE;
            if (gap > 48 || gap < 3 || Math.abs(b.getY() - a.getY()) > Math.max(3, gap * 0.45)) continue;
            bridges.add(new FloatingIslandBridgePiece(a, b, style, theme, random.nextLong()));
            p.avoid.add((int) Math.round(Math.toDegrees(Math.atan2(uz, ux))));
            q.avoid.add((int) Math.round(Math.toDegrees(Math.atan2(-uz, -ux))));
        }

        return Optional.of(new GenerationStub(new BlockPos(cx, cy, cz), builder -> {
            for (Isle s : isles) {
                builder.addPiece(new FloatingIslandPiece(new BlockPos(s.x, s.y, s.z), s.r, s.d, s.kind, theme, s.features, s.seed,
                        s.avoid.stream().mapToInt(Integer::intValue).toArray()));
            }
            bridges.forEach(builder::addPiece);
        }));
    }

    // ------------------------------------------------------------------------------------------------ theme

    private static int theme(GenerationContext ctx, int x, int y, int z, RandomSource random) {
        Holder<Biome> biome = ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), ctx.randomState().sampler());
        if (biome.is(Tags.Biomes.IS_SNOWY)) return FROST;
        if (biome.is(BiomeTags.IS_BADLANDS) || biome.is(BiomeTags.IS_SAVANNA) || biome.is(Tags.Biomes.IS_DESERT)) return MESA;
        if (biome.is(Biomes.CHERRY_GROVE)) return BLOSSOM;
        if (biome.is(BiomeTags.IS_JUNGLE) || biome.is(Tags.Biomes.IS_SWAMP) || biome.is(Biomes.LUSH_CAVES)) return LUSH;
        int r = random.nextInt(100);
        return r < 34 ? BLOSSOM : r < 62 ? LUSH : r < 78 ? AMETHYST : r < 89 ? FROST : MESA;
    }

    // ------------------------------------------------------------------------------------------------ layouts

    private static int mainFeatures(RandomSource random, double ring, double tower, double lake) {
        int f = TREE;
        if (random.nextDouble() < ring) f |= RING;
        if (random.nextDouble() < tower) f |= TOWER;
        if (random.nextDouble() < lake) f |= LAKE;
        return f;
    }

    private static int style(RandomSource random) {
        int r = random.nextInt(100);
        return r < 45 ? FloatingIslandBridgePiece.ROPE : r < 72 ? FloatingIslandBridgePiece.STONE : FloatingIslandBridgePiece.ARCH;
    }

    private static Isle island(RandomSource random, int x, int y, int z, int r, double depthScale, int kind, int features) {
        return new Isle(x, y, z, r, (int) (r * depthScale) + random.nextInt(Math.max(2, r / 4)), kind, features, random.nextLong());
    }

    /** Satellites round a main island at (cx, cy, cz) of radius mr; the first `level` keep near its height (to bridge). */
    private static void satellites(RandomSource random, int cx, int cy, int cz, int mr, int n, int rMin, int rMax, int far, int level,
                                   int[] kinds, List<Isle> isles) {
        double turn = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            for (int attempt = 0; attempt < 8; attempt++) {
                int r = rMin + random.nextInt(rMax - rMin + 1);
                double a = turn + i * Math.PI * 2 / n + (random.nextDouble() - 0.5) * 0.6;
                double dist = mr * 1.15 + r * 1.15 + 8 + random.nextInt(i < level ? 8 : far);
                int dy = i < level ? random.nextInt(7) - 4 : random.nextInt(34) - 20;
                Isle s = island(random, cx + (int) (Math.cos(a) * dist), cy + dy, cz + (int) (Math.sin(a) * dist), r, 1.3,
                        kinds[i % kinds.length], 0);
                if (clear(s, isles)) {
                    isles.add(s);
                    break;
                }
            }
        }
    }

    private static void small(RandomSource random, int cx, int cy, int cz, List<Isle> isles, List<Link> links) {
        int mr = 12 + random.nextInt(6);
        Isle main = island(random, cx, cy, cz, mr, 1.2, MAIN, mainFeatures(random, 0.45, 0, 0.3));
        isles.add(main);
        int[] kinds = {GROVE, CRYSTAL, RUIN};
        shuffle(random, kinds);
        satellites(random, cx, cy, cz, mr, 1 + random.nextInt(3), 5, 8, 14, 1, kinds, isles);
        if (isles.size() > 1 && random.nextBoolean()) links.add(new Link(main, isles.get(1), style(random)));
    }

    private static void medium(RandomSource random, int cx, int cy, int cz, List<Isle> isles, List<Link> links) {
        int mr = 22 + random.nextInt(10);
        Isle main = island(random, cx, cy, cz, mr, 1.05, MAIN, mainFeatures(random, 0.7, 0.3, 0.3));
        isles.add(main);
        satellites(random, cx, cy, cz, mr, 4 + random.nextInt(3), 7, 13, 22, 2, new int[]{GROVE, CRYSTAL, RUIN, GROVE, CRYSTAL, RUIN}, isles);
        if (isles.size() > 1) links.add(new Link(main, isles.get(1), FloatingIslandBridgePiece.ROPE));
        if (isles.size() > 2 && random.nextDouble() < 0.5) links.add(new Link(main, isles.get(2), style(random)));
    }

    private static void large(RandomSource random, int cx, int cy, int cz, List<Isle> isles, List<Link> links) {
        int mr = 36 + random.nextInt(9);
        Isle main = island(random, cx, cy, cz, mr, 0.95, MAIN, mainFeatures(random, 1, 0.6, 0.5));
        isles.add(main);
        satellites(random, cx, cy, cz, mr, 6 + random.nextInt(3), 8, 15, 16, 3,
                new int[]{GROVE, RUIN, CRYSTAL, GROVE, CRYSTAL, RUIN, GROVE, CRYSTAL}, isles);
        for (int i = 1; i < Math.min(isles.size(), 4); i++) {
            if (i < 3 || random.nextBoolean()) links.add(new Link(main, isles.get(i), style(random)));
        }
    }

    private static void twin(RandomSource random, int cx, int cy, int cz, List<Isle> isles, List<Link> links) {
        int r1 = 19 + random.nextInt(9), r2 = 17 + random.nextInt(9), gap = 12 + random.nextInt(12);
        double a = random.nextDouble() * Math.PI * 2, ux = Math.cos(a), uz = Math.sin(a);
        double d1 = r1 * 1.15 + gap / 2.0, d2 = r2 * 1.15 + gap / 2.0;
        Isle one = island(random, cx - (int) (ux * d1), cy, cz - (int) (uz * d1), r1, 1.05, MAIN, mainFeatures(random, 0.8, 0, 0.25));
        Isle two = island(random, cx + (int) (ux * d2), cy + random.nextInt(9) - 4, cz + (int) (uz * d2), r2, 1.05, MAIN,
                TREE | (random.nextBoolean() ? TOWER : LAKE) | (random.nextDouble() < 0.3 ? RING : 0));
        isles.add(one);
        isles.add(two);
        links.add(new Link(one, two, random.nextBoolean() ? FloatingIslandBridgePiece.STONE : style(random)));
        // satellites off the sides of the pair
        int n = 3 + random.nextInt(3);
        int[] kinds = {GROVE, CRYSTAL, RUIN, GROVE, CRYSTAL};
        for (int i = 0; i < n; i++) {
            for (int attempt = 0; attempt < 8; attempt++) {
                int r = 6 + random.nextInt(7);
                double sa = a + Math.PI / 2 + (i % 2) * Math.PI + (random.nextDouble() - 0.5) * 1.4;
                double dist = Math.max(r1, r2) + r * 1.15 + 12 + random.nextInt(18);
                Isle s = island(random, cx + (int) (Math.cos(sa) * dist), cy + random.nextInt(30) - 18, cz + (int) (Math.sin(sa) * dist), r, 1.3,
                        kinds[i], 0);
                if (clear(s, isles)) {
                    isles.add(s);
                    break;
                }
            }
        }
    }

    private static void chain(RandomSource random, int cx, int cy, int cz, List<Isle> isles, List<Link> links) {
        int n = 4 + random.nextInt(3);
        int[] radii = new int[n];
        int[] kinds = new int[n];
        int[] cycle = {GROVE, RUIN, CRYSTAL, GROVE, CRYSTAL};
        for (int i = 0; i < n; i++) {
            boolean main = i == n / 2;
            radii[i] = main ? 14 + random.nextInt(6) : 7 + random.nextInt(7);
            kinds[i] = main ? MAIN : cycle[(i + random.nextInt(2)) % cycle.length];
        }
        double a = random.nextDouble() * Math.PI * 2, x = 0, z = 0;
        int y = 0;
        double[][] at = new double[n][3];
        for (int i = 1; i < n; i++) {
            a += (random.nextDouble() - 0.5) * 1.0;
            double step = radii[i - 1] * 1.15 + radii[i] * 1.15 + 9 + random.nextInt(10);
            x += Math.cos(a) * step;
            z += Math.sin(a) * step;
            y += random.nextInt(9) - 4;
            at[i] = new double[]{x, y, z};
        }
        double mx = (at[0][0] + at[n - 1][0]) / 2, mz = (at[0][2] + at[n - 1][2]) / 2;
        Isle prev = null;
        for (int i = 0; i < n; i++) {
            int f = kinds[i] == MAIN ? mainFeatures(random, 0.6, 0.35, 0.2) : 0;
            Isle s = island(random, cx + (int) Math.round(at[i][0] - mx), cy + (int) at[i][1], cz + (int) Math.round(at[i][2] - mz), radii[i],
                    kinds[i] == MAIN ? 1.15 : 1.3, kinds[i], f);
            isles.add(s);
            if (prev != null) links.add(new Link(prev, s, style(random)));
            prev = s;
        }
    }

    private static void rocks(RandomSource random, int cx, int cy, int cz, List<Isle> isles, int n) {
        for (int i = 0; i < n; i++) {
            int r = 2 + random.nextInt(3);
            double a = random.nextDouble() * Math.PI * 2, dist = 20 + random.nextInt(85);
            Isle s = new Isle(cx + (int) (Math.cos(a) * dist), cy - 26 + random.nextInt(48), cz + (int) (Math.sin(a) * dist), r, 2 + random.nextInt(4),
                    ROCK, 0, random.nextLong());
            if (clear(s, isles)) isles.add(s);
        }
    }

    private static void shuffle(RandomSource random, int[] a) {
        for (int i = a.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1), t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
    }

    /** Far enough from the others not to run into them (or wholly above or below them). */
    private static boolean clear(Isle s, List<Isle> isles) {
        for (Isle o : isles) {
            double gap = Math.sqrt(sq(s.x - o.x) + sq(s.z - o.z)) - (s.r + o.r) * 1.2;
            boolean apart = s.y - s.d * 2 > o.y + 10 || o.y - o.d * 2 > s.y + 10;
            if (gap < 4 && !apart) return false;
        }
        return true;
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.FLOATING_ISLAND.get();
    }
}
