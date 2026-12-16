package com.oculifelis.remoteio.compat.thaumaturge;

import com.leclowndu93150.thaumaturge.api.aspect.Aspects;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.api.aspect.TTAspects;
import com.leclowndu93150.thaumaturge.api.essentia.EssentiaCapabilities;
import com.leclowndu93150.thaumaturge.api.essentia.IEssentiaTransport;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Map;
import java.util.function.Consumer;

/** GameTests for the Essentia Transfer Chip. Registered only when Thaumaturge is installed. */
public final class EssentiaGameTests {
    public static void register(Map<String, Consumer<GameTestHelper>> into) {
        into.put("essentia_chip_proxies_jar", EssentiaGameTests::proxiesJar);
    }

    private static void proxiesJar(GameTestHelper helper) {
        BlockPos jarPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        Block jar = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("thaumaturge", "jar_normal"));
        helper.assertTrue(jar != Blocks.AIR, "thaumaturge:jar_normal is not registered");
        helper.setBlock(jarPos, jar);
        BlockPos absJar = helper.absolutePos(jarPos);
        BlockPos absIface = helper.absolutePos(ifacePos);
        var level = helper.getLevel();

        IEssentiaTransport jarTransport = level.getCapability(EssentiaCapabilities.TRANSPORT, absJar, Direction.UP);
        helper.assertTrue(jarTransport != null, "jar has no essentia transport");
        Holder<IAspect> aer = Aspects.resolve(level, TTAspects.AER);
        int added = jarTransport.addEssentia(aer, 10, Direction.UP);
        helper.assertTrue(added == 10, "jar took " + added + " of 10 essentia");

        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absJar), Direction.UP));
        helper.assertTrue(level.getCapability(EssentiaCapabilities.TRANSPORT, absIface, Direction.NORTH) == null,
                "interface gave essentia without the chip");

        iface.installChip(new ItemStack(RemoteIORegistry.ESSENTIA_TRANSFER_CHIP.get()));
        IEssentiaTransport proxied = level.getCapability(EssentiaCapabilities.TRANSPORT, absIface, Direction.NORTH);
        helper.assertTrue(proxied != null, "interface with the chip gave no essentia transport");
        helper.assertTrue(proxied.getEssentiaAmount(Direction.NORTH) == 10,
                "proxy reads " + proxied.getEssentiaAmount(Direction.NORTH) + " essentia");
        helper.assertTrue(proxied.isConnectable(Direction.EAST) == jarTransport.isConnectable(Direction.UP),
                "side was not mapped to the bound face");
        int taken = proxied.takeEssentia(aer, 4, Direction.NORTH);
        helper.assertTrue(taken == 4, "took " + taken + " of 4 through the interface");
        helper.assertTrue(jarTransport.getEssentiaAmount(Direction.UP) == 6,
                "jar holds " + jarTransport.getEssentiaAmount(Direction.UP) + " after taking 4");
        int back = proxied.addEssentia(aer, 3, Direction.WEST);
        helper.assertTrue(back == 3 && jarTransport.getEssentiaAmount(Direction.UP) == 9,
                "adding through the interface gave " + back);
        helper.assertTrue(proxied.getSuctionAmount(Direction.SOUTH) == jarTransport.getSuctionAmount(Direction.UP),
                "suction changed through the proxy");

        helper.setBlock(jarPos, Blocks.BEDROCK);
        helper.assertTrue(level.getCapability(EssentiaCapabilities.TRANSPORT, absIface, Direction.NORTH) == null,
                "refused target still gave essentia");
        iface.removeChipByCapability(ChipDefinition.CAP_ESSENTIA);
        helper.succeed();
    }

    private EssentiaGameTests() {
    }
}
