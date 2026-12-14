package com.oculifelis.remoteio.data;

import com.fundamentum.data.DataTable;
import com.fundamentum.data.DataTables;
import com.fundamentum.recipeview.RecipeViews;
import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/** Synced table of transfer and upgrade chips. */
public final class ChipRules {
    public static final DataTable<ChipDefinition> TABLE = DataTables
            .register(RemoteIO.id("chips"), "remoteio/chips", ChipDefinition::parse)
            .synced()
            .onLoad(t -> {
                RecipeViews.refresh();
                RemoteInterfaceBlockEntity.invalidateAllLoaded();
            });

    public static void init() {
    }

    public static Collection<ChipDefinition> all() {
        return TABLE.entries().values();
    }

    @Nullable
    public static ChipDefinition of(ItemStack stack) {
        return stack.isEmpty() ? null : of(stack.getItem());
    }

    @Nullable
    public static ChipDefinition of(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        for (ChipDefinition def : TABLE.entries().values()) {
            if (def.item().equals(id)) {
                return def;
            }
        }
        return null;
    }

    public static boolean isChip(ItemStack stack) {
        return of(stack) != null;
    }

    private ChipRules() {
    }
}
