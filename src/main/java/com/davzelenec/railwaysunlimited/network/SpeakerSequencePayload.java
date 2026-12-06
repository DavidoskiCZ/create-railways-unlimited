package com.davzelenec.railwaysunlimited.network;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerSequencer;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: an announcement to play at a speaker, one file after another. {@code paths} and {@code pauses}
 * run in parallel: an empty path is a pause of that many milliseconds.
 */
public record SpeakerSequencePayload(BlockPos pos, int range, List<String> paths, List<Integer> pauses, boolean queue)
	implements CustomPacketPayload {
	public static final Type<SpeakerSequencePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_sequence"));
	public static final StreamCodec<ByteBuf, SpeakerSequencePayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SpeakerSequencePayload::pos,
		ByteBufCodecs.VAR_INT, SpeakerSequencePayload::range,
		ByteBufCodecs.stringUtf8(SoundEntry.MAX_PATH_LENGTH).apply(ByteBufCodecs.list(RulesLimits.MAX_OUTPUT)),
		SpeakerSequencePayload::paths,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(RulesLimits.MAX_OUTPUT)), SpeakerSequencePayload::pauses,
		ByteBufCodecs.BOOL, SpeakerSequencePayload::queue,
		SpeakerSequencePayload::new);

	/** With {@code queue} the announcement waits for the one playing at the speaker, else it replaces it. */
	public static SpeakerSequencePayload of(BlockPos pos, int range, List<Announcer.Item> items, boolean queue) {
		List<String> paths = new ArrayList<>();
		List<Integer> pauses = new ArrayList<>();
		for (Announcer.Item item : items) {
			paths.add(item.path() == null ? "" : item.path());
			pauses.add(item.pauseMillis());
		}
		return new SpeakerSequencePayload(pos, range, paths, pauses, queue);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(SpeakerSequencePayload payload, IPayloadContext context) {
		context.enqueueWork(() -> SpeakerSequencer.play(payload.pos(), payload.range(), payload.paths(),
			payload.pauses(), payload.queue()));
	}
}
