package com.oculifelis.remoteio.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Crafting table whose 3x3 grid persists in its block entity across closes. */
public class IntelligentWorkbenchBlock extends Block implements EntityBlock {
    private static final Component TITLE = Component.translatable("block.remoteio.intelligent_workbench");

    public IntelligentWorkbenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new IntelligentWorkbenchBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof IntelligentWorkbenchBlockEntity workbench) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new IntelligentWorkbenchMenu(id, inv, ContainerLevelAccess.create(level, pos), workbench),
                    TITLE
            ));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof IntelligentWorkbenchBlockEntity workbench) {
            workbench.dropGrid(pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
