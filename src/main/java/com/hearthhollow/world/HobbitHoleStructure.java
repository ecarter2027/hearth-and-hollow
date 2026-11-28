package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A hobbit warren. Only its entrance shows: a door and garden in a little knoll, an entry hall and a stairwell down.
 * Everything else branches out underground from the bottom of the stairs, a piece at a time like a stronghold:
 * passages, corners, junctions, hub halls, stairways down a level, and rooms.
 *
 * The entrance is placed like the old hobbit holes: of the four facings it takes the one whose garden is level and
 * whose back runs into the highest ground, the floor level with the ground at the door. Underground pieces join
 * opening to opening (jigsaw markers in the templates, facing out) and are only kept where they don't overlap
 * another piece and stay buried, with at least two blocks of earth over their ceilings. Openings that lead nowhere
 * are closed with a cap piece (an alcove of bookshelves, barrels or stone).
 */
public class HobbitHoleStructure extends Structure {
    /** A piece the warren can grow; required ones (bedroom, kitchen, cellar, pantry) every warren must have. */
    public record PieceEntry(ResourceLocation id, String kind, int weight, boolean required) {
        static final Codec<PieceEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(PieceEntry::id),
                Codec.STRING.fieldOf("kind").forGetter(PieceEntry::kind),
                Codec.INT.fieldOf("weight").forGetter(PieceEntry::weight),
                Codec.BOOL.optionalFieldOf("required", false).forGetter(PieceEntry::required)
        ).apply(i, PieceEntry::new));
    }

    public static final Codec<HobbitHoleStructure> CODEC = RecordCodecBuilder.create(i -> i.group(
            settingsCodec(i),
            Codec.list(ResourceLocation.CODEC).fieldOf("entrances").forGetter(s -> s.entrances),
            Codec.list(PieceEntry.CODEC).fieldOf("pieces").forGetter(s -> s.pieces),
            Codec.list(Codec.list(Codec.INT)).optionalFieldOf("covers", List.of()).forGetter(s -> s.covers),
            Codec.INT.fieldOf("floor").forGetter(s -> s.floor),
            Codec.INT.fieldOf("max_pieces").forGetter(s -> s.maxPieces),
            Codec.INT.fieldOf("max_depth").forGetter(s -> s.maxDepth)
    ).apply(i, HobbitHoleStructure::new));

    /** The garden may slope at most this much across its width. */
    private static final int MAX_GARDEN_SLOPE = 6;
    /** Give up on terrain rougher than this across the entrance's plot (cliffs, mountains). */
    private static final int MAX_RELIEF = 30;
    /** The land just in front of the gate may stand at most this much above the garden (the bank is cut back). */
    private static final int MAX_FRONT_RISE = 3;
    /** Tries at growing the warren from the entrance before the spot is given up. */
    private static final int GROW_TRIES = 6;
    /** -Dhearthhollow.debugWarrens=true logs why each spot was or wasn't used. */
    private static final boolean DEBUG = Boolean.getBoolean("hearthhollow.debugWarrens");
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    /** Earth kept over an underground piece's ceiling. */
    private static final int COVER = 2;
    /** Spacing of the terrain samples that check pieces stay buried. */
    private static final int GRID = 4;
    /** Pieces stay this close to the start (well within the 8 chunks structure pieces may reach, and /place has to
     *  generate every chunk a warren touches there and then). */
    private static final int MAX_REACH = 64;
    /** Fewer underground pieces than this and the spot is given up (it's too shallow or cramped for a warren). */
    private static final int MIN_PIECES = 4;
    /** ...but if no try fits them all, the best try is kept as long as it has at least this many. */
    private static final int MIN_FALLBACK_PIECES = 2;

    /** Openings per piece template (they never change once loaded). */
    private static final Map<ResourceLocation, Integer> WAYS = new java.util.concurrent.ConcurrentHashMap<>();

    private final List<ResourceLocation> entrances;
    private final List<PieceEntry> pieces;
    /** Each entrance's cover map (see HobbitHolePiece), in the order of entrances. */
    private final List<List<Integer>> covers;
    private final int floor, maxPieces, maxDepth;

    public HobbitHoleStructure(StructureSettings settings, List<ResourceLocation> entrances, List<PieceEntry> pieces,
                               List<List<Integer>> covers, int floor, int maxPieces, int maxDepth) {
        super(settings);
        this.entrances = entrances;
        this.pieces = pieces;
        this.covers = covers;
        this.floor = floor;
        this.maxPieces = maxPieces;
        this.maxDepth = maxDepth;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        WorldgenRandom random = ctx.random();
        ResourceLocation id = entrances.get(random.nextInt(entrances.size()));
        StructureTemplate template = ctx.structureTemplateManager().getOrCreate(id);
        Vec3i size = template.getSize();
        if (size.getX() == 0) return Optional.empty();
        int w = size.getX(), d = size.getZ(), door = w / 2;
        BlockPos pivot = new BlockPos(w / 2, 0, d / 2);
        ChunkPos chunk = ctx.chunkPos();
        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();

        int[][] garden = {{door, 1}, {door - 4, 1}, {door + 4, 1}, {door, 3}, {door - 3, 3}, {door + 3, 3}};
        int[][] front = {{door, -3}, {door - 4, -3}, {door + 4, -3}, {door, -7}};
        int[][] back = {{door, d / 2}, {door, d * 3 / 4}, {w / 4, d * 3 / 5}, {w * 3 / 4, d * 3 / 5}, {door - 6, 6}, {door + 6, 6}};

        Rotation best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        StringBuilder why = DEBUG ? new StringBuilder() : null;
        int bestFloor = 0;
        for (Rotation rot : Rotation.values()) {
            int min, max;
            int gMin = Integer.MAX_VALUE, gMax = Integer.MIN_VALUE, gSum = 0;
            boolean wet = false;
            for (int[] p : garden) {
                BlockPos t = StructureTemplate.transform(new BlockPos(p[0], 0, p[1]), Mirror.NONE, rot, pivot);
                int x = cx + t.getX() - pivot.getX(), z = cz + t.getZ() - pivot.getZ();
                int h = top(ctx, x, z, Heightmap.Types.WORLD_SURFACE_WG);
                wet |= top(ctx, x, z, Heightmap.Types.OCEAN_FLOOR_WG) < h;
                gMin = Math.min(gMin, h);
                gMax = Math.max(gMax, h);
                gSum += h;
            }
            if (wet || gMax - gMin > MAX_GARDEN_SLOPE) {
                if (DEBUG) why.append(rot).append(wet ? " wet" : " garden slope " + (gMax - gMin)).append("; ");
                continue;
            }
            // the floor goes in at the garden's highest point: the low side is built up to it, rather than the high side
            // left standing over a sunken garden
            int gardenY = gMax;
            // the land in front of the gate shouldn't rise above the garden much: that faces the door into a slope
            int fSum = 0;
            for (int[] p : front) {
                BlockPos t = StructureTemplate.transform(new BlockPos(p[0], 0, p[1]), Mirror.NONE, rot, pivot);
                fSum += top(ctx, cx + t.getX() - pivot.getX(), cz + t.getZ() - pivot.getZ(), Heightmap.Types.WORLD_SURFACE_WG);
            }
            if (fSum / (float) front.length > gardenY + MAX_FRONT_RISE) {
                if (DEBUG) why.append(rot).append(" front rises ").append(fSum / front.length - gardenY).append("; ");
                continue;
            }
            double backSum = 0;
            min = gMin;
            max = gMax;
            for (int[] p : back) {
                BlockPos t = StructureTemplate.transform(new BlockPos(p[0], 0, p[1]), Mirror.NONE, rot, pivot);
                int h = top(ctx, cx + t.getX() - pivot.getX(), cz + t.getZ() - pivot.getZ(), Heightmap.Types.WORLD_SURFACE_WG);
                backSum += Math.min(h, gardenY + 8);
                min = Math.min(min, h);
                max = Math.max(max, h);
            }
            if (max - min > MAX_RELIEF) {
                if (DEBUG) why.append(rot).append(" relief ").append(max - min).append("; ");
                continue;
            }
            // dug into rising ground beats flat ground beats a hilltop; a level garden beats a lumpy one
            double score = backSum / back.length - gardenY - 1.5 * (gMax - gMin);
            if (score > bestScore) {
                bestScore = score;
                best = rot;
                bestFloor = gardenY;
            }
        }
        // the land falls away steeply behind every way it could face: it would sit on a crest with its back in the air
        if (best == null || bestScore < -6) {
            if (DEBUG) LOGGER.info("warren {} at {}: no facing fits the ground (best score {}): {}", id, chunk, bestScore, why);
            return Optional.empty();
        }

        BlockPos origin = new BlockPos(cx - pivot.getX(), bestFloor - floor, cz - pivot.getZ());
        int index = entrances.indexOf(id);
        int[] cover = index < covers.size() ? covers.get(index).stream().mapToInt(Integer::intValue).toArray() : null;
        HobbitHolePiece entrance = new HobbitHolePiece(ctx.structureTemplateManager(), id, origin, best, pivot, floor, true, cover);
        // a warren that comes out too small or without all its rooms is grown afresh (the same random carries on, so
        // each try branches differently) before the spot is given up
        // ground heights are worked out from the terrain noise (costly), so every try shares the ones already known
        Long2IntOpenHashMap ground = new Long2IntOpenHashMap();
        Warren warren = null;
        for (int tryNo = 0; tryNo < GROW_TRIES; tryNo++) {
            Warren attempt = grow(ctx, random, ground, template, entrance, origin, best, pivot, bestFloor, new BlockPos(cx, bestFloor, cz));
            if (DEBUG) LOGGER.info("warren {} at {}: try {} grew {} pieces, missing {}", id, chunk, tryNo + 1, attempt.underground,
                    attempt.missing().stream().map(e -> e.id().getPath()).toList());
            // keep the best try: all its rooms beats fewer, more pieces beats fewer
            if (warren == null || attempt.missing().size() < warren.missing().size()
                    || attempt.missing().size() == warren.missing().size() && attempt.underground > warren.underground) warren = attempt;
            if (warren.underground >= MIN_PIECES && warren.missing().isEmpty()) break;
            // nothing at all fits behind the stairs: another try would only fail the same way
            if (attempt.underground == 0) break;
        }
        // where the ground leaves no room for every room, a smaller warren is still better than none
        if (warren == null || warren.underground < MIN_FALLBACK_PIECES) return Optional.empty();
        if (DEBUG) LOGGER.info("warren {} at {}: {} pieces", id, chunk, warren.underground);
        List<StructurePiece> placed = warren.placed;
        return Optional.of(new GenerationStub(new BlockPos(cx, bestFloor, cz), builder -> placed.forEach(builder::addPiece)));
    }

    private Warren grow(GenerationContext ctx, WorldgenRandom random, Long2IntOpenHashMap ground, StructureTemplate template, HobbitHolePiece entrance, BlockPos origin,
                        Rotation best, BlockPos pivot, int bestFloor, BlockPos start) {
        Warren warren = new Warren(ctx, random, ground, start);
        warren.placed.add(entrance);
        // the entrance blocks the warren only where it has anything: the surface part (garden, knoll, hall) and the
        // stairwell going down; the hill's plot runs on over the ground where the first pieces go
        BoundingBox all = HobbitHolePiece.widen(entrance.getBoundingBox(), -8);
        warren.boxes.add(new BoundingBox(all.minX(), bestFloor - 1, all.minZ(), all.maxX(), all.maxY(), all.maxZ()));
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(best).setRotationPivot(pivot);
        for (StructureTemplate.StructureBlockInfo c : template.filterBlocks(origin, settings, Blocks.JIGSAW)) {
            Direction out = JigsawBlock.getFrontFacing(c.state()), side = out.getClockWise();
            BlockPos a = c.pos().relative(side, 2).below(), b = c.pos().relative(out.getOpposite(), floor + 4).relative(side, -2);
            warren.boxes.add(BoundingBox.fromCorners(a, new BlockPos(b.getX(), bestFloor, b.getZ())));
            warren.open.add(new Open(c.pos(), out, 0));
        }
        warren.grow();
        return warren;
    }

    /** y of the topmost block of a column (the ground's top layer). */
    private static int top(GenerationContext ctx, int x, int z, Heightmap.Types type) {
        return ctx.chunkGenerator().getFirstOccupiedHeight(x, z, type, ctx.heightAccessor(), ctx.randomState());
    }

    /** An opening not yet built onto: the marker's position (in the doorway) and the way out of it. */
    private record Open(BlockPos pos, Direction dir, int depth) {}

    /** Grows the underground part piece by piece from the openings left, picked at random so it branches every way. */
    private final class Warren {
        final GenerationContext ctx;
        final WorldgenRandom random;
        final BlockPos start;
        final StructureTemplateManager manager;
        final List<StructurePiece> placed = new ArrayList<>();
        final List<BoundingBox> boxes = new ArrayList<>();
        final List<Open> open = new ArrayList<>();
        final Map<ResourceLocation, Integer> used = new HashMap<>();
        final Long2IntOpenHashMap ground;
        int underground;

        Warren(GenerationContext ctx, WorldgenRandom random, Long2IntOpenHashMap ground, BlockPos start) {
            this.ground = ground;
            this.ctx = ctx;
            this.random = random;
            this.start = start;
            this.manager = ctx.structureTemplateManager();
        }

        /** The required rooms not built yet. */
        ObjectArrayList<PieceEntry> missing() {
            ObjectArrayList<PieceEntry> out = new ObjectArrayList<>();
            for (PieceEntry e : pieces) {
                if (e.required() && !used.containsKey(e.id())) out.add(e);
            }
            return out;
        }

        void grow() {
            // first the warren branches out; openings nothing fits (or past the budget) are kept aside
            List<Open> spare = new ArrayList<>();
            while (!open.isEmpty()) {
                Open o = open.remove(random.nextInt(open.size()));
                boolean built = false;
                // a room the warren must have goes in early wherever another passage is still open, so it can't end
                // the warren (most rooms are dead ends)
                ObjectArrayList<PieceEntry> missing = missing();
                if (o.depth() > 0 && !open.isEmpty() && !missing.isEmpty()) {
                    Util.shuffle(missing, random);
                    for (PieceEntry e : missing) {
                        if (built = place(e, o, false)) break;
                    }
                }
                if (!built && underground < maxPieces && o.depth() < maxDepth) {
                    for (int attempt = 0; attempt < 8 && !built; attempt++) {
                        PieceEntry e = pick(o.depth(), open.size());
                        if (e == null) break;
                        built = place(e, o, false);
                    }
                }
                if (!built) spare.add(o);
            }
            // then the rooms every warren must have go into the spare openings (past the budget if need be); most are
            // dead ends, so fitting them earlier would have closed off the passages the warren grows along
            for (PieceEntry e : missing()) {
                for (int i = 0; i < spare.size(); i++) {
                    Open o = spare.get(i);
                    if (o.depth() > 0 && place(e, o, false)) {
                        spare.remove(i);
                        spare.addAll(open);     // a room with a second doorway leaves that one spare too
                        open.clear();
                        break;
                    }
                }
            }
            // and every opening still leading nowhere is closed (if even a cap won't fit, it backs onto another piece)
            ObjectArrayList<PieceEntry> caps = new ObjectArrayList<>(pieces.stream().filter(p -> p.kind().equals("cap")).toList());
            for (Open o : spare) {
                Util.shuffle(caps, random);
                for (PieceEntry cap : caps) {
                    if (place(cap, o, true)) break;
                }
            }
        }

        /** A weighted pick: passages and junctions while the warren is young, rooms (each at most once) as it fills.
         *  A dead end (a piece with no other way on) is never put at the warren's last open passage until it's mostly
         *  grown: otherwise a single room could end the whole warren a piece in. fronts: other openings still waiting. */
        PieceEntry pick(int depth, int fronts) {
            boolean late = underground >= maxPieces * 2 / 3 || depth >= maxDepth - 2;
            int total = 0;
            int[] weights = new int[pieces.size()];
            for (int i = 0; i < pieces.size(); i++) {
                PieceEntry e = pieces.get(i);
                int w = e.weight() * 4;
                switch (e.kind()) {
                    case "cap" -> w = 0;
                    case "room" -> {
                        if (depth == 0 || used.getOrDefault(e.id(), 0) > 0) w = 0;
                        else if (e.required()) w *= 3;
                        else if (late) w *= 3;
                        else if (depth == 1) w /= 2;
                    }
                    case "stairs" -> {
                        if (late) w = 0;
                        else if (depth == 0) w /= 2;
                    }
                    case "junction" -> {
                        if (depth == 0) w = 0;
                        else if (late) w /= 4;
                    }
                    default -> {
                        if (late) w /= 3;
                    }
                }
                if (fronts == 0 && !late && ways(e) <= 1) w = 0;
                weights[i] = w;
                total += w;
            }
            if (total <= 0) return null;
            int r = random.nextInt(total);
            for (int i = 0; i < weights.length; i++) {
                r -= weights[i];
                if (r < 0) return pieces.get(i);
            }
            return null;
        }

        /** How many openings a piece has. */
        int ways(PieceEntry e) {
            return WAYS.computeIfAbsent(e.id(), id -> manager.getOrCreate(id).filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.JIGSAW).size());
        }

        /** Tries the piece against the opening in every rotation and through each of its own openings. */
        boolean place(PieceEntry e, Open o, boolean cap) {
            StructureTemplate t = manager.getOrCreate(e.id());
            if (t.getSize().getX() == 0) return false;
            Direction want = o.dir().getOpposite();
            BlockPos target = o.pos().relative(o.dir());
            for (Rotation r : Rotation.getShuffled(random)) {
                StructurePlaceSettings s = new StructurePlaceSettings().setRotation(r).setRotationPivot(BlockPos.ZERO);
                ObjectArrayList<StructureTemplate.StructureBlockInfo> cons = new ObjectArrayList<>(t.filterBlocks(BlockPos.ZERO, s, Blocks.JIGSAW));
                Util.shuffle(cons, random);
                for (StructureTemplate.StructureBlockInfo c : cons) {
                    if (JigsawBlock.getFrontFacing(c.state()) != want) continue;
                    BlockPos origin = target.subtract(c.pos());
                    BoundingBox box = t.getBoundingBox(s, origin);
                    // cheap checks first: working out whether it stays buried means sampling the terrain
                    if (overlaps(box) || !cap && (tooFar(box) || !buried(box))) {
                        if (DEBUG && o.depth() == 0) LOGGER.info("  first piece {} {}: {}", e.id().getPath(), r,
                                overlaps(box) ? "overlaps" : tooFar(box) ? "too far" : "not buried (top " + box.maxY() + ")");
                        continue;
                    }
                    placed.add(new HobbitHolePiece(manager, e.id(), origin, r, BlockPos.ZERO, 0, false, null));
                    boxes.add(box);
                    if (!cap) {
                        underground++;
                        used.merge(e.id(), 1, Integer::sum);
                        for (StructureTemplate.StructureBlockInfo other : cons) {
                            if (other != c) open.add(new Open(other.pos().offset(origin), JigsawBlock.getFrontFacing(other.state()), o.depth() + 1));
                        }
                    }
                    return true;
                }
            }
            return false;
        }

        boolean overlaps(BoundingBox box) {
            for (BoundingBox b : boxes) {
                if (b.intersects(box)) return true;
            }
            return false;
        }

        boolean tooFar(BoundingBox box) {
            return Math.max(Math.max(Math.abs(box.minX() - start.getX()), Math.abs(box.maxX() - start.getX())),
                    Math.max(Math.abs(box.minZ() - start.getZ()), Math.abs(box.maxZ() - start.getZ()))) > MAX_REACH;
        }

        /** Under the ground everywhere, and clear of the bottom of the world. The ground is sampled on a fixed world
         *  grid every GRID blocks (reaching just past the box), so pieces near each other share their samples. */
        boolean buried(BoundingBox box) {
            if (box.minY() < ctx.heightAccessor().getMinBuildHeight() + 4) return false;
            int need = box.maxY() + COVER;
            for (int x = Math.floorDiv(box.minX(), GRID) * GRID; x <= box.maxX() + GRID - 1; x += GRID) {
                for (int z = Math.floorDiv(box.minZ(), GRID) * GRID; z <= box.maxZ() + GRID - 1; z += GRID) {
                    if (groundTop(x, z) < need) return false;
                }
            }
            return true;
        }

        /** The top solid block of a column (water doesn't count as cover). */
        int groundTop(int x, int z) {
            long key = ChunkPos.asLong(x, z);
            if (ground.containsKey(key)) return ground.get(key);
            int h = top(ctx, x, z, Heightmap.Types.OCEAN_FLOOR_WG);
            ground.put(key, h);
            return h;
        }
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.HOBBIT_HOLE.get();
    }
}
