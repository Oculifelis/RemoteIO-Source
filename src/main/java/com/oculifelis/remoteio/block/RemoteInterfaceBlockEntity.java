package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteIOTags;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.data.ChipRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import com.oculifelis.remoteio.data.StackData;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import com.mojang.serialization.Codec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiFunction;

/**
 * Holds the bound target, two nine-slot chip inventories (transfer and upgrade), the side rotation and the
 * camouflage state. Forwards Forge capabilities and redstone signals to the target with loop, deny-tag and
 * unloaded-chunk guards, and watches the target every tick so neighbours hear about changes.
 */
public class RemoteInterfaceBlockEntity extends BlockEntity {
    public enum BindResult { BOUND, LOOP, DENIED }
    public enum InstallResult { INSTALLED, FULL, INVALID }

    /** What the interface can see of its target: nothing bound, a usable block, nothing there or unloaded, or refused. */
    public enum Status implements net.minecraft.util.StringRepresentable {
        UNBOUND, BOUND, MISSING, REFUSED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final int CHIP_SLOTS = 9;
    /** Client chunk-mesh model property carrying the active camouflage block state. */
    public static final ModelProperty<BlockState> CAMO_PROPERTY = new ModelProperty<>();

    private static final ThreadLocal<Set<GlobalPos>> ACTIVE_LOOKUPS = ThreadLocal.withInitial(HashSet::new);
    private static final Set<RemoteInterfaceBlockEntity> LIVE_INTERFACES =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** Interfaces loaded on the client, read by the link viewer. Touched only on the client thread. */
    private static final Set<RemoteInterfaceBlockEntity> CLIENT_INTERFACES =
            Collections.newSetFromMap(new WeakHashMap<>());

    /** Loaded client-side interfaces, for the link viewer. */
    public static List<RemoteInterfaceBlockEntity> clientInterfaces() {
        return new ArrayList<>(CLIENT_INTERFACES);
    }

    @Nullable
    private BoundLocation target;
    private final ChipInventory transferChips = new ChipInventory(ChipDefinition.Kind.TRANSFER, this::onChipsChanged);
    private final ChipInventory upgradeChips = new ChipInventory(ChipDefinition.Kind.UPGRADE, this::onChipsChanged);
    private int rotation;
    private boolean energyPush;
    /** Camouflage shown on the client; computed on the server and synced. */
    @Nullable
    private BlockState camo;
    /** Last seen target state (server only), used to notify neighbours when the target changes. */
    @Nullable
    private BlockState trackedState;
    private int trackedAnalog = -1;
    private boolean tickInitialized;
    private boolean loading;

    private record CapKey(Capability<?> cap, @Nullable Direction side) {
    }

    private record CachedCap(LazyOptional<?> source, LazyOptional<?> proxy) {
    }

    /** Proxy handles given out to neighbours, each tied to the target handle it wraps. */
    private final Map<CapKey, CachedCap> proxyCaps = new HashMap<>();

    /** Item handle made for a target block with a container but no block entity (a composter), and the state it saw. */
    private record WorldlyCap(BlockState state, LazyOptional<IItemHandler> handle) {
    }

    /** Item handles given out for a worldly-container target, by queried side; invalidated like the proxy handles. */
    private final Map<Direction, WorldlyCap> worldlyCaps = new HashMap<>();

    public RemoteInterfaceBlockEntity(BlockPos pos, BlockState state) {
        super(RemoteIORegistry.REMOTE_INTERFACE_BE.get(), pos, state);
    }

    /** Called on datapack reload so rule or chip range changes take effect immediately on loaded interfaces. */
    public static void invalidateAllLoaded() {
        List<RemoteInterfaceBlockEntity> snapshot;
        synchronized (LIVE_INTERFACES) {
            snapshot = new ArrayList<>(LIVE_INTERFACES);
        }
        for (RemoteInterfaceBlockEntity iface : snapshot) {
            if (!iface.isRemoved() && iface.level instanceof ServerLevel serverLevel
                    && serverLevel.isLoaded(iface.worldPosition)) {
                iface.markUpdated();
            }
        }
    }

    /** Nine-slot chip inventory that accepts one chip per slot of a single kind. */
    public static class ChipInventory extends SimpleContainer {
        private final ChipDefinition.Kind kind;
        private final Runnable onChange;

        public ChipInventory(ChipDefinition.Kind kind, Runnable onChange) {
            super(CHIP_SLOTS);
            this.kind = kind;
            this.onChange = onChange;
        }

        public ChipDefinition.Kind kind() {
            return kind;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            onChange.run();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            ChipDefinition def = ChipRules.of(stack);
            return def != null && def.kind() == kind;
        }
    }

    @Nullable
    public BoundLocation target() {
        return target;
    }

    public boolean isBound() {
        return target != null;
    }

    public ChipInventory transferChips() {
        return transferChips;
    }

    public ChipInventory upgradeChips() {
        return upgradeChips;
    }

    /** Whether the Energy Transfer Chip pushes FE from the target into blocks next to the interface. */
    public boolean energyPush() {
        return energyPush;
    }

    public void setEnergyPush(boolean on) {
        if (energyPush != on) {
            energyPush = on;
            setChanged();
        }
    }

    public int rotation() {
        return rotation;
    }

    public void setRotation(int rotation) {
        this.rotation = Math.floorMod(rotation, 4);
        markUpdated();
    }

    public void rotate(int steps) {
        setRotation(rotation + steps);
    }

    /**
     * Maps a queried horizontal face on this interface back to the corresponding face on the target block
     * for the current clockwise quarter-turn {@link #rotation}. Turning +90° clockwise moves a North output to East.
     */
    public Direction adjustSide(Direction side) {
        if (side.getAxis().isVertical()) {
            return side;
        }
        Direction out = side;
        for (int i = 0; i < rotation; i++) {
            out = out.getCounterClockWise();
        }
        return out;
    }

    public List<ItemStack> chips() {
        List<ItemStack> list = new ArrayList<>();
        for (ChipInventory inv : List.of(transferChips, upgradeChips)) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (!inv.getItem(i).isEmpty()) {
                    list.add(inv.getItem(i));
                }
            }
        }
        return list;
    }

    public int chipCount() {
        return chips().size();
    }

    public boolean hasRedstoneChip() {
        return findChip(ChipDefinition.CAP_REDSTONE) != null;
    }

    @Nullable
    public BlockState camo() {
        return camo;
    }

    @Override
    public ModelData getModelData() {
        return camo != null ? ModelData.builder().with(CAMO_PROPERTY, camo).build() : ModelData.EMPTY;
    }

    public BindResult bind(BoundLocation location) {
        if (level != null && location.dimension().equals(level.dimension()) && location.pos().equals(worldPosition)) {
            return BindResult.LOOP;
        }
        if (level instanceof ServerLevel serverLevel) {
            ServerLevel targetLevel = serverLevel.getServer().getLevel(location.dimension());
            if (targetLevel != null && targetLevel.isLoaded(location.pos())) {
                BlockState state = targetLevel.getBlockState(location.pos());
                if (state.is(RemoteIOTags.REMOTE_INTERFACES)) {
                    return BindResult.LOOP;
                }
                if (state.is(RemoteIOTags.PROXY_DENIED)) {
                    return BindResult.DENIED;
                }
            }
        }
        this.target = location;
        this.trackedState = null;
        this.trackedAnalog = -1;
        this.tickInitialized = false;
        syncStatus(computeStatus());
        markUpdated();
        return BindResult.BOUND;
    }

    /** Clears the bound target and resets the interface back to unbound. */
    public boolean unbind() {
        if (target == null) {
            return false;
        }
        this.target = null;
        this.trackedState = null;
        this.trackedAnalog = -1;
        this.tickInitialized = false;
        syncStatus(Status.UNBOUND);
        markUpdated();
        return true;
    }

    /** What {@link #installChip} would do with this stack, without changing anything. */
    public InstallResult canInstallChip(ItemStack stack) {
        ChipDefinition def = ChipRules.of(stack);
        if (def == null) {
            return InstallResult.INVALID;
        }
        ChipInventory inv = def.kind() == ChipDefinition.Kind.UPGRADE ? upgradeChips : transferChips;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).isEmpty()) {
                return InstallResult.INSTALLED;
            }
        }
        return InstallResult.FULL;
    }

    /** Puts one chip into the first free slot of the matching inventory. Duplicates are allowed, as in the original. */
    public InstallResult installChip(ItemStack stack) {
        ChipDefinition def = ChipRules.of(stack);
        if (def == null) {
            return InstallResult.INVALID;
        }
        ChipInventory inv = def.kind() == ChipDefinition.Kind.UPGRADE ? upgradeChips : transferChips;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, stack.copyWithCount(1));
                return InstallResult.INSTALLED;
            }
        }
        return InstallResult.FULL;
    }

    public boolean removeChipByCapability(String capability) {
        for (ChipInventory inv : List.of(transferChips, upgradeChips)) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ChipDefinition def = ChipRules.of(inv.getItem(i));
                if (def != null && def.capability().equals(capability)) {
                    inv.setItem(i, ItemStack.EMPTY);
                    return true;
                }
            }
        }
        return false;
    }

    @Nullable
    public ChipDefinition findChip(String capability) {
        ItemStack stack = findChipStack(capability);
        return stack.isEmpty() ? null : ChipRules.of(stack);
    }

    public ItemStack findChipStack(String capability) {
        for (ChipInventory inv : List.of(transferChips, upgradeChips)) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                ChipDefinition def = ChipRules.of(stack);
                if (def != null && def.kind() == inv.kind() && def.capability().equals(capability)) {
                    return stack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    public IItemHandler getProxiedItemHandler(@Nullable Direction side) {
        return getCapability(ForgeCapabilities.ITEM_HANDLER, side).resolve().orElse(null);
    }

    @Nullable
    public IFluidHandler getProxiedFluidHandler(@Nullable Direction side) {
        return getCapability(ForgeCapabilities.FLUID_HANDLER, side).resolve().orElse(null);
    }

    @Nullable
    public IEnergyStorage getProxiedEnergyHandler(@Nullable Direction side) {
        return getCapability(ForgeCapabilities.ENERGY, side).resolve().orElse(null);
    }

    @Nullable
    private static String chipKeyFor(Capability<?> cap) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return ChipDefinition.CAP_ITEM;
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return ChipDefinition.CAP_FLUID;
        }
        if (cap == ForgeCapabilities.ENERGY) {
            return ChipDefinition.CAP_ENERGY;
        }
        return null;
    }

    /**
     * Forwards item, fluid and energy handlers from the bound target. The chip, range, deny-tag and loaded checks run
     * on every query; the handle given out is reused while the target keeps the same handle and is invalidated when
     * the target handle goes away or this interface changes.
     */
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        String chipKey = chipKeyFor(cap);
        if (chipKey == null || isRemoved()) {
            return super.getCapability(cap, side);
        }
        Object[] uncached = new Object[2];
        LazyOptional<T> source = proxyCapability(chipKey, side, false, (targetLevel, dir) -> {
            BlockEntity be = targetLevel.getBlockEntity(target.pos());
            if (be != null) {
                LazyOptional<T> found = be.getCapability(cap, dir);
                return found.isPresent() ? found : null;
            }
            if (cap == ForgeCapabilities.ITEM_HANDLER) {
                BlockState state = targetLevel.getBlockState(target.pos());
                if (state.getBlock() instanceof WorldlyContainerHolder holder) {
                    uncached[0] = new SidedInvWrapper(holder.getContainer(state, targetLevel, target.pos()), dir);
                    uncached[1] = state;
                }
            }
            return null;
        });
        CapKey key = new CapKey(cap, side);
        if (uncached[0] != null) {
            return worldlyHandle(side, (IItemHandler) uncached[0], (BlockState) uncached[1]).cast();
        }
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            WorldlyCap stale = worldlyCaps.remove(side);
            if (stale != null) {
                stale.handle().invalidate();
            }
        }
        CachedCap cached = proxyCaps.get(key);
        if (source == null) {
            if (cached != null) {
                proxyCaps.remove(key);
                cached.proxy().invalidate();
            }
            return LazyOptional.empty();
        }
        if (cached != null && cached.source() == source && cached.proxy().isPresent()) {
            return cached.proxy().cast();
        }
        if (cached != null) {
            proxyCaps.remove(key);
            cached.proxy().invalidate();
        }
        T value = source.resolve().orElse(null);
        if (value == null) {
            return LazyOptional.empty();
        }
        LazyOptional<T> proxy = LazyOptional.of(() -> value);
        CachedCap entry = new CachedCap(source, proxy);
        proxyCaps.put(key, entry);
        source.addListener(gone -> {
            proxyCaps.remove(key, entry);
            proxy.invalidate();
        });
        return proxy;
    }

    /**
     * Reuses the item handle for a worldly-container target while the target keeps the same state, so neighbours get one
     * handle that is invalidated when it goes stale instead of a new untracked one per query.
     */
    private LazyOptional<IItemHandler> worldlyHandle(@Nullable Direction side, IItemHandler wrapper, BlockState state) {
        CapKey key = new CapKey(ForgeCapabilities.ITEM_HANDLER, side);
        CachedCap proxied = proxyCaps.remove(key);
        if (proxied != null) {
            proxied.proxy().invalidate();
        }
        WorldlyCap cached = worldlyCaps.get(side);
        if (cached != null && cached.state() == state && cached.handle().isPresent()) {
            return cached.handle();
        }
        if (cached != null) {
            cached.handle().invalidate();
        }
        LazyOptional<IItemHandler> handle = LazyOptional.of(() -> wrapper);
        worldlyCaps.put(side, new WorldlyCap(state, handle));
        return handle;
    }

    /** Invalidates every handle this interface has handed out so neighbours look the target up again. */
    public void invalidateProxyCapabilities() {
        if (!worldlyCaps.isEmpty()) {
            List<WorldlyCap> worldly = new ArrayList<>(worldlyCaps.values());
            worldlyCaps.clear();
            for (WorldlyCap entry : worldly) {
                entry.handle().invalidate();
            }
        }
        if (proxyCaps.isEmpty()) {
            return;
        }
        List<CachedCap> entries = new ArrayList<>(proxyCaps.values());
        proxyCaps.clear();
        for (CachedCap entry : entries) {
            entry.proxy().invalidate();
        }
    }

    /**
     * Looks up a capability on the target through the face the target was bound on, after the chip, range, loaded and
     * deny checks. Used by compat proxies (essentia) that remap every side to that face.
     */
    @Nullable
    public <T> T proxyOnBoundFace(String capabilityKey, BiFunction<ServerLevel, BlockPos, @Nullable T> lookup) {
        return proxyCapability(capabilityKey, null, false, (targetLevel, face) -> lookup.apply(targetLevel, target.pos()));
    }

    /** Weak power the target gives out on the rotated side. Only the target's own output counts. */
    public int getProxiedSignal(Direction direction) {
        Integer result = proxyCapability(ChipDefinition.CAP_REDSTONE, direction, true,
                (targetLevel, dir) -> targetLevel.getBlockState(target.pos()).getSignal(targetLevel, target.pos(), dir));
        return result != null ? result : 0;
    }

    public int getProxiedDirectSignal(Direction direction) {
        Integer result = proxyCapability(ChipDefinition.CAP_REDSTONE, direction, true,
                (targetLevel, dir) -> targetLevel.getBlockState(target.pos()).getDirectSignal(targetLevel, target.pos(), dir));
        return result != null ? result : 0;
    }

    public int getProxiedAnalogSignal(@Nullable Direction direction) {
        Integer result = proxyCapability(ChipDefinition.CAP_REDSTONE, direction, true, (targetLevel, dir) -> {
            BlockState state = targetLevel.getBlockState(target.pos());
            return state.hasAnalogOutputSignal() ? state.getAnalogOutputSignal(targetLevel, target.pos()) : 0;
        });
        return result != null ? result : 0;
    }

    /** Server only: the current link status. */
    public Status computeStatus() {
        if (target == null) {
            return Status.UNBOUND;
        }
        ServerLevel targetLevel = loadedTargetLevel();
        if (targetLevel == null) {
            return Status.MISSING;
        }
        BlockState state = targetLevel.getBlockState(target.pos());
        if (state.isAir()) {
            return Status.MISSING;
        }
        if (state.is(RemoteIOTags.REMOTE_INTERFACES) || state.is(RemoteIOTags.PROXY_DENIED)) {
            return Status.REFUSED;
        }
        return Status.BOUND;
    }

    public boolean isTargetLoaded() {
        if (target == null || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        ServerLevel targetLevel = serverLevel.getServer().getLevel(target.dimension());
        return targetLevel != null && targetLevel.isLoaded(target.pos());
    }

    @Nullable
    private ServerLevel loadedTargetLevel() {
        if (target == null || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        ServerLevel targetLevel = serverLevel.getServer().getLevel(target.dimension());
        if (targetLevel == null || !targetLevel.isLoaded(target.pos())) {
            return null;
        }
        return targetLevel;
    }

    @Nullable
    private <T> T proxyCapability(String capabilityKey, @Nullable Direction queriedSide, boolean rotate,
                                  BiFunction<ServerLevel, @Nullable Direction, @Nullable T> resolver) {
        if (target == null || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        ChipDefinition chip = findChip(capabilityKey);
        if (chip == null) {
            return null;
        }
        if (!target.withinRange(serverLevel.dimension(), worldPosition, chip.maxRange(), chip.crossDimension())) {
            return null;
        }
        ServerLevel targetLevel = loadedTargetLevel();
        if (targetLevel == null) {
            return null;
        }
        BlockState targetState = targetLevel.getBlockState(target.pos());
        if (targetState.isAir() || targetState.is(RemoteIOTags.REMOTE_INTERFACES)
                || targetState.is(RemoteIOTags.PROXY_DENIED)) {
            return null;
        }

        GlobalPos selfPos = GlobalPos.of(serverLevel.dimension(), worldPosition);
        Set<GlobalPos> active = ACTIVE_LOOKUPS.get();
        if (!active.add(selfPos)) {
            return null;
        }
        try {
            Direction side = queriedSide != null ? queriedSide : target.face();
            return resolver.apply(targetLevel, rotate ? adjustSide(side) : side);
        } finally {
            active.remove(selfPos);
        }
    }

    /**
     * Moves up to the Energy Transfer Chip's push rate of FE from the target into the blocks around the interface, split
     * evenly. Other Remote Interfaces and the target itself are skipped so FE never loops. Returns the FE moved.
     */
    public int pushEnergy() {
        if (!energyPush || level == null || target == null) {
            return 0;
        }
        ChipDefinition chip = findChip(ChipDefinition.CAP_ENERGY);
        if (chip == null) {
            return 0;
        }
        int rate = Math.min(chip.pushRate(), com.oculifelis.remoteio.data.RemoteIORules.get().maxPushRate());
        if (rate <= 0) {
            return 0;
        }
        IEnergyStorage source = getProxiedEnergyHandler(null);
        if (source == null) {
            return 0;
        }
        List<IEnergyStorage> sinks = new ArrayList<>(6);
        boolean sameDim = target.dimension().equals(level.dimension());
        for (Direction dir : Direction.values()) {
            BlockPos np = worldPosition.relative(dir);
            if (sameDim && np.equals(target.pos())) {
                continue;
            }
            if (!level.isLoaded(np) || level.getBlockState(np).is(RemoteIOTags.REMOTE_INTERFACES)) {
                continue;
            }
            BlockEntity sinkBe = level.getBlockEntity(np);
            IEnergyStorage sink = sinkBe == null ? null
                    : sinkBe.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, dir.getOpposite()).orElse(null);
            if (sink != null && sink != source && sink.canReceive()) {
                sinks.add(sink);
            }
        }
        if (sinks.isEmpty()) {
            return 0;
        }
        // Even shares; whatever a full sink leaves goes round again to the ones still taking energy.
        int moved = 0;
        while (moved < rate && !sinks.isEmpty()) {
            int share = Math.max(1, (rate - moved) / sinks.size());
            boolean anySent = false;
            java.util.Iterator<IEnergyStorage> it = sinks.iterator();
            while (it.hasNext() && moved < rate) {
                int want = Math.min(share, rate - moved);
                int sent = sendEnergy(source, it.next(), want);
                moved += sent;
                anySent |= sent > 0;
                if (sent < want) {
                    it.remove();
                }
            }
            if (!anySent) {
                break;
            }
        }
        return moved;
    }

    /** Moves up to {@code want} FE from source to sink, only as much as the sink really takes. */
    private static int sendEnergy(IEnergyStorage source, IEnergyStorage sink, int want) {
        int taken = source.extractEnergy(want, true);
        int accepted = taken > 0 ? sink.receiveEnergy(taken, true) : 0;
        if (accepted <= 0) {
            return 0;
        }
        int drawn = source.extractEnergy(accepted, false);
        return drawn > 0 ? sink.receiveEnergy(drawn, false) : 0;
    }

    /** Server tick: notices target changes (block, state, comparator level) and updates neighbours and camouflage. */
    public void serverTick() {
        if (level == null) {
            return;
        }
        pushEnergy();
        if ((level.getGameTime() + worldPosition.asLong()) % 10 == 0) {
            syncStatus(computeStatus());
        }
        if (target == null) {
            if (!tickInitialized) {
                tickInitialized = true;
                refreshCamo();
            }
            return;
        }
        ServerLevel targetLevel = loadedTargetLevel();
        BlockState now = targetLevel != null ? targetLevel.getBlockState(target.pos()) : null;
        boolean firstTick = !tickInitialized;
        boolean changed = firstTick || !Objects.equals(now, trackedState);
        int analog = -1;
        if (targetLevel != null && now != null && now.hasAnalogOutputSignal()
                && findChip(ChipDefinition.CAP_REDSTONE) != null) {
            analog = now.getAnalogOutputSignal(targetLevel, target.pos());
        }
        if (changed || analog != trackedAnalog) {
            tickInitialized = true;
            trackedState = now;
            trackedAnalog = analog;
            if (changed) {
                invalidateProxyCapabilities();
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
                refreshCamo();
            }
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    private void refreshCamo() {
        BlockState next = computeCamo();
        if (!Objects.equals(next, camo)) {
            camo = next;
            if (level != null && !level.isClientSide()) {
                setChanged();
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Nullable
    private BlockState computeCamo() {
        ChipDefinition remoteCamo = findChip(ChipDefinition.CAP_REMOTE_CAMO);
        if (remoteCamo != null && target != null && level instanceof ServerLevel serverLevel
                && target.withinRange(serverLevel.dimension(), worldPosition,
                        remoteCamo.maxRange(), remoteCamo.crossDimension())) {
            ServerLevel targetLevel = loadedTargetLevel();
            if (targetLevel != null) {
                BlockState state = targetLevel.getBlockState(target.pos());
                if (!state.isAir() && !state.is(RemoteIOTags.CAMOUFLAGE_DENIED)
                        && !state.is(RemoteIOTags.REMOTE_INTERFACES)
                        && !state.is(RemoteIOTags.PROXY_DENIED)) {
                    return state;
                }
            }
        }
        ItemStack simple = findChipStack(ChipDefinition.CAP_SIMPLE_CAMO);
        if (!simple.isEmpty()) {
            BlockState state = StackData.camo(simple);
            if (state != null && !state.isAir()
                    && !state.is(RemoteIOTags.CAMOUFLAGE_DENIED)
                    && !state.is(RemoteIOTags.REMOTE_INTERFACES)) {
                return state;
            }
        }
        return null;
    }

    private void onChipsChanged() {
        if (!loading) {
            markUpdated();
        }
    }

    private void syncStatus(Status status) {
        if (level != null && !level.isClientSide()) {
            BlockState current = getBlockState();
            if (current.hasProperty(RemoteInterfaceBlock.STATUS)
                    && current.getValue(RemoteInterfaceBlock.STATUS) != status) {
                level.setBlock(worldPosition, current.setValue(RemoteInterfaceBlock.STATUS, status), Block.UPDATE_ALL);
            }
        }
    }

    private void markUpdated() {
        setChanged();
        invalidateProxyCapabilities();
        if (level != null) {
            if (!level.isClientSide()) {
                camo = computeCamo();
                level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            LIVE_INTERFACES.add(this);
        } else if (level != null) {
            CLIENT_INTERFACES.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        LIVE_INTERFACES.remove(this);
        if (level != null && level.isClientSide()) {
            CLIENT_INTERFACES.remove(this);
        }
        invalidateProxyCapabilities();
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        invalidateProxyCapabilities();
    }

    /** Drops all installed chips; called from the block when it is removed. */
    public void dropChips(BlockPos pos) {
        if (level != null) {
            dropAll(transferChips, pos);
            dropAll(upgradeChips, pos);
        }
    }

    private void dropAll(Container inv, BlockPos pos) {
        loading = true;
        try {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack.copy());
                    inv.setItem(i, ItemStack.EMPTY);
                }
            }
        } finally {
            loading = false;
        }
    }

    @Override
    public void load(CompoundTag input) {
        super.load(input);
        BlockState previousCamo = this.camo;
        loading = true;
        try {
            target = read(input, "Target", BoundLocation.CODEC);
            readChips(input, "TransferChips", transferChips);
            readChips(input, "UpgradeChips", upgradeChips);
            rotation = Math.floorMod(input.getInt("Rotation"), 4);
            energyPush = input.getBoolean("EnergyPush");
            camo = read(input, "Camo", BlockState.CODEC);
            tickInitialized = false;
        } finally {
            loading = false;
        }
        if (level != null && level.isClientSide() && !Objects.equals(previousCamo, this.camo)) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
        }
    }

    @Nullable
    private static <T> T read(CompoundTag tag, String key, Codec<T> codec) {
        Tag raw = tag.get(key);
        if (raw == null) {
            return null;
        }
        return codec.parse(NbtOps.INSTANCE, raw).result().orElse(null);
    }

    private static <T> void write(CompoundTag tag, String key, Codec<T> codec, T value) {
        codec.encodeStart(NbtOps.INSTANCE, value).result().ifPresent(encoded -> tag.put(key, encoded));
    }

    private static void readChips(CompoundTag input, String key, ChipInventory inv) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            inv.setItem(i, ItemStack.EMPTY);
        }
        if (!input.contains(key, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = input.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(inv.getContainerSize(), list.size()); i++) {
            inv.setItem(i, ItemStack.of(list.getCompound(i)));
        }
    }

    private static ListTag listOf(ChipInventory inv) {
        ListTag list = new ListTag();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            list.add(inv.getItem(i).save(new CompoundTag()));
        }
        return list;
    }

    @Override
    protected void saveAdditional(CompoundTag output) {
        super.saveAdditional(output);
        if (target != null) {
            write(output, "Target", BoundLocation.CODEC, target);
        }
        output.put("TransferChips", listOf(transferChips));
        output.put("UpgradeChips", listOf(upgradeChips));
        output.putInt("Rotation", rotation);
        if (energyPush) {
            output.putBoolean("EnergyPush", true);
        }
        if (camo != null) {
            write(output, "Camo", BlockState.CODEC, camo);
        }
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }
}
