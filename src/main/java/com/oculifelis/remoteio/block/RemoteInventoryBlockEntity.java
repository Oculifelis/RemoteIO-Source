package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIOConfig;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundPlayer;
import com.oculifelis.remoteio.data.RemoteIORules;
import com.oculifelis.remoteio.item.WirelessTransmitterItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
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
    private final ItemResourceView items = new ItemResourceView();
    private final EnergyView energy = new EnergyView();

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
            if (player.position().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)) > max * max) {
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
    public ResourceHandler<ItemResource> getItemHandler(@Nullable Direction side) {
        return hasItemChip() ? items : null;
    }

    @Nullable
    public EnergyHandler getEnergyHandler(@Nullable Direction side) {
        return hasEnergyChip() ? energy : null;
    }

    private void invalidate() {
        if (level != null && !level.isClientSide()) {
            level.invalidateCapabilities(worldPosition);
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
    private final class ItemResourceView implements ResourceHandler<ItemResource> {
        @Nullable
        private ResourceHandler<ItemResource> live() {
            Player player = activePlayer();
            if (player == null || !hasItemChip()) {
                return null;
            }
            PlayerInventoryWrapper wrapper = PlayerInventoryWrapper.of(player);
            return new CombinedResourceHandler<>(wrapper.getMainSlots(), wrapper.getArmorSlots(),
                    wrapper.getHandSlot(InteractionHand.OFF_HAND));
        }

        @Override
        public int size() {
            return SLOTS;
        }

        @Override
        public ItemResource getResource(int index) {
            ResourceHandler<ItemResource> h = live();
            return h == null || index >= h.size() ? ItemResource.EMPTY : h.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            ResourceHandler<ItemResource> h = live();
            return h == null || index >= h.size() ? 0 : h.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            ResourceHandler<ItemResource> h = live();
            return h == null || index >= h.size() ? 0 : h.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            ResourceHandler<ItemResource> h = live();
            return h != null && index < h.size() && h.isValid(index, resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            ResourceHandler<ItemResource> h = live();
            return h == null || index >= h.size() ? 0 : h.insert(index, resource, amount, transaction);
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            ResourceHandler<ItemResource> h = live();
            if (h == null || index >= h.size() || !canTake(index, h.getResource(index))) {
                return 0;
            }
            return h.extract(index, resource, amount, transaction);
        }

        /** The bound transmitter and armour that cannot come off stay put. */
        private boolean canTake(int index, ItemResource resource) {
            if (resource.isEmpty() || owner == null) {
                return true;
            }
            ItemStack stack = resource.toStack();
            if (WirelessTransmitterItem.isBoundTo(stack, owner.id())) {
                return false;
            }
            boolean armour = index >= Inventory.INVENTORY_SIZE && index < Inventory.INVENTORY_SIZE + 4;
            return !(armour && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE));
        }
    }

    /** Charges energy items the player carries. Never draws energy out of them. */
    private final class EnergyView implements EnergyHandler {
        private List<EnergyHandler> targets() {
            Player player = activePlayer();
            if (player == null || !hasEnergyChip()) {
                return List.of();
            }
            List<EnergyHandler> out = new ArrayList<>();
            Inventory inv = player.getInventory();
            for (int slot = 0; slot < inv.getContainerSize(); slot++) {
                if (inv.getItem(slot).isEmpty()) {
                    continue;
                }
                EnergyHandler h = ItemAccess.forPlayerSlot(player, slot).getCapability(Capabilities.Energy.ITEM);
                if (h != null) {
                    out.add(h);
                }
            }
            return out;
        }

        @Override
        public long getAmountAsLong() {
            long sum = 0;
            for (EnergyHandler h : targets()) {
                sum += h.getAmountAsLong();
            }
            return sum;
        }

        @Override
        public long getCapacityAsLong() {
            long sum = 0;
            for (EnergyHandler h : targets()) {
                sum += h.getCapacityAsLong();
            }
            return sum;
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            int left = amount;
            for (EnergyHandler h : targets()) {
                if (left <= 0) {
                    break;
                }
                left -= h.insert(left, transaction);
            }
            return amount - left;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            return 0;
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

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null) {
            for (ItemStack chip : removeChips()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, chip);
            }
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        BoundPlayer bound = components.get(RemoteIORegistry.BOUND_PLAYER.get());
        if (bound != null) {
            owner = bound;
            // Placed from a bound item: light up and offer the handlers now, not on the next status tick.
            refresh();
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (owner != null) {
            components.set(RemoteIORegistry.BOUND_PLAYER.get(), owner);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(ValueOutput output) {
        output.discard("Owner");
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        owner = input.read("Owner", BoundPlayer.CODEC).orElse(null);
        itemChip = input.read("ItemChip", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
        energyChip = input.read("EnergyChip", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (owner != null) {
            output.store("Owner", BoundPlayer.CODEC, owner);
        }
        if (!itemChip.isEmpty()) {
            output.store("ItemChip", ItemStack.OPTIONAL_CODEC, itemChip);
        }
        if (!energyChip.isEmpty()) {
            output.store("EnergyChip", ItemStack.OPTIONAL_CODEC, energyChip);
        }
    }
}
