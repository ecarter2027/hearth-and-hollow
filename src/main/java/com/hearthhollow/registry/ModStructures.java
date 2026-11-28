package com.hearthhollow.registry;

import com.hearthhollow.HearthHollow;
import com.hearthhollow.world.CastlePiece;
import com.hearthhollow.world.CastleStructure;
import com.hearthhollow.world.HobbitHolePiece;
import com.hearthhollow.world.PitMinePiece;
import com.hearthhollow.world.FloatingIslandPiece;
import com.hearthhollow.world.FloatingIslandStructure;
import com.hearthhollow.world.PitMineStructure;
import com.hearthhollow.world.HobbitHoleStructure;
import com.hearthhollow.world.LocalGroundProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModStructures {
    private ModStructures() {}

    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, HearthHollow.MOD_ID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, HearthHollow.MOD_ID);
    public static final DeferredRegister<StructureProcessorType<?>> PROCESSORS = DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, HearthHollow.MOD_ID);

    public static final RegistryObject<StructureType<HobbitHoleStructure>> HOBBIT_HOLE = TYPES.register("hobbit_hole",
            () -> () -> HobbitHoleStructure.CODEC);
    public static final RegistryObject<StructurePieceType> HOBBIT_HOLE_PIECE = PIECES.register("hobbit_hole",
            () -> HobbitHolePiece::new);
    public static final RegistryObject<StructureType<PitMineStructure>> PIT_MINE = TYPES.register("pit_mine", () -> () -> PitMineStructure.CODEC);
    public static final RegistryObject<StructurePieceType> PIT_MINE_PIECE = PIECES.register("pit_mine", () -> PitMinePiece::new);
    public static final RegistryObject<StructureType<CastleStructure>> CASTLE = TYPES.register("castle", () -> () -> CastleStructure.CODEC);
    public static final RegistryObject<StructurePieceType> CASTLE_PIECE = PIECES.register("castle", () -> CastlePiece::new);
    public static final RegistryObject<StructureType<FloatingIslandStructure>> FLOATING_ISLAND = TYPES.register("floating_islands",
            () -> () -> FloatingIslandStructure.CODEC);
    public static final RegistryObject<StructurePieceType> FLOATING_ISLAND_PIECE = PIECES.register("floating_island", () -> FloatingIslandPiece::new);
    public static final RegistryObject<StructurePieceType> FLOATING_ISLAND_BRIDGE = PIECES.register("floating_island_bridge",
            () -> com.hearthhollow.world.FloatingIslandBridgePiece::new);
    public static final RegistryObject<StructureProcessorType<LocalGroundProcessor>> LOCAL_GROUND = PROCESSORS.register("local_ground",
            () -> () -> LocalGroundProcessor.CODEC);
}
