package com.hearthhollow.world;

import com.hearthhollow.registry.ModBlocks;
import com.hearthhollow.registry.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Re-dresses a hobbit hole's hill in the ground it was dug into: the template's grass becomes the local top block
 * (sand, red sand, terracotta, podzol, snow...), its dirt and turf the local soil, and where the top isn't anything
 * green, the grass and flowers on it become dead bushes. Crops, the garden path and the house itself are untouched.
 * Built fresh for each chunk from that chunk's own surface (see HobbitHolePiece), so it never needs saving.
 */
public class LocalGroundProcessor extends StructureProcessor {
    public static final Codec<LocalGroundProcessor> CODEC = Codec.unit(() -> new LocalGroundProcessor(Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.DIRT.defaultBlockState()));

    private final BlockState top, soil;
    private final boolean green;

    public LocalGroundProcessor(BlockState top, BlockState soil) {
        this.top = top;
        this.soil = soil;
        this.green = top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.PODZOL) || top.is(Blocks.MYCELIUM) || top.is(Blocks.MOSS_BLOCK);
    }

    @Nullable
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
                                                             StructureTemplate.StructureBlockInfo original,
                                                             StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        BlockState s = current.state();
        Block b = s.getBlock();
        BlockState out = null;
        if (b == Blocks.GRASS_BLOCK) {
            out = top;
        } else if (b == Blocks.DIRT) {
            out = soil;
        } else if (b == ModBlocks.TURF.get() && !top.is(Blocks.GRASS_BLOCK)) {
            out = soil;
        } else if (!green && b instanceof BushBlock && !(b instanceof CropBlock)) {
            // nothing green grows on sand or terracotta: tufts become dead bushes, tall flowers go
            if (b instanceof DoublePlantBlock) {
                out = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF).name().equals("LOWER") && canHoldDeadBush()
                        ? Blocks.DEAD_BUSH.defaultBlockState() : Blocks.AIR.defaultBlockState();
            } else {
                out = canHoldDeadBush() ? Blocks.DEAD_BUSH.defaultBlockState() : Blocks.AIR.defaultBlockState();
            }
        }
        return out == null ? current : new StructureTemplate.StructureBlockInfo(current.pos(), out, current.nbt());
    }

    private boolean canHoldDeadBush() {
        return top.is(BlockTags.SAND) || top.is(BlockTags.TERRACOTTA) || top.is(BlockTags.DIRT);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModStructures.LOCAL_GROUND.get();
    }
}
