package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * IO Tool: right-click a Remote Interface to turn its sides a quarter turn,
 * sneak-right-click to open its chip screen.
 */
public class IOToolItem extends Item {
    public IOToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> new RemoteInterfaceMenu(id, inventory, iface),
                    Component.translatable("container.remoteio.remote_interface")));
            return InteractionResult.SUCCESS;
        }
        iface.rotate(1);
        player.displayClientMessage(Component.translatable("chat.remoteio.rotation", iface.rotation() * 90), true);
        return InteractionResult.SUCCESS;
    }
}
