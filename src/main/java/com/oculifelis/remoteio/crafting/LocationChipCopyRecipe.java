package com.oculifelis.remoteio.crafting;

import com.mojang.serialization.MapCodec;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.item.LocationChipItem;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A bound Location Chip and a blank Location Chip make a second bound chip. The bound chip stays in the grid, so the
 * player ends with two chips pointing at the same place.
 */
public final class LocationChipCopyRecipe extends CustomRecipe {
    public static final LocationChipCopyRecipe INSTANCE = new LocationChipCopyRecipe();
    public static final MapCodec<LocationChipCopyRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, LocationChipCopyRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);
    public static final RecipeSerializer<LocationChipCopyRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

    private LocationChipCopyRecipe() {
    }

    /** Index of the bound chip, or -1 when the grid is not exactly one bound and one blank Location Chip. */
    private static int boundSlot(CraftingInput input) {
        int bound = -1;
        int blank = 0;
        for (int slot = 0; slot < input.size(); slot++) {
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
    public boolean matches(CraftingInput input, Level level) {
        return input.ingredientCount() == 2 && boundSlot(input) >= 0;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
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
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> result = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        int bound = boundSlot(input);
        for (int slot = 0; slot < result.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            ItemStackTemplate remainder = stack.getCraftingRemainder();
            if (slot == bound) {
                result.set(slot, stack.copyWithCount(1));
            } else if (remainder != null) {
                result.set(slot, remainder.create());
            }
        }
        return result;
    }

    @Override
    public RecipeSerializer<LocationChipCopyRecipe> getSerializer() {
        return SERIALIZER;
    }
}
