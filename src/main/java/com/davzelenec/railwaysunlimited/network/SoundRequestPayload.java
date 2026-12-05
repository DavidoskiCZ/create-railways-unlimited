package com.davzelenec.railwaysunlimited.network;

import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundTransfer;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: the sound files (by hash) the client does not have cached yet. */
public record SoundRequestPayload(List<String> hashes) implements CustomPacketPayload {
	public static final Type<SoundRequestPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("sound_request"));
	public static final StreamCodec<ByteBuf, SoundRequestPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(40).apply(ByteBufCodecs.list(SoundIndexPayload.MAX_ENTRIES)),
		SoundRequestPayload::hashes,
		SoundRequestPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SoundRequestPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (context.player() instanceof ServerPlayer player)
				SoundTransfer.request(player, payload.hashes());
		});
	}
}
