package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Vanilla CraftingMenu subclass backed by IntelligentWorkbenchBlockEntity's persistent 3x3 grid. */
public class IntelligentWorkbenchMenu extends CraftingMenu {
    private final ContainerLevelAccess workbenchAccess;
    private final IntelligentWorkbenchBlockEntity workbench;
    private final CraftingContainer craftSlots;
    private boolean loading;

    public IntelligentWorkbenchMenu(int containerId, Inventory inventory, ContainerLevelAccess access,
                                    IntelligentWorkbenchBlockEntity workbench) {
        super(containerId, inventory, access);
        // Slot 1 is the first crafting grid slot; its container is the menu's private crafting grid.
        this.craftSlots = (CraftingContainer) this.getSlot(1).container;
        this.workbenchAccess = access;
        this.workbench = workbench;
        reloadFromBlockEntity();
        workbench.addViewer(this);
    }

    ItemStack getCraftSlotItem(int slot) {
        return this.craftSlots.getItem(slot);
    }

    void reloadFromBlockEntity() {
        this.loading = true;
        try {
            for (int i = 0; i < IntelligentWorkbenchBlockEntity.GRID_SIZE; i++) {
                this.craftSlots.setItem(i, workbench.getGridItem(i).copy());
            }
        } finally {
            this.loading = false;
        }
        super.slotsChanged(this.craftSlots);
    }

    @Override
    public void slotsChanged(Container container) {
        if (!loading && this.craftSlots != null && container == this.craftSlots) {
            workbench.syncFromMenu(this);
        }
        super.slotsChanged(container);
    }

    @Override
    public void finishPlacingRecipe(RecipeHolder<CraftingRecipe> recipe) {
        super.finishPlacingRecipe(recipe);
        if (!loading) {
            workbench.syncFromMenu(this);
        }
    }

    @Override
    public void removed(Player player) {
        workbench.removeViewer(this);
        if (!workbench.isRemoved()) {
            workbench.syncFromMenu(this);
        }
        // Clear transient grid with loading=true so setItem() does not wipe the saved block entity grid,
        // and so super.removed() does not return persisted items to the player.
        this.loading = true;
        try {
            for (int i = 0; i < IntelligentWorkbenchBlockEntity.GRID_SIZE; i++) {
                this.craftSlots.setItem(i, ItemStack.EMPTY);
            }
        } finally {
            this.loading = false;
        }
        super.removed(player);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.workbenchAccess, player, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
    }
}
