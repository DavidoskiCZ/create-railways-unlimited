package com.davzelenec.railwaysunlimited.speaker.sound;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload.Clip;
import com.davzelenec.railwaysunlimited.speaker.Emitter;

/**
 * The announcements of one channel (speaker group or train) and when each of their files starts. A run of
 * announcements is framed by the jingles: the intro before the first, a separator between two queued ones, the
 * outro after the last. An announcement arriving while the outro already plays starts a new run (with its intro)
 * after it.
 * <p>
 * Pauses in a row add up, across the end of one part (intro, announcement, separator, outro) into the next. What
 * they add up to is the gap from the end of the file before them to the start of the next one; a negative sum is an
 * overlap: the next file starts that long before the one before it ends, and both play at once (to skip silence at
 * the end of a recording). The next file never starts before the one before it did. The end of a file is its start
 * plus its length; while its length is not known yet, when the sound engine tells it has stopped (a little late).
 * <p>
 * Plain logic on a clock in milliseconds; {@link Sounds} plays the files (the client's sound engine, or a stand-in
 * in the game tests).
 */
public final class SpeakerChannel<S> {
	/** Announcements waiting on one channel; past this the oldest waiting one is dropped. */
	public static final int MAX_WAITING = 8;

	/** Plays the files of a channel. */
	public interface Sounds<S> {
		/** Starts a file at the speakers; null when it can't be played (not here yet). */
		@Nullable
		S start(String path, List<Emitter> emitters);

		/** Whether a started file is still playing. */
		boolean playing(S sound);

		void stop(S sound);

		/** How long a file plays, in milliseconds; negative while not known (yet). */
		long lengthMillis(String path);
	}

	private enum Kind { INTRO, ANNOUNCEMENT, SEPARATOR, OUTRO }

	private static final class Part {
		final Kind kind;
		final List<Emitter> emitters;
		final Clip clip;
		/** The next item of the clip to play. */
		int next;

		Part(Kind kind, List<Emitter> emitters, Clip clip) {
			this.kind = kind;
			this.emitters = emitters;
			this.clip = clip;
		}

		boolean started() {
			return next > 0;
		}

		boolean done() {
			return next >= clip.paths().size();
		}
	}

	private final Sounds<S> sounds;
	/** The part now playing first, then the waiting ones. */
	private final List<Part> parts = new ArrayList<>();
	/** Files started and maybe still playing (several at once while they overlap). */
	private final List<S> playing = new ArrayList<>();
	private List<Emitter> emitters = List.of();
	/** The file started last: the pauses after it count from its end. */
	@Nullable
	private S last;
	@Nullable
	private String lastPath;
	private long lastStart;
	/** Pauses since the file started last, added up (negative: overlap). */
	private long pending;
	/** When the gap after the last file began (its end), or -1 while it has not. */
	private long gapFrom = -1;

	public SpeakerChannel(Sounds<S> sounds) {
		this.sounds = sounds;
	}

	/** Queues an announcement with the jingles around it. */
	public void add(List<Emitter> emitters, Clip announcement, Clip intro, Clip separator, Clip outro) {
		Part lastPart = parts.isEmpty() ? null : parts.getLast();
		if (lastPart != null && lastPart.kind == Kind.OUTRO && !lastPart.started()) {
			// the run goes on: the separator instead of the outro, which moves after this announcement
			parts.removeLast();
			parts.add(new Part(Kind.SEPARATOR, emitters, separator));
		} else
			parts.add(new Part(Kind.INTRO, emitters, intro));
		parts.add(new Part(Kind.ANNOUNCEMENT, emitters, announcement));
		parts.add(new Part(Kind.OUTRO, emitters, outro));
		dropOverflow();
		if (this.emitters.isEmpty())
			this.emitters = emitters;
	}

	/** Keeps at most {@link #MAX_WAITING} announcements waiting, dropping the oldest with its separator. */
	private void dropOverflow() {
		while (parts.stream().filter(p -> p.kind == Kind.ANNOUNCEMENT && !p.started()).count() > MAX_WAITING) {
			for (int i = 0; i < parts.size(); i++) {
				Part p = parts.get(i);
				if (p.kind != Kind.ANNOUNCEMENT || p.started())
					continue;
				parts.remove(i);
				// remove the separator that led to it; if it came right after the intro, the one that follows
				if (i > 0 && parts.get(i - 1).kind == Kind.SEPARATOR && !parts.get(i - 1).started())
					parts.remove(i - 1);
				else if (i < parts.size() && parts.get(i).kind == Kind.SEPARATOR)
					parts.remove(i);
				break;
			}
		}
	}

	/** The speakers of the part now playing. */
	public List<Emitter> emitters() {
		return emitters;
	}

	/** Starts what is due at {@code now}; false once everything has played (the channel can go). */
	public boolean tick(long now) {
		playing.removeIf(s -> !sounds.playing(s));
		while (true) {
			Part part = parts.isEmpty() ? null : parts.getFirst();
			// a finished part goes, except the last one while its sound plays on: an announcement arriving then
			// follows it with the separator
			if (part != null && part.done() && parts.size() > 1) {
				parts.removeFirst();
				continue;
			}
			if (part == null || part.done())
				return !playing.isEmpty() || !mayStart(now);
			emitters = part.emitters;
			int i = part.next;
			String path = part.clip.paths().get(i);
			if (path.isEmpty()) {
				List<Integer> pauses = part.clip.pauses();
				pending += i < pauses.size() ? pauses.get(i) : 0;
				part.next++;
				continue;
			}
			if (!mayStart(now))
				return true;
			part.next++;
			S sound = sounds.start(path, part.emitters);
			// a file that can't play is left out: the next one starts as if it was not there
			if (sound == null)
				continue;
			pending = 0;
			gapFrom = -1;
			playing.add(sound);
			last = sound;
			lastPath = path;
			lastStart = now;
		}
	}

	private boolean lastPlaying() {
		return last != null && playing.contains(last) && sounds.playing(last);
	}

	/**
	 * Whether the next file may start: the pauses since the last file are over, or the overlap has come. Counted
	 * from the last file's start and length when known: the sound engine tells that a file has stopped a little
	 * after it really ended, which would make every pause longer.
	 */
	private boolean mayStart(long now) {
		boolean lastPlaying = lastPlaying();
		long length = last == null ? -1 : sounds.lengthMillis(lastPath);
		if (length >= 0) {
			if (now >= Math.max(lastStart, lastStart + length + pending))
				return true;
			if (lastPlaying)
				return false;
			// it stopped sooner than its length says (stopped, or could not be played to its end): the pauses count
			// from then
		}
		if (pending < 0)
			return !lastPlaying;
		return gapOver(now, lastPlaying);
	}

	/** Whether the last file has ended (as far as the sound engine tells) and the pauses after it have passed. */
	private boolean gapOver(long now, boolean lastPlaying) {
		if (lastPlaying)
			return false;
		if (pending <= 0)
			return true;
		if (gapFrom < 0)
			gapFrom = now;
		return now >= gapFrom + pending;
	}

	/** Stops all of it. */
	public void stop() {
		for (S sound : playing)
			sounds.stop(sound);
		playing.clear();
		parts.clear();
	}

	/** All paths queued, for getting their lengths ready. */
	public static List<String> paths(Clip... clips) {
		List<String> paths = new ArrayList<>();
		for (Clip clip : clips)
			for (String path : clip.paths())
				if (!path.isEmpty())
					paths.add(path);
		return paths;
	}
}
