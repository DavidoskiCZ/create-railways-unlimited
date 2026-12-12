package com.davzelenec.railwaysunlimited.network;

import java.util.HashMap;
import java.util.Map;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: new volumes (in percent) of sound files, by path. Only operators (in single player the owner)
 * may change them, as with shared functions: the library belongs to the whole server.
 */
public record SoundVolumesPayload(Map<String, Integer> volumes) implements CustomPacketPayload {
	public static final Type<SoundVolumesPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("sound_volumes"));
	public static final StreamCodec<ByteBuf, SoundVolumesPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.map(HashMap::new, ByteBufCodecs.stringUtf8(SoundEntry.MAX_PATH_LENGTH), ByteBufCodecs.VAR_INT,
			SoundIndexPayload.MAX_ENTRIES),
		SoundVolumesPayload::volumes,
		SoundVolumesPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SoundVolumesPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player))
				return;
			if (!FunctionLibrary.canEdit(player)) {
				player.sendSystemMessage(Component.translatable("railways_unlimited.sound_volumes.no_permission")
					.withStyle(ChatFormatting.RED));
				return;
			}
			int changed = ServerSoundLibrary.setVolumes(payload.volumes(), player.server);
			if (changed > 0)
				RailwaysUnlimited.LOGGER.info("{} changed the volume of {} speaker sounds",
					player.getGameProfile().getName(), changed);
		});
	}
}
