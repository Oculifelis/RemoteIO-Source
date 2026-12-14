package com.oculifelis.remoteio.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Target block coordinates, dimension, and clicked face stored on a Location Chip or Remote Accessor. */
public record BoundLocation(GlobalPos globalPos, Direction face) {
    public static final Codec<BoundLocation> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            GlobalPos.CODEC.fieldOf("pos").forGetter(BoundLocation::globalPos),
            Direction.CODEC.fieldOf("face").forGetter(BoundLocation::face)
    ).apply(inst, BoundLocation::new));

    public static final StreamCodec<ByteBuf, BoundLocation> STREAM_CODEC = StreamCodec.composite(
            GlobalPos.STREAM_CODEC, BoundLocation::globalPos,
            Direction.STREAM_CODEC, BoundLocation::face,
            BoundLocation::new
    );

    public ResourceKey<Level> dimension() {
        return globalPos.dimension();
    }

    public BlockPos pos() {
        return globalPos.pos();
    }

    public boolean withinRange(ResourceKey<Level> originDim, BlockPos originPos, int maxRange, boolean crossDimension) {
        if (!originDim.equals(dimension())) {
            return crossDimension;
        }
        if (maxRange <= 0) {
            return true;
        }
        long maxSq = (long) maxRange * (long) maxRange;
        return originPos.distSqr(pos()) <= maxSq;
    }
}
