package com.hearthhollow.registry;

import com.hearthhollow.HearthHollow;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModTabs {
    private ModTabs() {}

    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, HearthHollow.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.hearthhollow"))
            .icon(() -> new ItemStack(ModBlocks.GREEN_HOBBIT_DOOR.get()))
            // in block registration order, so the cottage doors sit right after the hobbit doors
            .displayItems((params, out) -> {
                ModBlocks.BLOCKS.getEntries().forEach(block -> out.accept(block.get()));
                // then the items that aren't blocks (mithril and its gear)
                ModItems.ITEMS.getEntries().stream().map(RegistryObject::get).filter(i -> !(i instanceof BlockItem)).forEach(out::accept);
            })
            .build());
}
