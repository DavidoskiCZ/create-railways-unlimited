package com.davzelenec.railwaysunlimited.client.sound;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.Emitter;

import net.minecraft.client.Minecraft;

/**
 * Plays announcements: the files of one announcement one after another, with the pauses between them. Announcements
 * arriving while one plays on the same channel (speaker group or train) wait in a short queue; the editor's "Try" replaces everything.
 */
public final class SpeakerSequencer {
	/** Announcements waiting at one speaker; past this the oldest waiting one is dropped. */
	private static final int MAX_WAITING = 8;

	private static final class Sequence {
		final List<Emitter> emitters;
		final List<String> paths;
		final List<Integer> pauses;
		int next;
		@Nullable
		SpeakerSoundInstance playing;
		/** Milliseconds of pause left. */
		long pauseUntil;

		Sequence(List<Emitter> emitters, List<String> paths, List<Integer> pauses) {
			this.emitters = emitters;
			this.paths = paths;
			this.pauses = pauses;
		}
	}

	/** Per channel (speaker group or train): the playing announcement first, then the waiting ones. */
	private static final Map<String, Deque<Sequence>> speakers = new HashMap<>();

	private SpeakerSequencer() {}

	public static void play(String channel, List<Emitter> emitters, List<String> paths, List<Integer> pauses,
		boolean queue) {
		if (!queue)
			stop(channel);
		Deque<Sequence> line = speakers.computeIfAbsent(channel, c -> new ArrayDeque<>());
		line.addLast(new Sequence(emitters, paths, pauses));
		while (line.size() > MAX_WAITING + 1) {
			// keep the playing one, drop the oldest waiting
			Sequence current = line.pollFirst();
			line.pollFirst();
			line.addFirst(current);
		}
		tick();
	}

	public static void stop(String channel) {
		Deque<Sequence> line = speakers.remove(channel);
		if (line != null && !line.isEmpty() && line.peekFirst().playing != null)
			Minecraft.getInstance().getSoundManager().stop(line.peekFirst().playing);
	}

	public static void reset() {
		for (String channel : List.copyOf(speakers.keySet()))
			stop(channel);
	}

	public static void tick() {
		if (speakers.isEmpty())
			return;
		long now = System.currentTimeMillis();
		speakers.values().removeIf(line -> {
			while (!line.isEmpty()) {
				if (advance(line.peekFirst(), now))
					return false;
				line.pollFirst();
			}
			return true;
		});
	}

	/** Moves on when the current file or pause is over; false when the announcement has finished. */
	private static boolean advance(Sequence s, long now) {
		var sounds = Minecraft.getInstance().getSoundManager();
		while (true) {
			if (s.playing != null && sounds.isActive(s.playing))
				return true;
			s.playing = null;
			if (now < s.pauseUntil)
				return true;
			if (s.next >= s.paths.size())
				return false;
			int i = s.next++;
			String path = s.paths.get(i);
			if (path.isEmpty())
				s.pauseUntil = now + (i < s.pauses.size() ? s.pauses.get(i) : 0);
			else
				s.playing = SpeakerPlayback.play(path, s.emitters);
			if (s.playing != null)
				return true;
		}
	}
}
