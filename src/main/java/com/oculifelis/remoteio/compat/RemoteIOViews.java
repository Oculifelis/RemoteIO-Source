package com.oculifelis.remoteio.compat;

import com.fundamentum.recipeview.RecipeViews;
import com.fundamentum.recipeview.ViewCategory;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.BoundPlayer;
import com.oculifelis.remoteio.item.LocationChipItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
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
                () -> stacks(RemoteIORegistry.ESSENTIA_TRANSFER_CHIP),
                () -> List.of(Component.translatable("info.remoteio.essentia_transfer_chip"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.WIRELESS_TRANSMITTER, RemoteIORegistry.REMOTE_INVENTORY_ITEM),
                () -> List.of(Component.translatable("info.remoteio.remote_inventory"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.POCKET_GADGET),
                () -> List.of(Component.translatable("info.remoteio.pocket_gadget"))
        );
        RecipeViews.info(
                () -> stacks(RemoteIORegistry.SKYLIGHT_ITEM, RemoteIORegistry.WATER_RESERVOIR_ITEM, RemoteIORegistry.LAVA_HEATER_ITEM, RemoteIORegistry.INTELLIGENT_WORKBENCH_ITEM),
                () -> List.of(Component.translatable("info.remoteio.utilities"))
        );
        specialCrafting();
    }

    /** One example of a special crafting recipe: two inputs, one output, one note. */
    private record Example(String key, ItemStack first, ItemStack second, ItemStack result, String note) {
    }

    private static void specialCrafting() {
        ViewCategory<Example> category = RecipeViews.<Example>category("remoteio:special_crafting")
                .title(Component.translatable("jei.remoteio.special_crafting"))
                .icon(() -> new ItemStack(Items.CRAFTING_TABLE))
                .size(120, 44)
                .arrow(48, 4, 0)
                .catalysts(() -> List.of(new ItemStack(Items.CRAFTING_TABLE)));
        int first = category.input(4, 4);
        int second = category.input(24, 4);
        int out = category.output(90, 4);
        category.recipes(RemoteIOViews::examples)
                .key(Example::key)
                .fill((example, page) -> {
                    page.item(first, example.first()).item(second, example.second()).item(out, example.result());
                    page.text(Component.translatable(example.note()), 30);
                });
    }

    private static List<Example> examples() {
        List<Example> out = new ArrayList<>();
        if (RemoteIORegistry.LOCATION_CHIP.isBound()) {
            ItemStack bound = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
            LocationChipItem.setLocation(bound, new BoundLocation(GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), Direction.UP));
            out.add(new Example("location_chip_copy", bound, new ItemStack(RemoteIORegistry.LOCATION_CHIP.get()),
                    bound.copy(), "jei.remoteio.location_chip_copy"));
        }
        if (RemoteIORegistry.REMOTE_INVENTORY_ITEM.isBound() && RemoteIORegistry.REMOTE_INTERFACE_ITEM.isBound()
                && RemoteIORegistry.BOUND_PLAYER.isBound()) {
            BoundPlayer player = new BoundPlayer(new java.util.UUID(0L, 0L), "Steve");
            ItemStack transmitter = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
            transmitter.set(RemoteIORegistry.BOUND_PLAYER.get(), player);
            ItemStack result = new ItemStack(RemoteIORegistry.REMOTE_INVENTORY_ITEM.get());
            result.set(RemoteIORegistry.BOUND_PLAYER.get(), player);
            out.add(new Example("remote_inventory", new ItemStack(RemoteIORegistry.REMOTE_INTERFACE_ITEM.get()),
                    transmitter, result, "jei.remoteio.remote_inventory_bind"));
        }
        return out;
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
