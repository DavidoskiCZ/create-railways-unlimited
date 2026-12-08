package com.davzelenec.railwaysunlimited.network;

import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.RulesEditing;
import com.davzelenec.railwaysunlimited.speaker.SpeakerTarget;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: settings copied from one speaker, pasted onto another. The flags say which parts the player
 * wants; the server checks the stations like when they are picked by hand.
 */
public record SpeakerPastePayload(SpeakerRef ref, boolean pasteRules, boolean pasteRange, boolean pasteStations,
	boolean pastePlatforms, int range, List<BlockPos> stations, List<Integer> platforms, CompoundTag rules)
	implements CustomPacketPayload {
	public static final Type<SpeakerPastePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_paste"));
	private static final StreamCodec<ByteBuf, Integer> FLAGS = ByteBufCodecs.VAR_INT;
	public static final StreamCodec<ByteBuf, SpeakerPastePayload> STREAM_CODEC = StreamCodec.composite(
		SpeakerRef.STREAM_CODEC, SpeakerPastePayload::ref,
		FLAGS, SpeakerPastePayload::flags,
		ByteBufCodecs.VAR_INT, SpeakerPastePayload::range,
		BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(64)), SpeakerPastePayload::stations,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), SpeakerPastePayload::platforms,
		ByteBufCodecs.COMPOUND_TAG, SpeakerPastePayload::rules,
		SpeakerPastePayload::fromFlags);

	private int flags() {
		return (pasteRules ? 1 : 0) | (pasteRange ? 2 : 0) | (pasteStations ? 4 : 0) | (pastePlatforms ? 8 : 0);
	}

	private static SpeakerPastePayload fromFlags(SpeakerRef pos, int flags, int range, List<BlockPos> stations,
		List<Integer> platforms, CompoundTag rules) {
		return new SpeakerPastePayload(pos, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0,
			range, stations, platforms, rules);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SpeakerPastePayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player))
				return;
			if (!SpeakerPermissions.canEdit(player)) {
				PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.speaker.no_permission"));
				return;
			}
			SpeakerTarget speaker = SpeakerTarget.find(player, payload.ref());
			if (speaker == null)
				return;
			// stations first: the rules then go to the group of the new stations
			int rejected = speaker.paste(payload.pasteRange() ? payload.range() : null,
				payload.pasteStations() ? payload.stations() : null,
				payload.pasteStations() && payload.pastePlatforms()
					? SpeakerSettingsPayload.platforms(payload.stations(), payload.platforms()) : null);
			if (payload.pasteRules())
				speaker.saveRules(player, Rule.readAll(payload.rules().getList("Rules", Tag.TAG_COMPOUND)),
					Jingles.readFrom(payload.rules()));
			SpeakerTarget.changed(player, speaker);
			RulesEditing.changed(player.server, speaker.channel());
			PacketDistributor.sendToPlayer(player, rejected > 0
				? new EditorMessagePayload("railways_unlimited.speaker.pasted_some", String.valueOf(rejected), true)
				: new EditorMessagePayload("railways_unlimited.speaker.pasted", "", false));
		});
	}
}
