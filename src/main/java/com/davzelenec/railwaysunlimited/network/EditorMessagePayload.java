package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.rules.EditorMessages;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: a short message for the announcement editor (shown inside its screens, where the action bar
 * would be hidden behind the blurred background). {@code key} is a translation key of this mod, {@code arg} its
 * single argument.
 */
public record EditorMessagePayload(String key, String arg, boolean error) implements CustomPacketPayload {
	public static final Type<EditorMessagePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("editor_message"));
	public static final StreamCodec<ByteBuf, EditorMessagePayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(128), EditorMessagePayload::key,
		ByteBufCodecs.stringUtf8(256), EditorMessagePayload::arg,
		ByteBufCodecs.BOOL, EditorMessagePayload::error,
		EditorMessagePayload::new);

	public static EditorMessagePayload error(String key) {
		return new EditorMessagePayload(key, "", true);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(EditorMessagePayload payload, IPayloadContext context) {
		// only keys of this mod: the server cannot make the client show arbitrary translations
		if (!payload.key().startsWith("railways_unlimited."))
			return;
		context.enqueueWork(() -> EditorMessages.show(payload.key(), payload.arg(), payload.error()));
	}
}
