package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.data.ChipRules;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Remote Interface chip screen: nine transfer slots on the left, nine upgrade slots on the right,
 * rotation buttons and an unbind button in the middle.
 */
public class RemoteInterfaceMenu extends AbstractContainerMenu {
    public static final int BUTTON_ROTATE_LEFT = 0;
    public static final int BUTTON_ROTATE_RIGHT = 1;
    public static final int BUTTON_UNBIND = 2;
    public static final int BUTTON_ENERGY_PUSH = 3;

    public static final int TRANSFER_X = 8;
    public static final int UPGRADE_X = 116;
    public static final int CHIP_Y = 28;
    public static final int INVENTORY_Y = 94;

    private static final int CHIP_SLOT_COUNT = RemoteInterfaceBlockEntity.CHIP_SLOTS * 2;
    private static final int PLAYER_START = CHIP_SLOT_COUNT;
    private static final int PLAYER_END = PLAYER_START + 36;

    @Nullable
    private final RemoteInterfaceBlockEntity iface;
    private final DataSlot rotation;
    private final DataSlot bound;
    /** 0 = no Energy Transfer Chip, 1 = push off, 2 = push on. */
    private final DataSlot push;

    /** Client side: empty stand-in inventories, filled by the server's slot sync. */
    public RemoteInterfaceMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, null,
                new RemoteInterfaceBlockEntity.ChipInventory(ChipDefinition.Kind.TRANSFER, () -> { }),
                new RemoteInterfaceBlockEntity.ChipInventory(ChipDefinition.Kind.UPGRADE, () -> { }));
    }

    /** Server side: backed by the block entity's own chip inventories. */
    public RemoteInterfaceMenu(int containerId, Inventory playerInventory, RemoteInterfaceBlockEntity iface) {
        this(containerId, playerInventory, iface, iface.transferChips(), iface.upgradeChips());
    }

    private RemoteInterfaceMenu(int containerId, Inventory playerInventory, @Nullable RemoteInterfaceBlockEntity iface,
                                Container transfer, Container upgrade) {
        super(RemoteIORegistry.REMOTE_INTERFACE_MENU.get(), containerId);
        this.iface = iface;
        for (int i = 0; i < RemoteInterfaceBlockEntity.CHIP_SLOTS; i++) {
            addSlot(new ChipSlot(transfer, i, TRANSFER_X + (i % 3) * 18, CHIP_Y + (i / 3) * 18));
        }
        for (int i = 0; i < RemoteInterfaceBlockEntity.CHIP_SLOTS; i++) {
            addSlot(new ChipSlot(upgrade, i, UPGRADE_X + (i % 3) * 18, CHIP_Y + (i / 3) * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, INVENTORY_Y + 58));
        }
        this.rotation = iface != null ? new DataSlot() {
            @Override
            public int get() {
                return iface.rotation();
            }

            @Override
            public void set(int value) {
            }
        } : DataSlot.standalone();
        this.bound = iface != null ? new DataSlot() {
            @Override
            public int get() {
                return iface.isBound() ? 1 : 0;
            }

            @Override
            public void set(int value) {
            }
        } : DataSlot.standalone();
        this.push = iface != null ? new DataSlot() {
            @Override
            public int get() {
                if (iface.findChip(com.oculifelis.remoteio.data.ChipDefinition.CAP_ENERGY) == null) {
                    return 0;
                }
                return iface.energyPush() ? 2 : 1;
            }

            @Override
            public void set(int value) {
            }
        } : DataSlot.standalone();
        addDataSlot(this.rotation);
        addDataSlot(this.bound);
        addDataSlot(this.push);
    }

    public int rotation() {
        return rotation.get();
    }

    /** 0 = no Energy Transfer Chip, 1 = push off, 2 = push on. */
    public int pushState() {
        return push.get();
    }

    public boolean isBound() {
        return bound.get() != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (iface == null) {
            return id >= BUTTON_ROTATE_LEFT && id <= BUTTON_ENERGY_PUSH;
        }
        if (id == BUTTON_ROTATE_LEFT) {
            iface.rotate(-1);
            return true;
        }
        if (id == BUTTON_ROTATE_RIGHT) {
            iface.rotate(1);
            return true;
        }
        if (id == BUTTON_ENERGY_PUSH) {
            if (iface.findChip(com.oculifelis.remoteio.data.ChipDefinition.CAP_ENERGY) == null) {
                return false;
            }
            iface.setEnergyPush(!iface.energyPush());
            return true;
        }
        if (id == BUTTON_UNBIND) {
            if (iface.unbind()) {
                player.displayClientMessage(Component.translatable("chat.remoteio.target.unbound"), true);
                return true;
            }
            return false;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < CHIP_SLOT_COUNT) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            ChipDefinition def = ChipRules.of(stack);
            if (def == null) {
                return ItemStack.EMPTY;
            }
            int start = def.kind() == ChipDefinition.Kind.UPGRADE ? RemoteInterfaceBlockEntity.CHIP_SLOTS : 0;
            if (!moveItemStackTo(stack, start, start + RemoteInterfaceBlockEntity.CHIP_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        if (iface == null) {
            return true;
        }
        return !iface.isRemoved() && player.distanceToSqr(
                iface.getBlockPos().getX() + 0.5D, iface.getBlockPos().getY() + 0.5D, iface.getBlockPos().getZ() + 0.5D) <= 64.0D;
    }

    /** Slot that takes one chip of the inventory's kind. */
    private static class ChipSlot extends Slot {
        ChipSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return container.canPlaceItem(getContainerSlot(), stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
