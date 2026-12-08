package com.davzelenec.railwaysunlimited.network;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.Broadcast;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.SpeakerTarget;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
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
public record SpeakerRulesPayload(SpeakerRef ref, CompoundTag rules, CompoundTag examples, boolean play)
	implements CustomPacketPayload {
	public static final Type<SpeakerRulesPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_rules"));
	public static final StreamCodec<ByteBuf, SpeakerRulesPayload> STREAM_CODEC = StreamCodec.composite(
		SpeakerRef.STREAM_CODEC, SpeakerRulesPayload::ref,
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
			if (!(context.player() instanceof ServerPlayer player))
				return;
			if (!SpeakerPermissions.canEdit(player)) {
				PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.speaker.no_permission"));
				return;
			}
			SpeakerTarget speaker = SpeakerTarget.find(player, payload.ref());
			if (speaker == null)
				return;
			List<Rule> rules = Rule.readAll(payload.rules().getList("Rules", Tag.TAG_COMPOUND));
			Jingles jingles = Jingles.readFrom(payload.rules());
			if (!payload.play()) {
				speaker.saveRules(player, rules, jingles);
				SpeakerTarget.changed(player, speaker);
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
			// a rule is tried with the editor's jingles around it; a jingle alone comes without "Jingles"
			Announcer announcer = announcer(player, speaker, payload.examples()).traced();
			Broadcast.Announcement announcement = Broadcast.Announcement.of(announcer, rules.getFirst(),
				announcer(player, speaker, payload.examples()), jingles);
			PacketDistributor.sendToPlayer(player, TracePayload.of(announcer.trace()));
			if (announcement.items().isEmpty()) {
				PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.nothing_to_play"));
				return;
			}
			Broadcast.send(speaker.channel(), speaker.sources(), announcement, false);
			long sounds = announcement.items().stream().filter(item -> item.path() != null).count();
			PacketDistributor.sendToPlayer(player, new EditorMessagePayload("railways_unlimited.rules.playing",
				String.valueOf(sounds), false));
		});
	}

	/** Example values typed in the editor win over what the speaker (or its train) knows right now. */
	private static Announcer announcer(ServerPlayer player, SpeakerTarget speaker, CompoundTag examples) {
		Map<Variable, String> values = new HashMap<>();
		for (Variable v : Variable.values()) {
			String example = examples.getString(v.key);
			if (!example.isEmpty())
				values.put(v, example.length() > 256 ? example.substring(0, 256) : example);
		}
		speaker.values().forEach(values::putIfAbsent);
		Set<String> files = new HashSet<>();
		for (SoundEntry entry : ServerSoundLibrary.entries())
			files.add(entry.path());
		return new Announcer(values, FunctionLibrary.get(player.server).functions(), files,
			RUServerConfig.pausePresets());
	}
}
