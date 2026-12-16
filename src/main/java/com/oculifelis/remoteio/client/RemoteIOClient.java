package com.oculifelis.remoteio.client;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.Map;

/** Client-only registration: the chip screen, dynamic camouflage block model, and camouflage biome tinting. */
@EventBusSubscriber(modid = RemoteIO.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RemoteIOClient {
    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent event) {
        event.register(RemoteIORegistry.REMOTE_INTERFACE_MENU.get(), RemoteInterfaceScreen::new);
        if (com.oculifelis.remoteio.RemoteIOConfig.INTELLIGENT_WORKBENCH) {
            @SuppressWarnings("unchecked")
            net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.CraftingMenu> type =
                    (net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.CraftingMenu>) (net.minecraft.world.inventory.MenuType<?>)
                            RemoteIORegistry.INTELLIGENT_WORKBENCH_MENU.get();
            net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<net.minecraft.world.inventory.CraftingMenu, IntelligentWorkbenchScreen> screen =
                    (menu, inventory, title) -> new IntelligentWorkbenchScreen(
                            (com.oculifelis.remoteio.block.IntelligentWorkbenchMenu) menu, inventory, title);
            event.register(type, screen);
        }
    }

    @SubscribeEvent
    public static void renderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        if (com.oculifelis.remoteio.RemoteIOConfig.INTELLIGENT_WORKBENCH) {
            event.registerBlockEntityRenderer(RemoteIORegistry.INTELLIGENT_WORKBENCH_BE.get(), IntelligentWorkbenchRenderer::new);
        }
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(RemoteIORegistry.LOCATION_CHIP.get(), RemoteIO.id("bound"),
                    (stack, level, entity, seed) -> stack.has(RemoteIORegistry.BOUND_LOCATION.get()) ? 1.0F : 0.0F);
            ItemProperties.register(RemoteIORegistry.WIRELESS_TRANSMITTER.get(), RemoteIO.id("bound"),
                    (stack, level, entity, seed) -> com.oculifelis.remoteio.RemoteIOConfig.REMOTE_INVENTORY
                            && RemoteIORegistry.BOUND_PLAYER.isBound()
                            && stack.has(RemoteIORegistry.BOUND_PLAYER.get()) ? 1.0F : 0.0F);
        });
    }

    @SubscribeEvent
    public static void modifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        for (BlockState state : RemoteIORegistry.REMOTE_INTERFACE.get().getStateDefinition().getPossibleStates()) {
            ModelResourceLocation key = BlockModelShaper.stateToModelLocation(state);
            BakedModel base = models.get(key);
            if (base != null && !(base instanceof RemoteInterfaceCamoModel)) {
                models.put(key, new RemoteInterfaceCamoModel(base));
            }
        }
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block event) {
        BlockColors colors = event.getBlockColors();
        event.register((state, level, pos, tintIndex) -> {
            if (level == null || pos == null) {
                return -1;
            }
            BlockState camo = level.getModelData(pos).get(RemoteInterfaceBlockEntity.CAMO_PROPERTY);
            if (camo == null || camo.isAir() || camo.is(RemoteIORegistry.REMOTE_INTERFACE.get())) {
                return -1;
            }
            return colors.getColor(camo, level, pos, tintIndex);
        }, RemoteIORegistry.REMOTE_INTERFACE.get());
    }

    private RemoteIOClient() {
    }
}
