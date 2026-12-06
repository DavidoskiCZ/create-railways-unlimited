package com.davzelenec.railwaysunlimited.network;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.SpeakerTarget;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: settings from the speaker screen (range, platform number of each linked station). */
public record SpeakerSettingsPayload(SpeakerRef ref, int range, List<BlockPos> stations, List<Integer> platforms)
	implements CustomPacketPayload {
	public static final Type<SpeakerSettingsPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_settings"));
	public static final StreamCodec<ByteBuf, SpeakerSettingsPayload> STREAM_CODEC = StreamCodec.composite(
		SpeakerRef.STREAM_CODEC, SpeakerSettingsPayload::ref,
		ByteBufCodecs.VAR_INT, SpeakerSettingsPayload::range,
		BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(64)), SpeakerSettingsPayload::stations,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), SpeakerSettingsPayload::platforms,
		SpeakerSettingsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SpeakerSettingsPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player) || !SpeakerPermissions.canEdit(player))
				return;
			SpeakerTarget target = SpeakerTarget.find(player, payload.ref());
			if (target == null)
				return;
			target.applySettings(payload.range(), platforms(payload.stations(), payload.platforms()));
			SpeakerTarget.changed(player, target);
		});
	}

	static Map<BlockPos, Integer> platforms(List<BlockPos> stations, List<Integer> numbers) {
		Map<BlockPos, Integer> platforms = new HashMap<>();
		for (int i = 0; i < Math.min(stations.size(), numbers.size()); i++)
			platforms.put(stations.get(i), numbers.get(i));
		return platforms;
	}
}
