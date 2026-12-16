package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIOConfig;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundPlayer;
import com.oculifelis.remoteio.data.RemoteIORules;
import com.oculifelis.remoteio.item.WirelessTransmitterItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.CombinedInvWrapper;
import net.minecraftforge.items.wrapper.PlayerArmorInvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraftforge.items.wrapper.PlayerOffhandInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remote Inventory: bound to one player. With an Item Transfer Chip it exposes that player's main inventory, armour
 * and offhand; with an Energy Transfer Chip it charges energy items they carry. Every access checks again that the
 * player is online, alive, not a spectator, in range and carrying their bound Wireless Transmitter, so a cached
 * handler can never reach a dead, departed or changed player.
 */
public class RemoteInventoryBlockEntity extends BlockEntity {
    /** Main inventory, armour and offhand. */
    public static final int SLOTS = Inventory.INVENTORY_SIZE + 4 + 1;

    private static final Set<RemoteInventoryBlockEntity> LIVE =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** Players the GameTests stand in with; empty in normal play. */
    private static final Map<UUID, Player> TEST_PLAYERS = new ConcurrentHashMap<>();

    @Nullable
    private BoundPlayer owner;
    private ItemStack itemChip = ItemStack.EMPTY;
    private ItemStack energyChip = ItemStack.EMPTY;
    private final ItemView items = new ItemView();
    private final EnergyView energy = new EnergyView();
    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> items);
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);

    public RemoteInventoryBlockEntity(BlockPos pos, BlockState state) {
        super(RemoteIORegistry.REMOTE_INVENTORY_BE.get(), pos, state);
    }

    // ---- players --------------------------------------------------------------------------------------------

    public static void putTestPlayer(Player player) {
        TEST_PLAYERS.put(player.getUUID(), player);
    }

    public static void removeTestPlayer(UUID id) {
        TEST_PLAYERS.remove(id);
    }

    /** Refreshes every loaded Remote Inventory bound to this player (login, logout, death, respawn, dimension change). */
    public static void refreshFor(UUID id) {
        List<RemoteInventoryBlockEntity> snapshot;
        synchronized (LIVE) {
            snapshot = new ArrayList<>(LIVE);
        }
        for (RemoteInventoryBlockEntity be : snapshot) {
            if (!be.isRemoved() && be.owner != null && be.owner.id().equals(id)) {
                be.refresh();
            }
        }
    }

    @Nullable
    public BoundPlayer owner() {
        return owner;
    }

    public void setOwner(@Nullable BoundPlayer owner) {
        this.owner = owner;
        setChanged();
        refresh();
    }

    /** The bound player when every rule allows access right now, else null. */
    @Nullable
    public Player activePlayer() {
        if (owner == null || !(level instanceof ServerLevel serverLevel) || isRemoved()) {
            return null;
        }
        Player player = serverLevel.getServer().getPlayerList().getPlayer(owner.id());
        if (player == null) {
            player = TEST_PLAYERS.get(owner.id());
        }
        if (player == null || player.isRemoved() || player.isDeadOrDying() || player.isSpectator()) {
            return null;
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && sp.hasDisconnected()) {
            return null;
        }
        RemoteIORules.Rules rules = RemoteIORules.get();
        if (!player.level().dimension().equals(serverLevel.dimension())) {
            if (!rules.inventoryCrossDimension()) {
                return null;
            }
        } else if (rules.inventoryMaxRange() > 0) {
            double max = rules.inventoryMaxRange();
            if (player.position().distanceToSqr(worldPosition.getCenter()) > max * max) {
                return null;
            }
        }
        if (!carriesTransmitter(player, owner.id())) {
            return null;
        }
        return player;
    }

    private static boolean carriesTransmitter(Player player, UUID id) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (WirelessTransmitterItem.isBoundTo(inv.getItem(i), id)) {
                return true;
            }
        }
        return false;
    }

    // ---- chips ----------------------------------------------------------------------------------------------

    /** The installed chips, item chip first. */
    public List<ItemStack> chipStacks() {
        List<ItemStack> out = new ArrayList<>(2);
        if (!itemChip.isEmpty()) {
            out.add(itemChip);
        }
        if (!energyChip.isEmpty()) {
            out.add(energyChip);
        }
        return out;
    }

    /** True when the bound player is logged in, whether or not any rule blocks access. */
    public boolean ownerOnline() {
        return owner != null && level instanceof ServerLevel serverLevel
                && (serverLevel.getServer().getPlayerList().getPlayer(owner.id()) != null
                || TEST_PLAYERS.containsKey(owner.id()));
    }

    public boolean hasItemChip() {
        return !itemChip.isEmpty();
    }

    public boolean hasEnergyChip() {
        return !energyChip.isEmpty();
    }

    /** Takes one chip from the stack when it fits. Returns true when installed. */
    public boolean installChip(ItemStack stack) {
        if (stack.is(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()) && itemChip.isEmpty()) {
            itemChip = stack.copyWithCount(1);
        } else if (RemoteIOConfig.ENERGY_TRANSFER && stack.is(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get())
                && energyChip.isEmpty()) {
            energyChip = stack.copyWithCount(1);
        } else {
            return false;
        }
        setChanged();
        invalidate();
        return true;
    }

    /** Removes every chip and returns them. */
    public List<ItemStack> removeChips() {
        List<ItemStack> out = new ArrayList<>();
        if (!itemChip.isEmpty()) {
            out.add(itemChip);
        }
        if (!energyChip.isEmpty()) {
            out.add(energyChip);
        }
        itemChip = ItemStack.EMPTY;
        energyChip = ItemStack.EMPTY;
        setChanged();
        invalidate();
        return out;
    }

    // ---- capabilities ---------------------------------------------------------------------------------------

    @Nullable
    public IItemHandler getItemHandler(@Nullable Direction side) {
        return hasItemChip() ? items : null;
    }

    @Nullable
    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        return hasEnergyChip() ? energy : null;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (!isRemoved()) {
            if (cap == ForgeCapabilities.ITEM_HANDLER && hasItemChip()) {
                return itemCap.cast();
            }
            if (cap == ForgeCapabilities.ENERGY && hasEnergyChip()) {
                return energyCap.cast();
            }
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
        energyCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemCap = LazyOptional.of(() -> items);
        energyCap = LazyOptional.of(() -> energy);
    }

    /** Hands neighbours fresh handles, so cached ones re-check the chips and the player. */
    private void invalidate() {
        if (level != null && !level.isClientSide()) {
            itemCap.invalidate();
            energyCap.invalidate();
            itemCap = LazyOptional.of(() -> items);
            energyCap = LazyOptional.of(() -> energy);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    /** Updates the active look and tells neighbours to look up the handlers again. */
    public void refresh() {
        if (level == null || level.isClientSide()) {
            return;
        }
        boolean active = activePlayer() != null;
        BlockState state = getBlockState();
        if (state.hasProperty(RemoteInventoryBlock.ACTIVE) && state.getValue(RemoteInventoryBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(RemoteInventoryBlock.ACTIVE, active), 3);
        }
        invalidate();
    }

    public void serverTick() {
        if (level != null && (level.getGameTime() + worldPosition.asLong()) % 20 == 0) {
            boolean active = activePlayer() != null;
            BlockState state = getBlockState();
            if (state.getValue(RemoteInventoryBlock.ACTIVE) != active) {
                refresh();
            }
        }
    }

    // ---- handlers -------------------------------------------------------------------------------------------

    /** Player slots, looked up fresh on every call; empty and refusing whenever the player is not available. */
    private final class ItemView implements IItemHandler {
        @Nullable
        private IItemHandler live() {
            Player player = activePlayer();
            if (player == null || !hasItemChip()) {
                return null;
            }
            Inventory inv = player.getInventory();
            return new CombinedInvWrapper(new PlayerMainInvWrapper(inv), new PlayerArmorInvWrapper(inv),
                    new PlayerOffhandInvWrapper(inv));
        }

        @Override
        public int getSlots() {
            return SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            IItemHandler h = live();
            return h == null || slot >= h.getSlots() ? ItemStack.EMPTY : h.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            IItemHandler h = live();
            return h == null || slot >= h.getSlots() ? stack : h.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            IItemHandler h = live();
            if (h == null || slot >= h.getSlots() || !canTake(slot, h.getStackInSlot(slot))) {
                return ItemStack.EMPTY;
            }
            return h.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            IItemHandler h = live();
            return h == null || slot >= h.getSlots() ? 0 : h.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            IItemHandler h = live();
            return h != null && slot < h.getSlots() && h.isItemValid(slot, stack);
        }

        /** The bound transmitter and armour that cannot come off stay put. */
        private boolean canTake(int index, ItemStack stack) {
            if (stack.isEmpty() || owner == null) {
                return true;
            }
            if (WirelessTransmitterItem.isBoundTo(stack, owner.id())) {
                return false;
            }
            boolean armour = index >= Inventory.INVENTORY_SIZE && index < Inventory.INVENTORY_SIZE + 4;
            return !(armour && EnchantmentHelper.hasBindingCurse(stack));
        }
    }

    /** Charges energy items the player carries. Never draws energy out of them. */
    private final class EnergyView implements IEnergyStorage {
        private List<IEnergyStorage> targets() {
            Player player = activePlayer();
            if (player == null || !hasEnergyChip()) {
                return List.of();
            }
            List<IEnergyStorage> out = new ArrayList<>();
            Inventory inv = player.getInventory();
            for (int slot = 0; slot < inv.getContainerSize(); slot++) {
                ItemStack stack = inv.getItem(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                IEnergyStorage h = stack.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
                if (h != null) {
                    out.add(h);
                }
            }
            return out;
        }

        @Override
        public int getEnergyStored() {
            long sum = 0;
            for (IEnergyStorage h : targets()) {
                sum += h.getEnergyStored();
            }
            return (int) Math.min(Integer.MAX_VALUE, sum);
        }

        @Override
        public int getMaxEnergyStored() {
            long sum = 0;
            for (IEnergyStorage h : targets()) {
                sum += h.getMaxEnergyStored();
            }
            return (int) Math.min(Integer.MAX_VALUE, sum);
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int left = amount;
            for (IEnergyStorage h : targets()) {
                if (left <= 0) {
                    break;
                }
                if (h.canReceive()) {
                    left -= h.receiveEnergy(left, simulate);
                }
            }
            return amount - left;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }

    // ---- lifecycle and saving -------------------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            LIVE.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        LIVE.remove(this);
    }

    /** Drops the installed chips; called by the block when it is broken. */
    public void dropChips(BlockPos pos) {
        if (level != null) {
            for (ItemStack chip : removeChips()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, chip);
            }
        }
    }

    /** Takes the owner from the placed item, which keeps it in its tag. */
    public void loadFromItem(ItemStack stack) {
        BoundPlayer bound = com.oculifelis.remoteio.data.StackData.player(stack);
        if (bound != null) {
            owner = bound;
            setChanged();
            // Placed from a bound item: light up and offer the handlers now, not on the next status tick.
            refresh();
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.contains("Owner")
                ? BoundPlayer.CODEC.parse(NbtOps.INSTANCE, tag.get("Owner")).result().orElse(null) : null;
        itemChip = ItemStack.of(tag.getCompound("ItemChip"));
        energyChip = ItemStack.of(tag.getCompound("EnergyChip"));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            BoundPlayer.CODEC.encodeStart(NbtOps.INSTANCE, owner).result().ifPresent(t -> tag.put("Owner", t));
        }
        if (!itemChip.isEmpty()) {
            tag.put("ItemChip", itemChip.save(new CompoundTag()));
        }
        if (!energyChip.isEmpty()) {
            tag.put("EnergyChip", energyChip.save(new CompoundTag()));
        }
    }
}
