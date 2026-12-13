package com.davzelenec.railwaysunlimited.network;

import java.util.UUID;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.SpeedLimitHud;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: the speed limit (km/h, 0 for none) the train the player drives by hand is under, for its speed
 * gauge. Sent again every second while the player drives.
 */
public record SpeedLimitHudPayload(UUID train, int limit) implements CustomPacketPayload {
	public static final Type<SpeedLimitHudPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speed_limit_hud"));
	public static final StreamCodec<ByteBuf, SpeedLimitHudPayload> STREAM_CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, SpeedLimitHudPayload::train,
		ByteBufCodecs.VAR_INT, SpeedLimitHudPayload::limit,
		SpeedLimitHudPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SpeedLimitHudPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> SpeedLimitHud.receive(payload.train(), payload.limit()));
	}
}
