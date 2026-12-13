package com.davzelenec.railwaysunlimited.client.sound;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.sound.PausableClock;
import com.davzelenec.railwaysunlimited.speaker.sound.SpeakerChannel;

import net.minecraft.client.Minecraft;

/**
 * Plays announcements per channel (speaker group or train), see {@link SpeakerChannel} for the order and timing of
 * the files. The editor's "Try" replaces everything on the channel. While a single player game is paused nothing
 * moves on (see {@link PausableClock}).
 */
public final class SpeakerSequencer {
	/** Told about each announcement that arrives (the dev test bridge writes them down); null in a normal game. */
	@Nullable
	public static Consumer<SpeakerSequencePayload> listener;
	/** Told about each file as it starts playing (the dev test bridge checks the timing); null in a normal game. */
	@Nullable
	public static Consumer<String> startListener;

	private static final Map<String, SpeakerChannel<SpeakerSoundInstance>> channels = new HashMap<>();
	/** What the channels count in: stands still while the game is paused. */
	private static final PausableClock clock = new PausableClock();

	private SpeakerSequencer() {}

	/** Plays the files of one channel with the client's sound engine. */
	private static SpeakerChannel.Sounds<SpeakerSoundInstance> sounds(String channel) {
		return new SpeakerChannel.Sounds<>() {
			@Override
			@Nullable
			public SpeakerSoundInstance start(String path, List<Emitter> emitters) {
				SpeakerSoundInstance sound = SpeakerPlayback.play(path, channel, emitters);
				if (sound != null && startListener != null)
					startListener.accept(path);
				return sound;
			}

			@Override
			public boolean playing(SpeakerSoundInstance sound) {
				return Minecraft.getInstance().getSoundManager().isActive(sound);
			}

			@Override
			public void stop(SpeakerSoundInstance sound) {
				Minecraft.getInstance().getSoundManager().stop(sound);
			}

			@Override
			public long lengthMillis(String path) {
				return SoundLengths.millis(path);
			}
		};
	}

	public static void play(SpeakerSequencePayload p) {
		if (listener != null)
			listener.accept(p);
		String channel = p.channel();
		if (!p.queue())
			stop(channel);
		SoundLengths.prepare(SpeakerChannel.paths(p.intro(), p.announcement(), p.separator(), p.outro()));
		channels.computeIfAbsent(channel, c -> new SpeakerChannel<>(sounds(c)))
			.add(p.emitters(), p.announcement(), p.intro(), p.separator(), p.outro());
		tick();
	}

	/** Channels with an announcement going on (playing or between two files), with its speakers. */
	static Map<String, List<Emitter>> active() {
		Map<String, List<Emitter>> active = new HashMap<>();
		channels.forEach((channel, line) -> active.put(channel, line.emitters()));
		return active;
	}

	public static void stop(String channel) {
		SpeakerChannel<SpeakerSoundInstance> line = channels.remove(channel);
		if (line != null)
			line.stop();
	}

	public static void reset() {
		for (String channel : List.copyOf(channels.keySet()))
			stop(channel);
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		boolean paused = mc.isPaused();
		long now = clock.now(System.currentTimeMillis(), paused);
		// a paused single player game holds the announcements too: nothing starts until it goes on
		if (channels.isEmpty() || paused)
			return;
		channels.values().removeIf(line -> !line.tick(now));
	}
}
