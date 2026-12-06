package com.davzelenec.railwaysunlimited.speaker;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Which speaker a screen or packet is about: a block in the world ({@code entity} = {@link #WORLD}), or a speaker
 * on a train, given by its carriage entity and its position inside the carriage.
 */
public record SpeakerRef(int entity, BlockPos pos) {
	public static final int WORLD = -1;
	public static final StreamCodec<ByteBuf, SpeakerRef> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, r -> r.entity() + 1,
		BlockPos.STREAM_CODEC, SpeakerRef::pos,
		(entity, pos) -> new SpeakerRef(entity - 1, pos));

	public static SpeakerRef block(BlockPos pos) {
		return new SpeakerRef(WORLD, pos.immutable());
	}

	public boolean onTrain() {
		return entity != WORLD;
	}
}
