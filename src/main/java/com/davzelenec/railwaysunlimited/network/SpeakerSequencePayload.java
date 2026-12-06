package com.davzelenec.railwaysunlimited.network;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerSequencer;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: an announcement to play, one file after another, heard from the given speakers (each player
 * hears it once, from the loudest one). {@code channel} names the group or train: announcements on one channel
 * queue up. {@code paths} and {@code pauses} run in parallel: an empty path is a pause of that many milliseconds.
 */
public record SpeakerSequencePayload(String channel, List<Emitter> emitters, List<String> paths,
	List<Integer> pauses, boolean queue) implements CustomPacketPayload {
	public static final int MAX_EMITTERS = 256;
	public static final Type<SpeakerSequencePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_sequence"));
	public static final StreamCodec<ByteBuf, SpeakerSequencePayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(1024), SpeakerSequencePayload::channel,
		Emitter.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_EMITTERS)), SpeakerSequencePayload::emitters,
		ByteBufCodecs.stringUtf8(SoundEntry.MAX_PATH_LENGTH).apply(ByteBufCodecs.list(RulesLimits.MAX_OUTPUT)),
		SpeakerSequencePayload::paths,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(RulesLimits.MAX_OUTPUT)), SpeakerSequencePayload::pauses,
		ByteBufCodecs.BOOL, SpeakerSequencePayload::queue,
		SpeakerSequencePayload::new);

	/** With {@code queue} the announcement waits for the one playing on its channel, else it replaces it. */
	public static SpeakerSequencePayload of(String channel, List<Emitter> emitters, List<Announcer.Item> items,
		boolean queue) {
		List<String> paths = new ArrayList<>();
		List<Integer> pauses = new ArrayList<>();
		for (Announcer.Item item : items) {
			paths.add(item.path() == null ? "" : item.path());
			pauses.add(item.pauseMillis());
		}
		List<Emitter> limited = emitters.size() > MAX_EMITTERS ? emitters.subList(0, MAX_EMITTERS) : emitters;
		return new SpeakerSequencePayload(channel, List.copyOf(limited), paths, pauses, queue);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SpeakerSequencePayload payload, IPayloadContext context) {
		context.enqueueWork(() -> SpeakerSequencer.play(payload.channel(), payload.emitters(), payload.paths(),
			payload.pauses(), payload.queue()));
	}
}
