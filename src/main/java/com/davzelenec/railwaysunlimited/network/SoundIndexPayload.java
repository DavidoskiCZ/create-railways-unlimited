package com.davzelenec.railwaysunlimited.network;

import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.ClientSoundCache;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: the list of shared sound files, on join and after a reload. */
public record SoundIndexPayload(List<SoundEntry> entries) implements CustomPacketPayload {
	public static final int MAX_ENTRIES = 8192;
	public static final Type<SoundIndexPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("sound_index"));
	public static final StreamCodec<ByteBuf, SoundIndexPayload> STREAM_CODEC = StreamCodec.composite(
		SoundEntry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ENTRIES)), SoundIndexPayload::entries,
		SoundIndexPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SoundIndexPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> ClientSoundCache.receiveIndex(payload.entries()));
	}
}
