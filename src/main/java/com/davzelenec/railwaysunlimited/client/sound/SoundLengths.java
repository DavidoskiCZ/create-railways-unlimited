package com.davzelenec.railwaysunlimited.client.sound;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.Util;

/**
 * How long the sound files play, for overlapping one with the next: measured once per file content (decoding the
 * whole file) in the background, as soon as an announcement with it arrives.
 */
public final class SoundLengths {
	/** By file content (hash): milliseconds, or -1 when the file could not be read. */
	private static final Map<String, Long> lengths = new ConcurrentHashMap<>();

	private SoundLengths() {}

	/** The length of a file in milliseconds; negative while not known (it is measured then). */
	public static long millis(String path) {
		SoundEntry entry = ClientSoundCache.byPath(path);
		if (entry == null)
			return -1;
		Long length = lengths.get(entry.hash());
		if (length != null)
			return length;
		measure(entry);
		return -1;
	}

	/** Starts measuring the files not measured yet. */
	public static void prepare(Collection<String> paths) {
		for (String path : paths)
			millis(path);
	}

	private static void measure(SoundEntry entry) {
		Path file = ClientSoundCache.file(entry);
		// a file still downloading is measured when asked for again
		if (file == null || lengths.putIfAbsent(entry.hash(), -2L) != null)
			return;
		Util.backgroundExecutor().execute(() -> {
			long length;
			try {
				length = AudioDecoders.lengthMillis(file);
			} catch (Exception e) {
				RailwaysUnlimited.LOGGER.warn("Can't measure the length of speaker sound {}: {}", entry.path(),
					e.toString());
				length = -1;
			}
			lengths.put(entry.hash(), length);
		});
	}
}
