package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.RemoteIORules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Exposes drain-only infinite water when touching 2+ water blocks and pushes water to adjacent fluid handlers. */
public class WaterReservoirBlockEntity extends BlockEntity {
    private static final IFluidHandler INFINITE_WATER = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return new FluidStack(Fluids.WATER, Integer.MAX_VALUE);
        }

        @Override
        public int getTankCapacity(int tank) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.getFluid() == Fluids.WATER;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || resource.getFluid() != Fluids.WATER) {
                return FluidStack.EMPTY;
            }
            return new FluidStack(Fluids.WATER, resource.getAmount());
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return maxDrain > 0 ? new FluidStack(Fluids.WATER, maxDrain) : FluidStack.EMPTY;
        }
    };

    private boolean active;

    public WaterReservoirBlockEntity(BlockPos pos, BlockState state) {
        super(RemoteIORegistry.WATER_RESERVOIR_BE.get(), pos, state);
        this.active = state.hasProperty(WaterReservoirBlock.ACTIVE) && state.getValue(WaterReservoirBlock.ACTIVE);
    }

    public boolean isActive() {
        return active;
    }

    @Nullable
    public IFluidHandler getFluidHandler(@Nullable Direction side) {
        return active ? INFINITE_WATER : null;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        RemoteIORules.Rules rules = RemoteIORules.get();
        if (level.getGameTime() % rules.reservoirIntervalTicks() != 0L) {
            return;
        }
        refreshActive();
        if (active) {
            pushWater(rules.reservoirPushMb());
        }
    }

    public void refreshActive() {
        if (level == null || level.isClientSide()) {
            return;
        }
        int found = 0;
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(dir);
            if (!level.isLoaded(neighbor)) {
                continue;
            }
            if (level.getFluidState(neighbor).is(FluidTags.WATER)) {
                found++;
            }
        }
        boolean next = found >= 2;
        if (active != next) {
            active = next;
            BlockState state = getBlockState();
            if (state.hasProperty(WaterReservoirBlock.ACTIVE)) {
                level.setBlock(worldPosition, state.setValue(WaterReservoirBlock.ACTIVE, active), Block.UPDATE_ALL);
            }
            level.invalidateCapabilities(worldPosition);
            setChanged();
        }
    }

    private void pushWater(int totalMb) {
        if (level == null || totalMb <= 0) {
            return;
        }
        List<IFluidHandler> targets = new ArrayList<>();
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(dir);
            if (!level.isLoaded(neighbor)) {
                continue;
            }
            if (level.getBlockEntity(neighbor) instanceof WaterReservoirBlockEntity) {
                continue;
            }
            IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, dir.getOpposite());
            if (handler != null && handler != INFINITE_WATER) {
                targets.add(handler);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        int remaining = totalMb;
        while (remaining > 0 && !targets.isEmpty()) {
            int share = Math.max(1, remaining / targets.size());
            boolean anyAccepted = false;
            Iterator<IFluidHandler> it = targets.iterator();
            while (it.hasNext() && remaining > 0) {
                int toPush = Math.min(share, remaining);
                int accepted = it.next().fill(new FluidStack(Fluids.WATER, toPush), IFluidHandler.FluidAction.EXECUTE);
                remaining -= accepted;
                if (accepted > 0) {
                    anyAccepted = true;
                }
                if (accepted < toPush) {
                    it.remove();
                }
            }
            if (!anyAccepted) {
                break;
            }
        }
    }
}
