package com.hearthhollow.registry;

import com.hearthhollow.HearthHollow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Wooden things burn: a firewood stack is nine logs' worth of fuel, and any of the wooden furniture burns like a log
 * (in furnaces, the iron stove, anything that takes furnace fuel).
 */
@Mod.EventBusSubscriber(modid = HearthHollow.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FurnitureFuel {
    private FurnitureFuel() {}

    @SubscribeEvent
    public static void burnTime(FurnaceFuelBurnTimeEvent event) {
        ItemStack stack = event.getItemStack();
        if (event.getBurnTime() > 0 || !(stack.getItem() instanceof BlockItem item)) return;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || !HearthHollow.MOD_ID.equals(id.getNamespace())) return;
        if (item.getBlock() == ModBlocks.FIREWOOD_STACK.get()) {
            event.setBurnTime(2700);
            return;
        }
        BlockState state = item.getBlock().defaultBlockState();
        if (state.ignitedByLava() && state.getSoundType() == SoundType.WOOD) event.setBurnTime(300);
    }
}
