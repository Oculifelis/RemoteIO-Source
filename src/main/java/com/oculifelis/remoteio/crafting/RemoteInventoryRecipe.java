package com.oculifelis.remoteio.crafting;

import com.mojang.serialization.MapCodec;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundPlayer;
import com.oculifelis.remoteio.item.WirelessTransmitterItem;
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
 * A Remote Interface and a bound Wireless Transmitter make a Remote Inventory bound to the transmitter's player.
 * The transmitter stays in the grid, since the player has to carry it for the Remote Inventory to work.
 */
public final class RemoteInventoryRecipe extends CustomRecipe {
    public static final RemoteInventoryRecipe INSTANCE = new RemoteInventoryRecipe();
    public static final MapCodec<RemoteInventoryRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteInventoryRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);
    public static final RecipeSerializer<RemoteInventoryRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

    private RemoteInventoryRecipe() {
    }

    /** Index of the bound transmitter, or -1 when the grid is not exactly one Remote Interface and one bound transmitter. */
    private static int transmitterSlot(CraftingInput input) {
        int transmitter = -1;
        int interfaces = 0;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(RemoteIORegistry.REMOTE_INTERFACE_ITEM.get())) {
                interfaces++;
            } else if (stack.is(RemoteIORegistry.WIRELESS_TRANSMITTER.get())
                    && WirelessTransmitterItem.getOwner(stack) != null && transmitter < 0) {
                transmitter = slot;
            } else {
                return -1;
            }
        }
        return interfaces == 1 ? transmitter : -1;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return RemoteIORegistry.REMOTE_INVENTORY_ITEM.isBound() && input.ingredientCount() == 2 && transmitterSlot(input) >= 0;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        int slot = transmitterSlot(input);
        if (slot < 0 || !RemoteIORegistry.REMOTE_INVENTORY_ITEM.isBound()) {
            return ItemStack.EMPTY;
        }
        @Nullable BoundPlayer owner = WirelessTransmitterItem.getOwner(input.getItem(slot));
        ItemStack out = new ItemStack(RemoteIORegistry.REMOTE_INVENTORY_ITEM.get());
        out.set(RemoteIORegistry.BOUND_PLAYER.get(), owner);
        return out;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> result = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        int kept = transmitterSlot(input);
        for (int slot = 0; slot < result.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            ItemStackTemplate remainder = stack.getCraftingRemainder();
            if (slot == kept) {
                result.set(slot, stack.copyWithCount(1));
            } else if (remainder != null) {
                result.set(slot, remainder.create());
            }
        }
        return result;
    }

    @Override
    public RecipeSerializer<RemoteInventoryRecipe> getSerializer() {
        return SERIALIZER;
    }
}
