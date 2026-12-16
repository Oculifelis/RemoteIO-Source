package com.oculifelis.remoteio.client;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.List;

/** Client-only registration: the chip screen, dynamic camouflage block model, and camouflage biome tinting. */
@EventBusSubscriber(modid = RemoteIO.MOD_ID, value = Dist.CLIENT)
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
    public static void blockStateModels(RegisterBlockStateModels event) {
        event.registerModel(RemoteIO.id("camo"), RemoteInterfaceCamoModel.Unbaked.CODEC);
    }

    @SubscribeEvent
    public static void blockTintSources(RegisterColorHandlersEvent.BlockTintSources event) {
        BlockColors colors = event.getBlockColors();
        event.register(List.of(camoTint(colors, 0), camoTint(colors, 1)), RemoteIORegistry.REMOTE_INTERFACE.get());
    }

    private static BlockTintSource camoTint(BlockColors colors, int layer) {
        return new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return -1;
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                BlockState camo = level.getModelData(pos).get(RemoteInterfaceBlockEntity.CAMO_PROPERTY);
                if (camo == null || camo.isAir() || camo.is(RemoteIORegistry.REMOTE_INTERFACE.get())) {
                    return -1;
                }
                List<BlockTintSource> sources = colors.getTintSources(camo);
                return layer < sources.size() ? sources.get(layer).colorInWorld(camo, level, pos) : -1;
            }
        };
    }

    private RemoteIOClient() {
    }
}
