package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerPlayback;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: play a file of the sound library at a speaker, heard within its range. */
public record SpeakerPlayPayload(BlockPos pos, String path, int range) implements CustomPacketPayload {
	public static final Type<SpeakerPlayPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_play"));
	public static final StreamCodec<ByteBuf, SpeakerPlayPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SpeakerPlayPayload::pos,
		ByteBufCodecs.stringUtf8(SoundEntry.MAX_PATH_LENGTH), SpeakerPlayPayload::path,
		ByteBufCodecs.VAR_INT, SpeakerPlayPayload::range,
		SpeakerPlayPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SpeakerPlayPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> SpeakerPlayback.playAt(payload.pos(), payload.path(), payload.range()));
	}
}
