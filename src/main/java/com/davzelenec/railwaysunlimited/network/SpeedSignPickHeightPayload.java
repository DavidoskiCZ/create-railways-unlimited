package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: a speed sign was put up for the player (lined up): pick how tall its post is. */
public record SpeedSignPickHeightPayload(BlockPos pos) implements CustomPacketPayload {
	public static final Type<SpeedSignPickHeightPayload> TYPE =
		new Type<>(RailwaysUnlimited.asResource("speed_sign_pick_height"));
	public static final StreamCodec<ByteBuf, SpeedSignPickHeightPayload> STREAM_CODEC =
		BlockPos.STREAM_CODEC.map(SpeedSignPickHeightPayload::new, SpeedSignPickHeightPayload::pos);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SpeedSignPickHeightPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> com.davzelenec.railwaysunlimited.client.SpeedSignScreen.pickHeight(payload.pos()));
	}
}
