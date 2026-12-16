package com.oculifelis.remoteio.block;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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

/** Remote Inventory block: lit while its bound player can be reached. Chips go in by hand, sneak with an empty hand takes them out. */
public class RemoteInventoryBlock extends Block implements EntityBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public RemoteInventoryBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RemoteInventoryBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!(level.getBlockEntity(pos) instanceof RemoteInventoryBlockEntity inv)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean chip = stack.is(RemoteIORegistry.ITEM_TRANSFER_CHIP.get())
                || (RemoteIORegistry.ENERGY_TRANSFER_CHIP.isBound() && stack.is(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()));
        if (!chip) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            if (!inv.installChip(stack)) {
                player.displayClientMessage(Component.translatable("chat.remoteio.chip.full_inventory"), true);
                return ItemInteractionResult.FAIL;
            }
            player.displayClientMessage(Component.translatable("chat.remoteio.chip.installed", stack.getHoverName()), true);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!(level.getBlockEntity(pos) instanceof RemoteInventoryBlockEntity inv)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            if (player.isShiftKeyDown()) {
                for (ItemStack chip : inv.removeChips()) {
                    if (!player.getInventory().add(chip)) {
                        player.drop(chip, false);
                    }
                }
            } else {
                BoundPlayer owner = inv.owner();
                player.displayClientMessage(owner == null
                        ? Component.translatable("chat.remoteio.inventory.unbound")
                        : Component.translatable("chat.remoteio.inventory.owner", owner.name()), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                            BlockEntityType<T> type) {
        if (level.isClientSide() || type != RemoteIORegistry.REMOTE_INVENTORY_BE.get()) {
            return null;
        }
        return (lvl, pos, st, be) -> ((RemoteInventoryBlockEntity) be).serverTick();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof RemoteInventoryBlockEntity inv) {
            inv.dropChips(pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
