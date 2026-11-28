package com.hearthhollow.registry;

import com.hearthhollow.HearthHollow;
import com.hearthhollow.block.ChimneyBlock;
import com.hearthhollow.block.ChimneyBlockEntity;
import com.hearthhollow.block.CupboardBlock;
import com.hearthhollow.block.CupboardBlockEntity;
import com.hearthhollow.block.HobbitDoorBlock;
import com.hearthhollow.block.HobbitDoorBlockEntity;
import com.hearthhollow.block.HearthBlock;
import com.hearthhollow.block.HearthBlockEntity;
import com.hearthhollow.block.StoveBlock;
import com.hearthhollow.block.StoveBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    private ModBlockEntities() {}

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, HearthHollow.MOD_ID);

    public static final RegistryObject<BlockEntityType<HobbitDoorBlockEntity>> HOBBIT_DOOR = BLOCK_ENTITIES.register("hobbit_door",
            () -> BlockEntityType.Builder.of(HobbitDoorBlockEntity::new, blocksOf(HobbitDoorBlock.class)).build(null));

    public static final RegistryObject<BlockEntityType<CupboardBlockEntity>> CUPBOARD = BLOCK_ENTITIES.register("cupboard",
            () -> BlockEntityType.Builder.of(CupboardBlockEntity::new, blocksOf(CupboardBlock.class)).build(null));

    public static final RegistryObject<BlockEntityType<ChimneyBlockEntity>> CHIMNEY = BLOCK_ENTITIES.register("chimney",
            () -> BlockEntityType.Builder.of(ChimneyBlockEntity::new, blocksOf(ChimneyBlock.class)).build(null));

    public static final RegistryObject<BlockEntityType<HearthBlockEntity>> HEARTH = BLOCK_ENTITIES.register("hearth",
            () -> BlockEntityType.Builder.of(HearthBlockEntity::new, ModBlocks.BLOCKS.getEntries().stream().map(RegistryObject::get)
                    .filter(b -> b.getClass() == HearthBlock.class).toArray(Block[]::new)).build(null));

    public static final RegistryObject<BlockEntityType<StoveBlockEntity>> STOVE = BLOCK_ENTITIES.register("stove",
            () -> BlockEntityType.Builder.of(StoveBlockEntity::new, blocksOf(StoveBlock.class)).build(null));

    private static Block[] blocksOf(Class<? extends Block> type) {
        return ModBlocks.BLOCKS.getEntries().stream().map(RegistryObject::get).filter(type::isInstance).toArray(Block[]::new);
    }
}
