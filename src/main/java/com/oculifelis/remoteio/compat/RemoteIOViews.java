package com.oculifelis.remoteio.compat;

import com.fundamentum.recipeview.RecipeViews;
import com.oculifelis.remoteio.RemoteIORegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.List;

/** JEI information pages registered through Fundamentum RecipeViews. */
public final class RemoteIOViews {
    public static void init() {
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.REMOTE_INTERFACE_ITEM),
                () -> List.of(Component.translatable("info.remoteio.remote_interface"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.LOCATION_CHIP),
                () -> List.of(Component.translatable("info.remoteio.location_chip"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.ITEM_TRANSFER_CHIP, RemoteIORegistry.FLUID_TRANSFER_CHIP, RemoteIORegistry.ENERGY_TRANSFER_CHIP, RemoteIORegistry.REDSTONE_TRANSFER_CHIP),
                () -> List.of(Component.translatable("info.remoteio.transfer_chips"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.REMOTE_ACCESS_UPGRADE, RemoteIORegistry.REMOTE_CAMOUFLAGE_UPGRADE, RemoteIORegistry.SIMPLE_CAMOUFLAGE_UPGRADE),
                () -> List.of(Component.translatable("info.remoteio.upgrade_chips"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.POCKET_GADGET),
                () -> List.of(Component.translatable("info.remoteio.pocket_gadget"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.SKYLIGHT_ITEM, RemoteIORegistry.WATER_RESERVOIR_ITEM, RemoteIORegistry.LAVA_HEATER_ITEM, RemoteIORegistry.INTELLIGENT_WORKBENCH_ITEM),
                () -> List.of(Component.translatable("info.remoteio.utilities"))
        );
    }

    /** Stacks of the items that are registered; a switched-off item is left out. */
    private static List<ItemStack> stacks(DeferredItem<?>... items) {
        List<ItemStack> out = new ArrayList<>();
        for (DeferredItem<?> item : items) {
            if (item.isBound()) {
                out.add(new ItemStack(item.get()));
            }
        }
        return out;
    }

    private RemoteIOViews() {
    }
}
