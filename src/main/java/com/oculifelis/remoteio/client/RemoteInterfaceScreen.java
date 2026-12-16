package com.oculifelis.remoteio.client;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Chip screen for the Remote Interface: transfer chips left, upgrade chips right, rotation and unbind controls between. */
public class RemoteInterfaceScreen extends AbstractContainerScreen<RemoteInterfaceMenu> {
    public static final ResourceLocation BACKGROUND = RemoteIO.id("textures/gui/remote_interface.png");

    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int DARK = 0xFF555555;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int TEXT = 0xFF404040;

    private Boolean hasTexture;
    private Button unbindButton;
    private Button pushButton;

    public RemoteInterfaceScreen(RemoteInterfaceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 176;
        this.inventoryLabelY = this.imageHeight - 93;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.literal("<"), b -> click(RemoteInterfaceMenu.BUTTON_ROTATE_LEFT))
                .bounds(this.leftPos + 69, this.topPos + 42, 18, 14).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> click(RemoteInterfaceMenu.BUTTON_ROTATE_RIGHT))
                .bounds(this.leftPos + 89, this.topPos + 42, 18, 14).build());
        this.unbindButton = addRenderableWidget(Button.builder(
                        Component.translatable("container.remoteio.unbind"),
                        b -> click(RemoteInterfaceMenu.BUTTON_UNBIND))
                .bounds(this.leftPos + 63, this.topPos + 62, 50, 14).build());
        this.unbindButton.active = this.menu.isBound();
        this.pushButton = addRenderableWidget(Button.builder(pushLabel(),
                        b -> click(RemoteInterfaceMenu.BUTTON_ENERGY_PUSH))
                .bounds(this.leftPos + 63, this.topPos + 78, 50, 14).build());
        this.pushButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.translatable("container.remoteio.push.tooltip")));
        updatePushButton();
    }

    private Component pushLabel() {
        return Component.translatable(this.menu.pushState() == 2
                ? "container.remoteio.push.on" : "container.remoteio.push.off");
    }

    private void updatePushButton() {
        if (this.pushButton != null) {
            int state = this.menu.pushState();
            this.pushButton.visible = state != 0;
            this.pushButton.setMessage(pushLabel());
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.unbindButton != null) {
            this.unbindButton.active = this.menu.isBound();
        }
        updatePushButton();
    }

    private void click(int id) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        graphics.drawString(this.font, Component.translatable("container.remoteio.transfer").getString(),
                RemoteInterfaceMenu.TRANSFER_X, 17, TEXT, false);
        String upgrade = Component.translatable("container.remoteio.upgrade").getString();
        graphics.drawString(this.font, upgrade, RemoteInterfaceMenu.UPGRADE_X + 54 - this.font.width(upgrade), 17, TEXT, false);
        String rotation = Component.translatable("container.remoteio.rotation", this.menu.rotation() * 90).getString();
        graphics.drawString(this.font, rotation, 88 - this.font.width(rotation) / 2, 30, TEXT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        if (textureAvailable()) {
            graphics.blit(BACKGROUND, this.leftPos, this.topPos, 0, 0,
                    this.imageWidth, this.imageHeight, 256, 256);
            return;
        }
        int x = this.leftPos;
        int y = this.topPos;
        graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, DARK);
        graphics.fill(x, y, x + this.imageWidth - 1, y + this.imageHeight - 1, LIGHT);
        graphics.fill(x + 1, y + 1, x + this.imageWidth - 1, y + this.imageHeight - 1, PANEL);
        for (int i = 0; i < RemoteInterfaceBlockEntity.CHIP_SLOTS; i++) {
            int row = (i / 3) * 18;
            int col = (i % 3) * 18;
            slotBox(graphics, x + RemoteInterfaceMenu.TRANSFER_X + col, y + RemoteInterfaceMenu.CHIP_Y + row);
            slotBox(graphics, x + RemoteInterfaceMenu.UPGRADE_X + col, y + RemoteInterfaceMenu.CHIP_Y + row);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotBox(graphics, x + 8 + col * 18, y + RemoteInterfaceMenu.INVENTORY_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotBox(graphics, x + 8 + col * 18, y + RemoteInterfaceMenu.INVENTORY_Y + 58);
        }
    }

    private boolean textureAvailable() {
        if (this.hasTexture == null) {
            this.hasTexture = this.minecraft != null
                    && this.minecraft.getResourceManager().getResource(BACKGROUND).isPresent();
        }
        return this.hasTexture;
    }

    private static void slotBox(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, DARK);
        graphics.fill(x, y, x + 17, y + 17, LIGHT);
        graphics.fill(x, y, x + 16, y + 16, SLOT);
    }
}
