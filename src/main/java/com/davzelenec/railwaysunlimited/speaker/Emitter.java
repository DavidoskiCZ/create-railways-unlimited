package com.davzelenec.railwaysunlimited.speaker;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Where an announcement can be heard from: a speaker block in the world ({@code entity} = -1), or a speaker on a
 * train, given by its carriage entity and its position inside the carriage.
 */
public record Emitter(int entity, BlockPos pos, int range) {
	public static final int WORLD = -1;
	public static final StreamCodec<ByteBuf, Emitter> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, e -> e.entity() + 1,
		BlockPos.STREAM_CODEC, Emitter::pos,
		ByteBufCodecs.VAR_INT, Emitter::range,
		(entity, pos, range) -> new Emitter(entity - 1, pos, range));

	public static Emitter block(BlockPos pos, int range) {
		return new Emitter(WORLD, pos, range);
	}

	/** Full volume up to this share of the range, then fading to nothing at the range. */
	public static final float FULL_SHARE = 0.6f;

	/** How loud an emitter is at a distance: flat, then fading out towards its range. */
	public static float gain(double distance, int range) {
		double full = range * FULL_SHARE;
		if (distance <= full)
			return 1;
		if (distance >= range)
			return 0;
		double t = (distance - full) / (range - full);
		return (float) (1 - t * t * (3 - 2 * t)); // smooth
	}
}
