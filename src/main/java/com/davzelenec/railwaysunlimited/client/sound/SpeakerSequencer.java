package com.davzelenec.railwaysunlimited.client.sound;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * Plays announcements: the files of one announcement one after another, with the pauses between them. Announcements
 * arriving while one plays at the same speaker wait in a short queue; the editor's "Try" replaces everything.
 */
public final class SpeakerSequencer {
	/** Announcements waiting at one speaker; past this the oldest waiting one is dropped. */
	private static final int MAX_WAITING = 8;

	private static final class Sequence {
		final BlockPos pos;
		final int range;
		final List<String> paths;
		final List<Integer> pauses;
		int next;
		@Nullable
		SpeakerSoundInstance playing;
		/** Milliseconds of pause left. */
		long pauseUntil;

		Sequence(BlockPos pos, int range, List<String> paths, List<Integer> pauses) {
			this.pos = pos;
			this.range = range;
			this.paths = paths;
			this.pauses = pauses;
		}
	}

	/** Per speaker: the playing announcement first, then the waiting ones. */
	private static final Map<BlockPos, Deque<Sequence>> speakers = new HashMap<>();

	private SpeakerSequencer() {}

	public static void play(BlockPos pos, int range, List<String> paths, List<Integer> pauses, boolean queue) {
		if (!queue)
			stop(pos);
		Deque<Sequence> line = speakers.computeIfAbsent(pos, p -> new ArrayDeque<>());
		line.addLast(new Sequence(pos, range, paths, pauses));
		while (line.size() > MAX_WAITING + 1) {
			// keep the playing one, drop the oldest waiting
			Sequence current = line.pollFirst();
			line.pollFirst();
			line.addFirst(current);
		}
		tick();
	}

	public static void stop(BlockPos pos) {
		Deque<Sequence> line = speakers.remove(pos);
		if (line != null && !line.isEmpty() && line.peekFirst().playing != null)
			Minecraft.getInstance().getSoundManager().stop(line.peekFirst().playing);
	}

	public static void reset() {
		for (BlockPos pos : List.copyOf(speakers.keySet()))
			stop(pos);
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
				s.playing = SpeakerPlayback.playAt(s.pos, path, s.range);
			if (s.playing != null)
				return true;
		}
	}
}
