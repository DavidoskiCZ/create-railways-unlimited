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
 * Server to client: an announcement to play, heard from the given speakers (each player hears it once, from the
 * loudest one), with the jingles of its group or train. {@code channel} names the group or train: announcements on
 * one channel queue up, the intro before the first of a run, the separator between two, the outro after the last.
 */
public record SpeakerSequencePayload(String channel, List<Emitter> emitters, Clip announcement, Clip intro,
	Clip separator, Clip outro, boolean queue) implements CustomPacketPayload {
	public static final int MAX_EMITTERS = 256;

	/** Files one after another; an empty path is a pause of that many milliseconds (negative: an overlap). */
	public record Clip(List<String> paths, List<Integer> pauses) {
		public static final Clip EMPTY = new Clip(List.of(), List.of());
		public static final StreamCodec<ByteBuf, Clip> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(SoundEntry.MAX_PATH_LENGTH).apply(ByteBufCodecs.list(RulesLimits.MAX_OUTPUT)),
			Clip::paths,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(RulesLimits.MAX_OUTPUT)), Clip::pauses,
			Clip::new);

		public static Clip of(List<Announcer.Item> items) {
			List<String> paths = new ArrayList<>();
			List<Integer> pauses = new ArrayList<>();
			for (Announcer.Item item : items) {
				paths.add(item.path() == null ? "" : item.path());
				pauses.add(item.pauseMillis());
			}
			return new Clip(paths, pauses);
		}

		public boolean isEmpty() {
			return paths.isEmpty();
		}
	}

	public static final Type<SpeakerSequencePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_sequence"));
	private static final StreamCodec<ByteBuf, List<Emitter>> EMITTERS =
		Emitter.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_EMITTERS));
	public static final StreamCodec<ByteBuf, SpeakerSequencePayload> STREAM_CODEC = StreamCodec.of(
		(buf, p) -> {
			ByteBufCodecs.stringUtf8(1024).encode(buf, p.channel());
			EMITTERS.encode(buf, p.emitters());
			Clip.STREAM_CODEC.encode(buf, p.announcement());
			Clip.STREAM_CODEC.encode(buf, p.intro());
			Clip.STREAM_CODEC.encode(buf, p.separator());
			Clip.STREAM_CODEC.encode(buf, p.outro());
			ByteBufCodecs.BOOL.encode(buf, p.queue());
		},
		buf -> new SpeakerSequencePayload(ByteBufCodecs.stringUtf8(1024).decode(buf), EMITTERS.decode(buf),
			Clip.STREAM_CODEC.decode(buf), Clip.STREAM_CODEC.decode(buf), Clip.STREAM_CODEC.decode(buf),
			Clip.STREAM_CODEC.decode(buf), ByteBufCodecs.BOOL.decode(buf)));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SpeakerSequencePayload payload, IPayloadContext context) {
		context.enqueueWork(() -> SpeakerSequencer.play(payload));
	}
}
