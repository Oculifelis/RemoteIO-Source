package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Vanilla CraftingMenu subclass backed by IntelligentWorkbenchBlockEntity's persistent 3x3 grid.
 * When more than one recipe matches the grid, the screen's arrows cycle which result is offered.
 */
public class IntelligentWorkbenchMenu extends CraftingMenu {
    public static final int BUTTON_PREVIOUS = 0;
    public static final int BUTTON_NEXT = 1;
    /** Extra recipes GameTests add to check cycling; always empty in play. */
    public static final List<RecipeHolder<CraftingRecipe>> TEST_RECIPES = new java.util.concurrent.CopyOnWriteArrayList<>();

    private final ContainerLevelAccess workbenchAccess;
    private final @Nullable IntelligentWorkbenchBlockEntity workbench;
    private final Player owner;
    private final CraftingContainer craftSlots;
    private final ResultContainer resultSlots;
    private final DataSlot recipeCount = DataSlot.standalone();
    private final DataSlot recipeIndex = DataSlot.standalone();
    private List<RecipeHolder<CraftingRecipe>> matches = List.of();
    private @Nullable ResourceLocation selected;
    private boolean loading;
    private boolean placing;
    /** True while a craft takes items from the grid, so each removal neither syncs nor re-matches recipes. */
    private boolean consuming;

    /** Client-side constructor used by the menu type. */
    public IntelligentWorkbenchMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, ContainerLevelAccess.NULL, null);
    }

    public IntelligentWorkbenchMenu(int containerId, Inventory inventory, ContainerLevelAccess access,
                                    @Nullable IntelligentWorkbenchBlockEntity workbench) {
        super(containerId, inventory, access);
        this.workbenchAccess = access;
        this.workbench = workbench;
        this.owner = inventory.player;
        // Slot 0 is the result, slot 1 the first grid slot; CraftingMenu keeps both containers private.
        this.resultSlots = (ResultContainer) this.getSlot(0).container;
        this.craftSlots = (CraftingContainer) this.getSlot(1).container;
        Slot vanillaResult = this.slots.get(0);
        CyclingResultSlot result = new CyclingResultSlot(owner, this.craftSlots, vanillaResult.x, vanillaResult.y);
        result.index = 0;
        this.slots.set(0, result);
        addDataSlot(recipeCount);
        addDataSlot(recipeIndex);
        if (workbench != null) {
            reloadFromBlockEntity();
            workbench.addViewer(this);
        }
    }

    @Override
    public MenuType<?> getType() {
        return RemoteIORegistry.INTELLIGENT_WORKBENCH_MENU.get();
    }

    ItemStack getCraftSlotItem(int slot) {
        return this.craftSlots.getItem(slot);
    }

    /** Number of recipes that match the grid (synced to the client). */
    public int recipeCount() {
        return recipeCount.get();
    }

    /** Index of the offered recipe among the matches (synced to the client). */
    public int recipeIndex() {
        return recipeIndex.get();
    }

    /** Key of the recipe whose result is offered, or null when nothing matches. */
    public @Nullable ResourceLocation selectedRecipe() {
        return selected;
    }

    void reloadFromBlockEntity() {
        if (workbench == null) {
            return;
        }
        this.loading = true;
        try {
            for (int i = 0; i < IntelligentWorkbenchBlockEntity.GRID_SIZE; i++) {
                this.craftSlots.setItem(i, workbench.getGridItem(i).copy());
            }
            // Still loading: refresh this menu's result without writing back, which would ping-pong between viewers.
            slotsChanged(this.craftSlots);
        } finally {
            this.loading = false;
        }
    }

    @Override
    public void slotsChanged(Container container) {
        if (consuming) {
            return;
        }
        if (!loading && workbench != null && container == this.craftSlots) {
            workbench.syncFromMenu(this);
        }
        if (container == this.craftSlots && !placing) {
            this.workbenchAccess.execute((level, pos) -> {
                if (level instanceof ServerLevel serverLevel) {
                    refreshResult(serverLevel, null);
                }
            });
        }
    }

    @Override
    public void beginPlacingRecipe() {
        this.placing = true;
        super.beginPlacingRecipe();
    }

    @Override
    public void finishPlacingRecipe(RecipeHolder<CraftingRecipe> recipe) {
        this.placing = false;
        this.workbenchAccess.execute((level, pos) -> {
            if (level instanceof ServerLevel serverLevel) {
                refreshResult(serverLevel, recipe.id());
            }
        });
        if (!loading && workbench != null) {
            workbench.syncFromMenu(this);
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != BUTTON_PREVIOUS && id != BUTTON_NEXT) {
            return false;
        }
        if (matches.size() < 2) {
            return false;
        }
        int index = Math.max(0, indexOf(selected));
        index = Math.floorMod(index + (id == BUTTON_NEXT ? 1 : -1), matches.size());
        selected = matches.get(index).id();
        if (player.level() instanceof ServerLevel serverLevel) {
            refreshResult(serverLevel, selected);
        }
        return true;
    }

    /** Recomputes the matching recipes and the offered result, keeping the chosen recipe when it still matches. */
    private void refreshResult(ServerLevel level, @Nullable ResourceLocation prefer) {
        CraftingInput input = this.craftSlots.asCraftInput();
        matches = matchingRecipes(level, input);
        ItemStack result = ItemStack.EMPTY;
        int index = indexOf(prefer);
        if (index < 0) {
            index = indexOf(selected);
        }
        if (index < 0) {
            index = 0;
        }
        selected = null;
        if (!matches.isEmpty()) {
            RecipeHolder<CraftingRecipe> holder = matches.get(index);
            selected = holder.id();
            if (!(owner instanceof ServerPlayer serverPlayer) || this.resultSlots.setRecipeUsed(level, serverPlayer, holder)) {
                ItemStack assembled = holder.value().assemble(input, level.registryAccess());
                if (assembled.isItemEnabled(level.enabledFeatures())) {
                    result = assembled;
                }
            }
        }
        recipeCount.set(matches.size());
        recipeIndex.set(matches.isEmpty() ? 0 : index);
        this.resultSlots.setItem(0, result);
        setRemoteSlot(0, result);
        if (owner instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(this.containerId, incrementStateId(), 0, result));
        }
    }

    /** Every crafting recipe matching the grid; the one vanilla would pick comes first, the rest by id. */
    static List<RecipeHolder<CraftingRecipe>> matchingRecipes(ServerLevel level, CraftingInput input) {
        if (input.isEmpty()) {
            return List.of();
        }
        var manager = level.getServer().getRecipeManager();
        java.util.ArrayList<RecipeHolder<CraftingRecipe>> found = new java.util.ArrayList<>();
        manager.getRecipeFor(RecipeType.CRAFTING, input, level).ifPresent(found::add);
        for (RecipeHolder<CraftingRecipe> holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if ((found.isEmpty() || !found.getFirst().id().equals(holder.id()))
                    && holder.value().matches(input, level)) {
                found.add(holder);
            }
        }
        for (RecipeHolder<CraftingRecipe> holder : TEST_RECIPES) {
            if (holder.value().matches(input, level)) {
                found.add(holder);
            }
        }
        return List.copyOf(found);
    }

    private int indexOf(@Nullable ResourceLocation key) {
        if (key == null) {
            return -1;
        }
        for (int i = 0; i < matches.size(); i++) {
            if (matches.get(i).id().equals(key)) {
                return i;
            }
        }
        return -1;
    }

    /** Remaining items for the offered recipe, so containers and tools come back the way that recipe says. */
    private NonNullList<ItemStack> remainingFor(CraftingInput input) {
        for (RecipeHolder<CraftingRecipe> holder : matches) {
            if (holder.id().equals(selected) && holder.value().matches(input, owner.level())) {
                return holder.value().getRemainingItems(input);
            }
        }
        if (owner.level() instanceof ServerLevel serverLevel) {
            return serverLevel.getRecipeManager().getRemainingItemsFor(RecipeType.CRAFTING, input, serverLevel);
        }
        NonNullList<ItemStack> out = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < out.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.hasCraftingRemainingItem()) {
                out.set(i, stack.getCraftingRemainingItem());
            }
        }
        return out;
    }

    @Override
    public void removed(Player player) {
        if (workbench != null) {
            workbench.removeViewer(this);
            if (!workbench.isRemoved()) {
                workbench.syncFromMenu(this);
            }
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
        return workbench == null || stillValid(this.workbenchAccess, player, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
    }

    /** Result slot that hands back the remaining items of the offered recipe rather than the first match. */
    private final class CyclingResultSlot extends ResultSlot {
        private final CraftingContainer grid;
        private final Player crafter;

        CyclingResultSlot(Player player, CraftingContainer grid, int x, int y) {
            super(player, grid, IntelligentWorkbenchMenu.this.resultSlots, 0, x, y);
            this.grid = grid;
            this.crafter = player;
        }

        @Override
        public void onTake(Player player, ItemStack carried) {
            checkTakeAchievements(carried);
            CraftingInput.Positioned positioned = grid.asPositionedCraftInput();
            CraftingInput input = positioned.input();
            int left = positioned.left();
            int top = positioned.top();
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(player);
            NonNullList<ItemStack> remaining = remainingFor(input);
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
            consuming = true;
            try {
                for (int y = 0; y < input.height(); y++) {
                    for (int x = 0; x < input.width(); x++) {
                        int slot = x + left + (y + top) * grid.getWidth();
                        ItemStack stack = grid.getItem(slot);
                        ItemStack replacement = remaining.get(x + y * input.width());
                        if (!stack.isEmpty()) {
                            grid.removeItem(slot, 1);
                            stack = grid.getItem(slot);
                        }
                        if (!replacement.isEmpty()) {
                            if (stack.isEmpty()) {
                                grid.setItem(slot, replacement);
                            } else if (ItemStack.isSameItemSameComponents(stack, replacement)) {
                                replacement.grow(stack.getCount());
                                grid.setItem(slot, replacement);
                            } else if (!crafter.getInventory().add(replacement)) {
                                crafter.drop(replacement, false);
                            }
                        }
                    }
                }
            } finally {
                consuming = false;
            }
            // One sync and one recipe check for the whole craft, keeping the chosen recipe when it still matches.
            slotsChanged(grid);
        }
    }
}
