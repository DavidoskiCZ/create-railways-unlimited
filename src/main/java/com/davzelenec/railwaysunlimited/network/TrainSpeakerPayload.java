package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.ClientSpeakers;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: the settings of a speaker on a train (blocks on a moving train are not in the world, so the
 * client gets them this way), opening its screen when {@code open}.
 */
public record TrainSpeakerPayload(SpeakerRef ref, CompoundTag data, boolean open, boolean editable)
	implements CustomPacketPayload {
	public static final Type<TrainSpeakerPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("train_speaker"));
	public static final StreamCodec<ByteBuf, TrainSpeakerPayload> STREAM_CODEC = StreamCodec.composite(
		SpeakerRef.STREAM_CODEC, TrainSpeakerPayload::ref,
		ByteBufCodecs.COMPOUND_TAG, TrainSpeakerPayload::data,
		ByteBufCodecs.BOOL, TrainSpeakerPayload::open,
		ByteBufCodecs.BOOL, TrainSpeakerPayload::editable,
		TrainSpeakerPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(TrainSpeakerPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> ClientSpeakers.receive(payload.ref(), payload.data(), payload.open(),
			payload.editable()));
	}
}
