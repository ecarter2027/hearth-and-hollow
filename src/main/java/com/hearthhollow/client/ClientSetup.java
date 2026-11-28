package com.hearthhollow.client;

import com.hearthhollow.HearthHollow;
import com.hearthhollow.registry.ModBlockEntities;
import com.hearthhollow.registry.ModBlocks;
import com.hearthhollow.registry.ModEntities;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.level.GrassColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HearthHollow.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SEAT.get(), NoopRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HOBBIT_DOOR.get(), HobbitDoorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HEARTH.get(), HearthRenderer::new);
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MithrilArmorModel.OUTER, MithrilArmorModel::createOuter);
        event.registerLayerDefinition(MithrilArmorModel.INNER, MithrilArmorModel::createInner);
    }

    @SubscribeEvent
    public static void reloaded(EntityRenderersEvent.AddLayers event) {
        MithrilArmorModel.reset();   // the entity models were just rebuilt; bake the armour from the new ones on next use
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block event) {
        // turf's grassy top and fringe take the biome's grass colour, like a grass block
        event.register((state, level, pos, tint) -> level != null && pos != null
                ? BiomeColors.getAverageGrassColor(level, pos) : GrassColor.get(0.5, 1.0), ModBlocks.TURF.get());
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 ? GrassColor.get(0.5, 1.0) : -1, ModBlocks.TURF.get());
    }
}
