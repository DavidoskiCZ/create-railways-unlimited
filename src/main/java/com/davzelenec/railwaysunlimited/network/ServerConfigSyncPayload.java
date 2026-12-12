package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.ServerOptions;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: the server config file after an operator changed it in game. */
public record ServerConfigSyncPayload(byte[] contents) implements CustomPacketPayload {
	public static final Type<ServerConfigSyncPayload> TYPE =
		new Type<>(RailwaysUnlimited.asResource("server_config_sync"));
	public static final StreamCodec<ByteBuf, ServerConfigSyncPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.byteArray(64 * 1024), ServerConfigSyncPayload::contents,
		ServerConfigSyncPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(ServerConfigSyncPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			// in single player the client shares the server's config, which is already changed
			if (!Minecraft.getInstance().isLocalServer())
				ServerOptions.receive(payload.contents());
		});
	}
}
