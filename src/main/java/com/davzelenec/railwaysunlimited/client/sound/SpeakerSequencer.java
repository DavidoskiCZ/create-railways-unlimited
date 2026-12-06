package com.davzelenec.railwaysunlimited.client.sound;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * Plays announcements: the files of one announcement one after another, with the pauses between them. A new
 * announcement at the same speaker replaces the one playing there.
 */
public final class SpeakerSequencer {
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

	private static final Map<BlockPos, Sequence> playing = new HashMap<>();

	private SpeakerSequencer() {}

	public static void play(BlockPos pos, int range, List<String> paths, List<Integer> pauses) {
		stop(pos);
		playing.put(pos, new Sequence(pos, range, paths, pauses));
		tick();
	}

	public static void stop(BlockPos pos) {
		Sequence old = playing.remove(pos);
		if (old != null && old.playing != null)
			Minecraft.getInstance().getSoundManager().stop(old.playing);
	}

	public static void reset() {
		for (BlockPos pos : List.copyOf(playing.keySet()))
			stop(pos);
	}

	public static void tick() {
		if (playing.isEmpty())
			return;
		long now = System.currentTimeMillis();
		playing.values().removeIf(sequence -> !advance(sequence, now));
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
