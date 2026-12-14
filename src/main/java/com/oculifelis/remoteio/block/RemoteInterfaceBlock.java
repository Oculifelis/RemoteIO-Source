package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteInteraction;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.data.ChipRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Core Remote Interface block: proxies items, fluids, FE energy, redstone, and interactions to a bound block.
 */
public class RemoteInterfaceBlock extends Block implements EntityBlock {
    public static final BooleanProperty BOUND = BooleanProperty.create("bound");

    public RemoteInterfaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BOUND, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BOUND);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RemoteInterfaceBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!(level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // The location chip and the IO tool act through their own useOn.
        if (stack.is(RemoteIORegistry.LOCATION_CHIP.get()) || stack.is(RemoteIORegistry.IO_TOOL.get())) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (ChipRules.isChip(stack)) {
            if (!level.isClientSide()) {
                RemoteInterfaceBlockEntity.InstallResult res = iface.installChip(stack);
                switch (res) {
                    case INSTALLED -> {
                        player.displayClientMessage(Component.translatable("chat.remoteio.chip.installed",
                                stack.getHoverName()), true);
                        if (!player.getAbilities().instabuild) {
                            stack.shrink(1);
                        }
                        return ItemInteractionResult.SUCCESS;
                    }
                    case FULL -> {
                        player.displayClientMessage(Component.translatable("chat.remoteio.chip.full"), true);
                        return ItemInteractionResult.FAIL;
                    }
                    case INVALID -> {
                        return ItemInteractionResult.FAIL;
                    }
                }
            }
            return ItemInteractionResult.SUCCESS;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!(level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface) || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        ChipDefinition accessChip = iface.findChip(ChipDefinition.CAP_REMOTE_ACCESS);
        BoundLocation target = iface.target();
        if (accessChip == null || target == null) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel) {
            return RemoteInteraction.activate(serverLevel, pos, player, target,
                    iface.adjustSide(hitResult.getDirection()),
                    accessChip.maxRange(), accessChip.crossDimension(), false);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                          BlockEntityType<T> type) {
        if (level.isClientSide() || type != RemoteIORegistry.REMOTE_INTERFACE_BE.get()) {
            return null;
        }
        return (lvl, p, st, be) -> ((RemoteInterfaceBlockEntity) be).serverTick();
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return state.getValue(BOUND);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return state.getValue(BOUND)
                && level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface
                && iface.hasRedstoneChip();
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface) {
            return iface.getProxiedSignal(direction);
        }
        return 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface) {
            return iface.getProxiedDirectSignal(direction);
        }
        return 0;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return state.getValue(BOUND);
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface) {
            return iface.getProxiedAnalogSignal(null);
        }
        return 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface) {
            iface.dropChips(pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
