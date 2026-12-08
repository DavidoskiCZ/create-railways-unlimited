package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.rules.RulesScreen;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: the announcements and jingles of the group whose list the player has open, as saved now. */
public record RulesStatePayload(SpeakerRef ref, CompoundTag data) implements CustomPacketPayload {
	public static final Type<RulesStatePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("rules_state"));
	public static final StreamCodec<ByteBuf, RulesStatePayload> STREAM_CODEC = StreamCodec.composite(
		SpeakerRef.STREAM_CODEC, RulesStatePayload::ref,
		ByteBufCodecs.COMPOUND_TAG, RulesStatePayload::data,
		RulesStatePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(RulesStatePayload payload, IPayloadContext context) {
		context.enqueueWork(() -> RulesScreen.receive(payload.ref(),
			Rule.readAll(payload.data().getList("Rules", Tag.TAG_COMPOUND)), Jingles.readFrom(payload.data())));
	}
}
