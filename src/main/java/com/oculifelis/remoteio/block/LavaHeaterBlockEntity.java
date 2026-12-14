package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.RemoteIORules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;

/** Activates when touching 2+ lava blocks and periodically fuels adjacent AbstractFurnaceBlockEntity blocks. */
public class LavaHeaterBlockEntity extends BlockEntity {
    @Nullable
    private static final Field FURNACE_DATA_FIELD = findFurnaceDataField();

    private boolean active;

    public LavaHeaterBlockEntity(BlockPos pos, BlockState state) {
        super(RemoteIORegistry.LAVA_HEATER_BE.get(), pos, state);
        this.active = state.hasProperty(LavaHeaterBlock.ACTIVE) && state.getValue(LavaHeaterBlock.ACTIVE);
    }

    public boolean isActive() {
        return active;
    }

    public void serverTick() {
        if (level == null || level.isClientSide()) {
            return;
        }
        RemoteIORules.Rules rules = RemoteIORules.get();
        if (level.getGameTime() % rules.heaterIntervalTicks() != 0L) {
            return;
        }
        refreshActive();
        if (active) {
            heatAdjacentFurnaces(rules.heaterBurnTicks());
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
            if (level.getFluidState(neighbor).is(FluidTags.LAVA)) {
                found++;
            }
        }
        boolean next = found >= 2;
        if (active != next) {
            active = next;
            BlockState state = getBlockState();
            if (state.hasProperty(LavaHeaterBlock.ACTIVE)) {
                level.setBlock(worldPosition, state.setValue(LavaHeaterBlock.ACTIVE, active), Block.UPDATE_ALL);
            }
            setChanged();
        }
    }

    public void heatAdjacentFurnaces(int burnTicks) {
        if (level == null || FURNACE_DATA_FIELD == null) {
            return;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = worldPosition.relative(dir);
            if (!level.isLoaded(neighbor)) {
                continue;
            }
            if (level.getBlockEntity(neighbor) instanceof AbstractFurnaceBlockEntity furnace) {
                try {
                    ContainerData data = (ContainerData) FURNACE_DATA_FIELD.get(furnace);
                    if (data != null) {
                        int current = data.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME);
                        if (current < burnTicks) {
                            data.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, burnTicks);
                            data.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, burnTicks);
                            BlockState furnaceState = level.getBlockState(neighbor);
                            if (furnaceState.hasProperty(AbstractFurnaceBlock.LIT)
                                    && !furnaceState.getValue(AbstractFurnaceBlock.LIT)) {
                                level.setBlock(neighbor, furnaceState.setValue(AbstractFurnaceBlock.LIT, true), Block.UPDATE_ALL);
                            }
                            furnace.setChanged();
                        }
                    }
                } catch (IllegalAccessException ignored) {
                }
            }
        }
    }

    @Nullable
    private static Field findFurnaceDataField() {
        try {
            Field f = AbstractFurnaceBlockEntity.class.getDeclaredField("dataAccess");
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException ignored) {
        }
        for (Field f : AbstractFurnaceBlockEntity.class.getDeclaredFields()) {
            if (ContainerData.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }
}
