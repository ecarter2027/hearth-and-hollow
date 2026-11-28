package com.hearthhollow.world;

import com.hearthhollow.registry.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Arrays;
import java.util.Optional;

/**
 * A great stone castle in a moat (see CastlePiece): it wants fairly level, dry ground, and takes the middle of what it
 * finds as its courtyard's level; the land is levelled under it and blended back out to the country around.
 */
public class CastleStructure extends Structure {
    public static final Codec<CastleStructure> CODEC = simpleCodec(CastleStructure::new);

    public CastleStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        WorldgenRandom random = ctx.random();
        ChunkPos chunk = ctx.chunkPos();
        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();
        int reach = CastlePiece.H + 12;   // the outer curtain and its moat
        int[] h = new int[25];
        int n = 0;
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                int x = cx + i * reach / 2, z = cz + j * reach / 2;
                int surface = top(ctx, x, z, Heightmap.Types.WORLD_SURFACE_WG);
                if (top(ctx, x, z, Heightmap.Types.OCEAN_FLOOR_WG) < surface) return Optional.empty();
                h[n++] = surface;
            }
        }
        Arrays.sort(h);
        if (h[22] - h[2] > 20) return Optional.empty();   // too broken for a castle
        int base = h[12];
        Rotation rot = Rotation.getRandom(random);
        long seed = random.nextLong();
        CastlePiece castle = new CastlePiece(new BlockPos(cx, base, cz), CastlePiece.H, rot, seed);
        return Optional.of(new GenerationStub(new BlockPos(cx, base, cz), builder -> builder.addPiece(castle)));
    }

    private static int top(GenerationContext ctx, int x, int z, Heightmap.Types type) {
        return ctx.chunkGenerator().getFirstOccupiedHeight(x, z, type, ctx.heightAccessor(), ctx.randomState());
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.CASTLE.get();
    }
}
