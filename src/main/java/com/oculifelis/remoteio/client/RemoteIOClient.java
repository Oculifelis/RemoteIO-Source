package com.oculifelis.remoteio.client;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.StackData;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.Map;

/** Client-only registration: the chip screen, dynamic camouflage block model, and camouflage biome tinting. */
@Mod.EventBusSubscriber(modid = RemoteIO.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class RemoteIOClient {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(RemoteIORegistry.REMOTE_INTERFACE_MENU.get(), RemoteInterfaceScreen::new);
            if (com.oculifelis.remoteio.RemoteIOConfig.INTELLIGENT_WORKBENCH) {
                @SuppressWarnings("unchecked")
                net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.CraftingMenu> type =
                        (net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.CraftingMenu>) (net.minecraft.world.inventory.MenuType<?>)
                                RemoteIORegistry.INTELLIGENT_WORKBENCH_MENU.get();
                MenuScreens.ScreenConstructor<net.minecraft.world.inventory.CraftingMenu, IntelligentWorkbenchScreen> screen =
                        (menu, inventory, title) -> new IntelligentWorkbenchScreen(
                                (com.oculifelis.remoteio.block.IntelligentWorkbenchMenu) menu, inventory, title);
                MenuScreens.register(type, screen);
            }
            ItemProperties.register(RemoteIORegistry.LOCATION_CHIP.get(), RemoteIO.id("bound"),
                    (stack, level, entity, seed) -> StackData.location(stack) != null ? 1.0F : 0.0F);
            // Binding only exists with the Remote Inventory on; with it off the transmitter keeps its plain model.
            if (com.oculifelis.remoteio.RemoteIOConfig.REMOTE_INVENTORY && RemoteIORegistry.WIRELESS_TRANSMITTER.isPresent()) {
                ItemProperties.register(RemoteIORegistry.WIRELESS_TRANSMITTER.get(), RemoteIO.id("bound"),
                        (stack, level, entity, seed) -> StackData.player(stack) != null ? 1.0F : 0.0F);
            }
        });
    }

    @SubscribeEvent
    public static void renderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        if (com.oculifelis.remoteio.RemoteIOConfig.INTELLIGENT_WORKBENCH) {
            event.registerBlockEntityRenderer(RemoteIORegistry.INTELLIGENT_WORKBENCH_BE.get(), IntelligentWorkbenchRenderer::new);
        }
    }

    @SubscribeEvent
    public static void modifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ResourceLocation, BakedModel> models = event.getModels();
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
            BlockState camo = level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface ? iface.camo() : null;
            if (camo == null || camo.isAir() || camo.is(RemoteIORegistry.REMOTE_INTERFACE.get())) {
                return -1;
            }
            return colors.getColor(camo, level, pos, tintIndex);
        }, RemoteIORegistry.REMOTE_INTERFACE.get());
    }

    private RemoteIOClient() {
    }
}
