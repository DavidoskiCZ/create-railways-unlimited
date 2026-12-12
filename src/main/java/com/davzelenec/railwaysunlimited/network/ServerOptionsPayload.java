package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.ServerOptionsScreen;
import com.davzelenec.railwaysunlimited.config.ServerOptions;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server options screen. Server to client (empty): open it, after {@code /railways_unlimited options}. Client to
 * server: the changed options, {@code key -> value as text}.
 */
public record ServerOptionsPayload(CompoundTag changes) implements CustomPacketPayload {
	public static final Type<ServerOptionsPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("server_options"));
	public static final StreamCodec<ByteBuf, ServerOptionsPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.COMPOUND_TAG, ServerOptionsPayload::changes,
		ServerOptionsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(ServerOptionsPayload payload, IPayloadContext context) {
		context.enqueueWork(ServerOptionsScreen::open);
	}

	public static void handleOnServer(ServerOptionsPayload payload, IPayloadContext context) {
		if (context.player() instanceof ServerPlayer player)
			context.enqueueWork(() -> ServerOptions.apply(player, payload.changes()));
	}
}
