package com.davzelenec.railwaysunlimited.network;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerGroups;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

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
 * Client to server from the rules editor. Without {@code play}: saves the rules for the speaker's group. With
 * {@code play}: plays the first rule in the tag right away (unsaved edits included), with example values for what
 * only a train would know.
 */
public record SpeakerRulesPayload(BlockPos pos, CompoundTag rules, CompoundTag examples, boolean play)
	implements CustomPacketPayload {
	public static final Type<SpeakerRulesPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_rules"));
	public static final StreamCodec<ByteBuf, SpeakerRulesPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SpeakerRulesPayload::pos,
		ByteBufCodecs.COMPOUND_TAG, SpeakerRulesPayload::rules,
		ByteBufCodecs.COMPOUND_TAG, SpeakerRulesPayload::examples,
		ByteBufCodecs.BOOL, SpeakerRulesPayload::play,
		SpeakerRulesPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SpeakerRulesPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player)
				|| !player.canInteractWithBlock(payload.pos(), 8)
				|| !(player.level().getBlockEntity(payload.pos()) instanceof SpeakerBlockEntity speaker))
				return;
			List<Rule> rules = Rule.readAll(payload.rules().getList("Rules", Tag.TAG_COMPOUND));
			if (!payload.play()) {
				SpeakerGroups.save(player.server, speaker, rules);
				PacketDistributor.sendToPlayer(player, new EditorMessagePayload("railways_unlimited.rules.saved",
					String.valueOf(rules.size()), false));
				return;
			}
			if (rules.isEmpty())
				return;
			if (rules.getFirst().steps.isEmpty()) {
				PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.no_steps_to_play"));
				return;
			}
			List<Announcer.Item> items = announce(player, speaker, rules.getFirst(), payload.examples());
			if (items.isEmpty()) {
				PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.nothing_to_play"));
				return;
			}
			SpeakerSequencePayload sequence = SpeakerSequencePayload.of(payload.pos(), speaker.range(), items, false);
			double range = speaker.range();
			for (ServerPlayer listener : player.serverLevel().players())
				if (listener.distanceToSqr(payload.pos().getCenter()) <= range * range)
					PacketDistributor.sendToPlayer(listener, sequence);
			long sounds = items.stream().filter(item -> item.path() != null).count();
			PacketDistributor.sendToPlayer(player, new EditorMessagePayload("railways_unlimited.rules.playing",
				String.valueOf(sounds), false));
		});
	}

	private static List<Announcer.Item> announce(ServerPlayer player, SpeakerBlockEntity speaker, Rule rule,
		CompoundTag examples) {
		Map<Variable, String> values = new HashMap<>();
		for (Variable v : Variable.values()) {
			String example = examples.getString(v.key);
			if (!example.isEmpty())
				values.put(v, example.length() > 256 ? example.substring(0, 256) : example);
		}
		if (!speaker.links().isEmpty()) {
			SpeakerBlockEntity.Link first = speaker.links().getFirst();
			String name = speaker.stationName(first.station());
			if (name != null)
				values.putIfAbsent(Variable.STATION_NAME, name);
			if (first.platform() > 0)
				values.putIfAbsent(Variable.PLATFORM, String.valueOf(first.platform()));
		}
		Set<String> files = new HashSet<>();
		for (SoundEntry entry : ServerSoundLibrary.entries())
			files.add(entry.path());
		return new Announcer(values, FunctionLibrary.get(player.server).functions(), files,
			RUServerConfig.pausePresets()).announce(rule);
	}
}
