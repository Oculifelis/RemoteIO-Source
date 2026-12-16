package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteIOTags;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Stores a block position and face on shift-right-click and binds a Remote Interface on right-click. */
public class LocationChipItem extends Item {
    public LocationChipItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static BoundLocation getLocation(ItemStack stack) {
        return stack.get(RemoteIORegistry.BOUND_LOCATION.get());
    }

    public static void setLocation(ItemStack stack, BoundLocation location) {
        stack.set(RemoteIORegistry.BOUND_LOCATION.get(), location);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = context.getItemInHand();

        if (player.isShiftKeyDown()) {
            if (state.is(RemoteIOTags.REMOTE_INTERFACES)) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("chat.remoteio.target.loop"), true);
                }
                return InteractionResult.FAIL;
            }
            if (state.is(RemoteIOTags.PROXY_DENIED)) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("chat.remoteio.target.denied"), true);
                }
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide()) {
                BoundLocation loc = new BoundLocation(GlobalPos.of(level.dimension(), pos.immutable()), context.getClickedFace());
                if (stack.getCount() == 1) {
                    setLocation(stack, loc);
                } else {
                    ItemStack single = stack.split(1);
                    setLocation(single, loc);
                    if (!player.getInventory().add(single)) {
                        player.drop(single, false);
                    }
                }
                player.displayClientMessage(Component.translatable("chat.remoteio.target.save",
                        pos.getX(), pos.getY(), pos.getZ()), true);
            }
            return InteractionResult.SUCCESS;
        }

        if (level.getBlockEntity(pos) instanceof RemoteInterfaceBlockEntity iface) {
            BoundLocation loc = getLocation(stack);
            if (loc == null) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("chat.remoteio.chip.unbound"), true);
                }
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide()) {
                RemoteInterfaceBlockEntity.BindResult result = iface.bind(loc);
                if (result == RemoteInterfaceBlockEntity.BindResult.BOUND) {
                    com.oculifelis.remoteio.RemoteIOEvents.post(new com.oculifelis.remoteio.RemoteIOEvents.InterfaceBound(
                            player, (net.minecraft.server.level.ServerLevel) level, pos.immutable(),
                            loc.dimension().location().toString(), loc.pos()));
                    if (!loc.dimension().equals(level.dimension())) {
                        com.oculifelis.remoteio.RemoteIOAdvancements.award(player,
                                com.oculifelis.remoteio.RemoteIOAdvancements.CROSS_DIMENSION);
                    }
                }
                switch (result) {
                    case BOUND -> player.displayClientMessage(Component.translatable("chat.remoteio.target.load",
                            loc.pos().getX(), loc.pos().getY(), loc.pos().getZ()), true);
                    case LOOP -> player.displayClientMessage(Component.translatable("chat.remoteio.target.loop"), true);
                    case DENIED -> player.displayClientMessage(Component.translatable("chat.remoteio.target.denied"), true);
                }
                return result == RemoteInterfaceBlockEntity.BindResult.BOUND
                        ? InteractionResult.SUCCESS : InteractionResult.FAIL;
            }
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getLocation(stack) != null || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BoundLocation loc = getLocation(stack);
        if (loc == null) {
            tooltip.add(Component.translatable("tooltip.remoteio.unbound").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.remoteio.dimension",
                    loc.dimension().location().toString()).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("tooltip.remoteio.coords",
                    loc.pos().getX(), loc.pos().getY(), loc.pos().getZ(), loc.face().getName())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
