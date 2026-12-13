package com.davzelenec.railwaysunlimited.client.sound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload.Clip;
import com.davzelenec.railwaysunlimited.speaker.Emitter;

import net.minecraft.client.Minecraft;

/**
 * Plays announcements per channel (speaker group or train): the files of each one after another with the pauses
 * between them. A run of announcements is framed by the jingles: the intro before the first, a separator between
 * two queued ones, the outro after the last. An announcement arriving while the outro already plays starts a new
 * run (with its intro) after it. The editor's "Try" replaces everything on the channel.
 */
public final class SpeakerSequencer {
	/** Announcements waiting on one channel; past this the oldest waiting one is dropped. */
	private static final int MAX_WAITING = 8;
	/** Told about each announcement that arrives (the dev test bridge writes them down); null in a normal game. */
	@Nullable
	public static Consumer<SpeakerSequencePayload> listener;

	private enum Kind { INTRO, ANNOUNCEMENT, SEPARATOR, OUTRO }

	private static final class Segment {
		final Kind kind;
		final String channel;
		final List<Emitter> emitters;
		final Clip clip;
		int next;
		@Nullable
		SpeakerSoundInstance playing;
		/** Milliseconds of pause left. */
		long pauseUntil;

		Segment(Kind kind, String channel, List<Emitter> emitters, Clip clip) {
			this.kind = kind;
			this.channel = channel;
			this.emitters = emitters;
			this.clip = clip;
		}

		boolean started() {
			return next > 0 || playing != null;
		}
	}

	/** Per channel: the playing segment first, then the waiting ones. */
	private static final Map<String, List<Segment>> channels = new HashMap<>();

	private SpeakerSequencer() {}

	public static void play(SpeakerSequencePayload p) {
		if (listener != null)
			listener.accept(p);
		String channel = p.channel();
		if (!p.queue())
			stop(channel);
		List<Segment> line = channels.computeIfAbsent(channel, c -> new ArrayList<>());
		Segment last = line.isEmpty() ? null : line.getLast();
		if (last != null && last.kind == Kind.OUTRO && !last.started()) {
			// the run goes on: the separator instead of the outro, which moves after this announcement
			line.removeLast();
			line.add(new Segment(Kind.SEPARATOR, channel, p.emitters(), p.separator()));
		} else
			line.add(new Segment(Kind.INTRO, channel, p.emitters(), p.intro()));
		line.add(new Segment(Kind.ANNOUNCEMENT, channel, p.emitters(), p.announcement()));
		line.add(new Segment(Kind.OUTRO, channel, p.emitters(), p.outro()));
		dropOverflow(line);
		tick();
	}

	/** Keeps at most {@link #MAX_WAITING} announcements waiting, dropping the oldest with its separator. */
	private static void dropOverflow(List<Segment> line) {
		while (line.stream().filter(s -> s.kind == Kind.ANNOUNCEMENT && !s.started()).count() > MAX_WAITING) {
			for (int i = 0; i < line.size(); i++) {
				Segment s = line.get(i);
				if (s.kind != Kind.ANNOUNCEMENT || s.started())
					continue;
				line.remove(i);
				// remove the separator that led to it; if it came right after the intro, the one that follows
				if (i > 0 && line.get(i - 1).kind == Kind.SEPARATOR && !line.get(i - 1).started())
					line.remove(i - 1);
				else if (i < line.size() && line.get(i).kind == Kind.SEPARATOR)
					line.remove(i);
				break;
			}
		}
	}

	/** Channels with an announcement going on (playing or between two files), with its speakers. */
	static Map<String, List<Emitter>> active() {
		Map<String, List<Emitter>> active = new HashMap<>();
		channels.forEach((channel, line) -> {
			if (!line.isEmpty())
				active.put(channel, line.getFirst().emitters);
		});
		return active;
	}

	public static void stop(String channel) {
		List<Segment> line = channels.remove(channel);
		if (line != null && !line.isEmpty() && line.getFirst().playing != null)
			Minecraft.getInstance().getSoundManager().stop(line.getFirst().playing);
	}

	public static void reset() {
		for (String channel : List.copyOf(channels.keySet()))
			stop(channel);
	}

	public static void tick() {
		if (channels.isEmpty())
			return;
		long now = System.currentTimeMillis();
		channels.values().removeIf(line -> {
			while (!line.isEmpty()) {
				if (advance(line.getFirst(), now))
					return false;
				line.removeFirst();
			}
			return true;
		});
	}

	/** Moves on when the current file or pause is over; false when the segment has finished. */
	private static boolean advance(Segment s, long now) {
		var sounds = Minecraft.getInstance().getSoundManager();
		List<String> paths = s.clip.paths();
		List<Integer> pauses = s.clip.pauses();
		while (true) {
			if (s.playing != null && sounds.isActive(s.playing))
				return true;
			s.playing = null;
			if (now < s.pauseUntil)
				return true;
			if (s.next >= paths.size())
				return false;
			int i = s.next++;
			String path = paths.get(i);
			if (path.isEmpty())
				s.pauseUntil = now + (i < pauses.size() ? pauses.get(i) : 0);
			else
				s.playing = SpeakerPlayback.play(path, s.channel, s.emitters);
			if (s.playing != null)
				return true;
		}
	}
}
