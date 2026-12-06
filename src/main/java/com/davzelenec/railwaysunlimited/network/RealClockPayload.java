package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.compat.RealClock;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: whether Navigator's clock follows the server's real time, and its offset to the day time. */
public record RealClockPayload(boolean active, long offset) implements CustomPacketPayload {
	public static final Type<RealClockPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("real_clock"));
	public static final StreamCodec<ByteBuf, RealClockPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, RealClockPayload::active,
		ByteBufCodecs.VAR_LONG, RealClockPayload::offset,
		RealClockPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(RealClockPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> RealClock.set(payload.active(), Math.floorMod(payload.offset(), RealClock.TICKS_PER_DAY)));
	}
}
