package com.oculifelis.remoteio.data;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Item NBT for a stored target location and a stored camouflage block state. */
public final class StackData {
    public static final String LOCATION_KEY = "RemoteIOLocation";
    public static final String CAMO_KEY = "RemoteIOCamo";

    @Nullable
    public static BoundLocation location(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(LOCATION_KEY)) {
            return null;
        }
        return BoundLocation.CODEC.parse(NbtOps.INSTANCE, tag.get(LOCATION_KEY)).result().orElse(null);
    }

    public static void setLocation(ItemStack stack, BoundLocation location) {
        BoundLocation.CODEC.encodeStart(NbtOps.INSTANCE, location).result()
                .ifPresent(encoded -> stack.getOrCreateTag().put(LOCATION_KEY, encoded));
    }

    @Nullable
    public static BlockState camo(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(CAMO_KEY, Tag.TAG_COMPOUND)) {
            return null;
        }
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound(CAMO_KEY));
    }

    public static void setCamo(ItemStack stack, BlockState state) {
        stack.getOrCreateTag().put(CAMO_KEY, NbtUtils.writeBlockState(state));
    }

    private StackData() {
    }
}
