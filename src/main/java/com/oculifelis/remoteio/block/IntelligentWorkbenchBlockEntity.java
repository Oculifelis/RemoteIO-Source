package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** Stores the 9 crafting grid slots for an Intelligent Workbench and keeps open viewers in sync. */
public class IntelligentWorkbenchBlockEntity extends BlockEntity {
    public static final int GRID_SIZE = 9;
    private final NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final Set<IntelligentWorkbenchMenu> openMenus = Collections.newSetFromMap(new WeakHashMap<>());

    public IntelligentWorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(RemoteIORegistry.INTELLIGENT_WORKBENCH_BE.get(), pos, state);
    }

    public ItemStack getGridItem(int slot) {
        return slot >= 0 && slot < GRID_SIZE ? grid.get(slot) : ItemStack.EMPTY;
    }

    public void setGridItem(int slot, ItemStack stack) {
        if (slot >= 0 && slot < GRID_SIZE) {
            grid.set(slot, stack);
            setChanged();
            sendToClients();
        }
    }

    void addViewer(IntelligentWorkbenchMenu menu) {
        openMenus.add(menu);
    }

    void removeViewer(IntelligentWorkbenchMenu menu) {
        openMenus.remove(menu);
    }

    void syncFromMenu(IntelligentWorkbenchMenu source) {
        if (isRemoved()) {
            return;
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            grid.set(i, source.getCraftSlotItem(i).copy());
        }
        setChanged();
        sendToClients();
        notifyOtherViewers(source);
    }

    private void notifyOtherViewers(@Nullable IntelligentWorkbenchMenu except) {
        if (openMenus.isEmpty()) {
            return;
        }
        for (IntelligentWorkbenchMenu viewer : List.copyOf(openMenus)) {
            if (viewer != except) {
                viewer.reloadFromBlockEntity();
            }
        }
    }

    /** Drops the stored grid; called from the block when it is removed. */
    public void dropGrid(BlockPos pos) {
        if (level != null) {
            for (int i = 0; i < GRID_SIZE; i++) {
                ItemStack stack = grid.get(i);
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack);
                    grid.set(i, ItemStack.EMPTY);
                }
            }
            notifyOtherViewers(null);
        }
    }

    /** Sends the grid to watching clients so the block top shows the stored items. */
    private void sendToClients() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    protected void loadAdditional(CompoundTag input, HolderLookup.Provider registries) {
        super.loadAdditional(input, registries);
        for (int i = 0; i < GRID_SIZE; i++) {
            grid.set(i, ItemStack.EMPTY);
        }
        Tag raw = input.get("Grid");
        if (raw == null) {
            return;
        }
        ItemStack.OPTIONAL_CODEC.listOf().parse(registries.createSerializationContext(NbtOps.INSTANCE), raw).result().ifPresent(list -> {
            for (int i = 0; i < Math.min(GRID_SIZE, list.size()); i++) {
                grid.set(i, list.get(i));
            }
        });
    }

    @Override
    protected void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        List<ItemStack> copy = new ArrayList<>(GRID_SIZE);
        for (int i = 0; i < GRID_SIZE; i++) {
            copy.add(grid.get(i));
        }
        ItemStack.OPTIONAL_CODEC.listOf().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), copy)
                .result().ifPresent(tag -> output.put("Grid", tag));
    }
}
