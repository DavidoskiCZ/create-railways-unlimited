package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.rules.ClientFunctions;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: the shared announcement functions, with whether this player may edit them. Changes go the other
 * way one function at a time ({@link FunctionEditPayload}).
 */
public record FunctionsPayload(CompoundTag functions, boolean canEdit) implements CustomPacketPayload {
	public static final Type<FunctionsPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("functions"));
	public static final StreamCodec<ByteBuf, FunctionsPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.COMPOUND_TAG, FunctionsPayload::functions,
		ByteBufCodecs.BOOL, FunctionsPayload::canEdit,
		FunctionsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(FunctionsPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> ClientFunctions.receive(
			AnnouncementFunction.readAll(payload.functions().getList("Functions", Tag.TAG_COMPOUND)),
			payload.canEdit()));
	}
}
