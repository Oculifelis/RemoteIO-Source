package com.oculifelis.remoteio.compat;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIOConfig;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.LavaHeaterBlock;
import com.oculifelis.remoteio.block.LavaHeaterBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceBlock;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.RemoteInventoryBlock;
import com.oculifelis.remoteio.block.RemoteInventoryBlockEntity;
import com.oculifelis.remoteio.block.WaterReservoirBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

import java.util.ArrayList;
import java.util.List;

/** Jade overlay showing Remote Interface target, loaded state, installed chips, and machine status. */
@WailaPlugin
public class RemoteIOJadePlugin implements IWailaPlugin {
    private static final ResourceLocation INFO_UID = RemoteIO.id("info");
    private static final String LINES_KEY = "RIOLines";

    @Override
    public void register(IWailaCommonRegistration registration) {
        if (!RemoteIOConfig.JADE) {
            return;
        }
        registration.registerBlockDataProvider(Data.INSTANCE, RemoteInterfaceBlockEntity.class);
        registration.registerBlockDataProvider(Data.INSTANCE, WaterReservoirBlockEntity.class);
        registration.registerBlockDataProvider(Data.INSTANCE, LavaHeaterBlockEntity.class);
        if (RemoteIOConfig.REMOTE_INVENTORY) {
            registration.registerBlockDataProvider(Data.INSTANCE, RemoteInventoryBlockEntity.class);
        }
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        if (!RemoteIOConfig.JADE) {
            return;
        }
        registration.registerBlockComponent(Provider.INSTANCE, RemoteInterfaceBlock.class);
        registration.registerBlockComponent(Provider.INSTANCE, WaterReservoirBlock.class);
        registration.registerBlockComponent(Provider.INSTANCE, LavaHeaterBlock.class);
        if (RemoteIOConfig.REMOTE_INVENTORY) {
            registration.registerBlockComponent(Provider.INSTANCE, RemoteInventoryBlock.class);
        }
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            List<Component> lines = new ArrayList<>();
            if (accessor.getBlockEntity() instanceof RemoteInterfaceBlockEntity iface) {
                Player player = accessor.getPlayer();
                boolean reveal = iface.camo() == null
                        || player.isShiftKeyDown()
                        || player.getMainHandItem().is(RemoteIORegistry.IO_TOOL.get())
                        || player.getOffhandItem().is(RemoteIORegistry.IO_TOOL.get());
                if (reveal) {
                    BoundLocation target = iface.target();
                    if (target == null) {
                        lines.add(Component.translatable("jade.remoteio.unbound"));
                    } else {
                        boolean sameDim = iface.getLevel() != null && iface.getLevel().dimension().equals(target.dimension());
                        if (sameDim) {
                            lines.add(Component.translatable("jade.remoteio.bound",
                                    target.pos().getX(), target.pos().getY(), target.pos().getZ()));
                        } else {
                            lines.add(Component.translatable("jade.remoteio.bound_dim",
                                    target.pos().getX(), target.pos().getY(), target.pos().getZ(),
                                    target.dimension().location().toString()));
                        }
                        lines.add(Component.translatable(switch (iface.computeStatus()) {
                            case REFUSED -> "jade.remoteio.target_refused";
                            case MISSING -> iface.isTargetLoaded()
                                    ? "jade.remoteio.target_missing" : "jade.remoteio.target_unloaded";
                            default -> "jade.remoteio.target_loaded";
                        }));
                    }
                    appendChips(lines, iface.chips());
                }
            } else if (accessor.getBlockEntity() instanceof RemoteInventoryBlockEntity inventory) {
                if (inventory.owner() == null) {
                    lines.add(Component.translatable("jade.remoteio.unbound"));
                } else {
                    lines.add(Component.translatable("tooltip.remoteio.owner", inventory.owner().name()));
                    lines.add(Component.translatable(!inventory.ownerOnline() ? "jade.remoteio.player_offline"
                            : inventory.activePlayer() != null ? "jade.remoteio.player_linked"
                            : "jade.remoteio.player_out_of_range"));
                }
                appendChips(lines, inventory.chipStacks());
            } else if (accessor.getBlockEntity() instanceof WaterReservoirBlockEntity reservoir) {
                lines.add(Component.translatable(reservoir.isActive()
                        ? "jade.remoteio.machine_active" : "jade.remoteio.reservoir_inactive"));
            } else if (accessor.getBlockEntity() instanceof LavaHeaterBlockEntity heater) {
                lines.add(Component.translatable(heater.isActive()
                        ? "jade.remoteio.machine_active" : "jade.remoteio.heater_inactive"));
            }

            ListTag encoded = new ListTag();
            for (Component line : lines) {
                encoded.add(StringTag.valueOf(Component.Serializer.toJson(line)));
            }
            data.put(LINES_KEY, encoded);
        }

        private static void appendChips(List<Component> lines, List<ItemStack> chips) {
            if (chips.isEmpty()) {
                return;
            }
            var chipLine = Component.translatable("jade.remoteio.chips_prefix");
            boolean first = true;
            for (ItemStack chip : chips) {
                if (!first) {
                    chipLine = chipLine.append(", ");
                }
                first = false;
                chipLine = chipLine.append(chip.getHoverName());
            }
            lines.add(chipLine);
        }

        @Override
        public ResourceLocation getUid() {
            return INFO_UID;
        }
    }

    public enum Provider implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            Tag raw = accessor.getServerData().get(LINES_KEY);
            if (raw instanceof ListTag list) {
                for (Tag tag : list) {
                    Component line = Component.Serializer.fromJson(tag.getAsString());
                    if (line != null) {
                        tooltip.add(line);
                    }
                }
            }
        }

        @Override
        public ResourceLocation getUid() {
            return INFO_UID;
        }
    }
}
