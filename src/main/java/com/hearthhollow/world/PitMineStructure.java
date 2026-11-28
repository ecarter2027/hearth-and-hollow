package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftPieces;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftStructure;

import java.util.Optional;

/**
 * An old open-pit mine: a great round pit (150 to 200 blocks across, 65 to 95 deep) stepped down in benches, a haul road spiralling to
 * the bottom, and an old mineshaft under the floor whose tunnels break out of the lowest walls (a real vanilla
 * mineshaft, built round a room just beneath the pit floor and reached by a ladder shaft). Cranes, miners' huts and
 * lantern posts stand about the rim and the benches.
 */
public class PitMineStructure extends Structure {
    public static final Codec<PitMineStructure> CODEC = simpleCodec(PitMineStructure::new);

    public PitMineStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        WorldgenRandom random = ctx.random();
        ChunkPos chunk = ctx.chunkPos();
        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();
        int radius = 75 + random.nextInt(26);   // 150 to 200 across: with the rim huts, within the 8 chunks a structure may reach
        // the rim's height: the median of the ground round it; give up on water and on mountains
        int[] h = new int[16];
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16;
            int x = cx + (int) (Math.cos(a) * radius), z = cz + (int) (Math.sin(a) * radius);
            int surface = top(ctx, x, z, Heightmap.Types.WORLD_SURFACE_WG), floor = top(ctx, x, z, Heightmap.Types.OCEAN_FLOOR_WG);
            if (floor < surface) return Optional.empty();
            h[i] = surface;
        }
        int centre = top(ctx, cx, cz, Heightmap.Types.WORLD_SURFACE_WG);
        if (top(ctx, cx, cz, Heightmap.Types.OCEAN_FLOOR_WG) < centre) return Optional.empty();
        java.util.Arrays.sort(h);
        if (h[15] - h[0] > 45) return Optional.empty();
        // the rim sits at the lower ground round the edge (so little of the top bench is left standing over a dip)
        int rim = h[4];
        int benchH = 6, benchW = 5;
        int levels = Math.min((65 + random.nextInt(31)) / benchH, (radius - 16) / benchW);   // 65 to 95 deep, as the width allows
        int floorY = rim - levels * benchH;
        if (floorY < ctx.heightAccessor().getMinBuildHeight() + 20) return Optional.empty();
        long seed = random.nextLong();
        PitMinePiece pit = new PitMinePiece(new BlockPos(cx, rim, cz), radius, levels, benchH, benchW, seed,
                rimHeights(ctx, cx, cz, radius));
        return Optional.of(new GenerationStub(new BlockPos(cx, rim, cz), builder -> {
            // the old mineshaft under the floor: a vanilla one, moved so its room lies just beneath the pit's bottom;
            // the pit, placed after it, cuts away whatever of it rises into the pit, opening its tunnels on the walls
            MineshaftPieces.MineShaftRoom room = new MineshaftPieces.MineShaftRoom(0, random, cx - 4, cz - 4, MineshaftStructure.Type.NORMAL);
            builder.addPiece(room);
            room.addChildren(room, builder, random);
            BoundingBox rb = room.getBoundingBox();
            builder.offsetPiecesVertically(floorY - 1 - rb.maxY() - 1);
            builder.addPiece(pit);
        }));
    }

    /** Ground heights at the four miners' huts and the four cranes (their sites round the rim, in PitMinePiece's order). */
    private static int[] rimHeights(GenerationContext ctx, int cx, int cz, int radius) {
        int[] out = new int[8];
        for (int i = 0; i < 8; i++) {
            int[] at = PitMinePiece.rimSite(i, radius);
            out[i] = top(ctx, cx + at[0], cz + at[1], Heightmap.Types.WORLD_SURFACE_WG);
        }
        return out;
    }

    private static int top(GenerationContext ctx, int x, int z, Heightmap.Types type) {
        return ctx.chunkGenerator().getFirstOccupiedHeight(x, z, type, ctx.heightAccessor(), ctx.randomState());
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.PIT_MINE.get();
    }
}
