package com.oculifelis.remoteio.client;

import com.oculifelis.remoteio.block.IntelligentWorkbenchMenu;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Vanilla crafting screen plus two arrows that cycle the result when several recipes match the grid. */
public class IntelligentWorkbenchScreen extends CraftingScreen {
    private static final WidgetSprites FORWARD = new WidgetSprites(
            Identifier.withDefaultNamespace("recipe_book/page_forward"),
            Identifier.withDefaultNamespace("recipe_book/page_forward_highlighted"));
    private static final WidgetSprites BACKWARD = new WidgetSprites(
            Identifier.withDefaultNamespace("recipe_book/page_backward"),
            Identifier.withDefaultNamespace("recipe_book/page_backward_highlighted"));

    private final IntelligentWorkbenchMenu workbenchMenu;
    private ImageButton previous;
    private ImageButton next;
    private int shownIndex = -1;
    private int shownCount = -1;

    public IntelligentWorkbenchScreen(IntelligentWorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.workbenchMenu = menu;
    }

    @Override
    protected void init() {
        super.init();
        this.previous = addRenderableWidget(new ImageButton(0, 0, 12, 17, BACKWARD,
                b -> click(IntelligentWorkbenchMenu.BUTTON_PREVIOUS)));
        this.next = addRenderableWidget(new ImageButton(0, 0, 12, 17, FORWARD,
                b -> click(IntelligentWorkbenchMenu.BUTTON_NEXT)));
        this.shownIndex = -1;
        updateArrows();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        updateArrows();
    }

    @Override
    protected void onRecipeBookButtonClick() {
        updateArrows();
    }

    private void updateArrows() {
        if (previous == null || next == null) {
            return;
        }
        int count = workbenchMenu.recipeCount();
        boolean show = count > 1;
        previous.visible = show;
        next.visible = show;
        previous.setPosition(leftPos + 119, topPos + 13);
        next.setPosition(leftPos + 135, topPos + 13);
        int index = workbenchMenu.recipeIndex();
        if (show && (index != shownIndex || count != shownCount)) {
            Tooltip tip = Tooltip.create(Component.translatable("container.remoteio.workbench.recipe", index + 1, count));
            previous.setTooltip(tip);
            next.setTooltip(tip);
            shownIndex = index;
            shownCount = count;
        }
    }

    private void click(int id) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
        }
    }
}
