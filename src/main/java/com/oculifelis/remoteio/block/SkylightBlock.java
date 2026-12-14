package com.oculifelis.remoteio.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Redstone-toggled shutter glass: opaque when unpowered, clear skylight glass when powered.
 * Touching skylights open and close as one group.
 */
public class SkylightBlock extends Block {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");

    public SkylightBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPEN);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!oldState.is(this) && !level.isClientSide()) {
            refreshState(state, level, pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos fromPos, boolean movedByPiston) {
        if (!level.isClientSide()) {
            refreshState(state, level, pos);
        }
    }

    /** Largest group of touching skylights that opens and closes together. */
    public static final int MAX_GROUP = 4096;

    /**
     * Opens or closes the whole group of touching skylights: the group is open while any member
     * receives redstone power, like the original's spreading update.
     */
    private void refreshState(BlockState state, Level level, BlockPos pos) {
        List<BlockPos> group = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(pos.immutable());
        seen.add(pos.immutable());
        boolean powered = false;
        while (!queue.isEmpty() && group.size() < MAX_GROUP) {
            BlockPos current = queue.poll();
            group.add(current);
            if (!powered && level.hasNeighborSignal(current)) {
                powered = true;
            }
            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (seen.add(next) && level.isLoaded(next) && level.getBlockState(next).is(this)) {
                    queue.add(next);
                }
            }
        }
        for (BlockPos member : group) {
            BlockState memberState = level.getBlockState(member);
            if (memberState.is(this) && memberState.getValue(OPEN) != powered) {
                level.setBlock(member, memberState.setValue(OPEN, powered), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(OPEN);
    }

    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(OPEN) ? 0 : 15;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction side) {
        if (state.getValue(OPEN) && adjacentState.is(this) && adjacentState.getValue(OPEN)) {
            return true;
        }
        return super.skipRendering(state, adjacentState, side);
    }
}
