package com.hearthhollow;

import com.hearthhollow.item.Mithril;
import com.hearthhollow.registry.ModBlockEntities;
import com.hearthhollow.registry.ModBlocks;
import com.hearthhollow.registry.ModEntities;
import com.hearthhollow.registry.ModItems;
import com.hearthhollow.registry.ModStructures;
import com.hearthhollow.registry.ModTabs;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(HearthHollow.MOD_ID)
public class HearthHollow {
    public static final String MOD_ID = "hearthhollow";

    public HearthHollow() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(bus);
        ModItems.ITEMS.register(bus);
        ModBlockEntities.BLOCK_ENTITIES.register(bus);
        ModEntities.ENTITIES.register(bus);
        ModTabs.TABS.register(bus);
        ModStructures.TYPES.register(bus);
        ModStructures.PIECES.register(bus);
        ModStructures.PROCESSORS.register(bus);
        Mithril.init();
        // the mithril sword's moveset, only when Epic Fight is installed (it is never required)
        if (ModList.get().isLoaded("epicfight")) {
            com.hearthhollow.compat.epicfight.MithrilMoveset.register(bus);
        }
    }
}
