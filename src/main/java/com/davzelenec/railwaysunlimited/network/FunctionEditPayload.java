package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.RulesEditing;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: saving or deleting one shared function (see {@link RulesEditing}). The server answers
 * {@code request} with an {@link EditReplyPayload} and sends the new library to everyone.
 */
public record FunctionEditPayload(int request, CompoundTag op) implements CustomPacketPayload {
	public static final Type<FunctionEditPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("function_edit"));
	public static final StreamCodec<ByteBuf, FunctionEditPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, FunctionEditPayload::request,
		ByteBufCodecs.COMPOUND_TAG, FunctionEditPayload::op,
		FunctionEditPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(FunctionEditPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (context.player() instanceof ServerPlayer player)
				RulesEditing.applyFunction(player, payload.request(), payload.op());
		});
	}
}
