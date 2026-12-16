package com.oculifelis.remoteio.crafting;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.item.LocationChipItem;
import net.minecraft.core.NonNullList;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A bound Location Chip and a blank Location Chip make a second bound chip. The bound chip stays in the grid, so the
 * player ends with two chips pointing at the same place.
 */
public final class LocationChipCopyRecipe extends CustomRecipe {
    public static final LocationChipCopyRecipe INSTANCE = new LocationChipCopyRecipe(com.oculifelis.remoteio.RemoteIO.id("location_chip_copy"), CraftingBookCategory.MISC);
    public static final RecipeSerializer<LocationChipCopyRecipe> SERIALIZER = new SimpleCraftingRecipeSerializer<>(LocationChipCopyRecipe::new);

    public LocationChipCopyRecipe(net.minecraft.resources.ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    /** Index of the bound chip, or -1 when the grid is not exactly one bound and one blank Location Chip. */
    private static int boundSlot(CraftingContainer input) {
        int bound = -1;
        int blank = 0;
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (!stack.is(RemoteIORegistry.LOCATION_CHIP.get())) {
                return -1;
            }
            if (LocationChipItem.getLocation(stack) != null) {
                if (bound >= 0) {
                    return -1;
                }
                bound = slot;
            } else {
                blank++;
            }
        }
        return bound >= 0 && blank == 1 ? bound : -1;
    }

    @Override
    public boolean matches(CraftingContainer input, Level level) {
        return ingredientCount(input) == 2 && boundSlot(input) >= 0;
    }

    @Override
    public ItemStack assemble(CraftingContainer input, net.minecraft.core.RegistryAccess registries) {
        int slot = boundSlot(input);
        if (slot < 0) {
            return ItemStack.EMPTY;
        }
        @Nullable BoundLocation loc = LocationChipItem.getLocation(input.getItem(slot));
        ItemStack out = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
        LocationChipItem.setLocation(out, loc);
        return out;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
        NonNullList<ItemStack> result = NonNullList.withSize(input.getContainerSize(), ItemStack.EMPTY);
        int bound = boundSlot(input);
        for (int slot = 0; slot < result.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (slot == bound) {
                result.set(slot, stack.copyWithCount(1));
            } else if (stack.hasCraftingRemainingItem()) {
                result.set(slot, stack.getCraftingRemainingItem());
            }
        }
        return result;
    }

    private static int ingredientCount(CraftingContainer input) {
        int count = 0;
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            if (!input.getItem(slot).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
