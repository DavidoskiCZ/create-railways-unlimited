package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.ClientSoundCache;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundTransfer;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: one piece of a sound file. */
public record SoundChunkPayload(String hash, int offset, int total, byte[] data) implements CustomPacketPayload {
	public static final Type<SoundChunkPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("sound_chunk"));
	public static final StreamCodec<ByteBuf, SoundChunkPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(40), SoundChunkPayload::hash,
		ByteBufCodecs.VAR_INT, SoundChunkPayload::offset,
		ByteBufCodecs.VAR_INT, SoundChunkPayload::total,
		ByteBufCodecs.byteArray(SoundTransfer.CHUNK_BYTES), SoundChunkPayload::data,
		SoundChunkPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SoundChunkPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> ClientSoundCache.receiveChunk(payload.hash(), payload.offset(), payload.total(),
			payload.data()));
	}
}
