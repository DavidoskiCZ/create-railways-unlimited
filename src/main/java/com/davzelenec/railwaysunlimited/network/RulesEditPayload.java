package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.RulesEditing;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: one change to a speaker group's announcements or jingles, or opening and closing its list (see
 * {@link RulesEditing}). The server answers {@code request} with an {@link EditReplyPayload}.
 */
public record RulesEditPayload(SpeakerRef ref, int request, CompoundTag op) implements CustomPacketPayload {
	public static final Type<RulesEditPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("rules_edit"));
	public static final StreamCodec<ByteBuf, RulesEditPayload> STREAM_CODEC = StreamCodec.composite(
		SpeakerRef.STREAM_CODEC, RulesEditPayload::ref,
		ByteBufCodecs.VAR_INT, RulesEditPayload::request,
		ByteBufCodecs.COMPOUND_TAG, RulesEditPayload::op,
		RulesEditPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(RulesEditPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (context.player() instanceof ServerPlayer player)
				RulesEditing.apply(player, payload.ref(), payload.request(), payload.op());
		});
	}
}
