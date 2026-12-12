package com.davzelenec.railwaysunlimited.client.sound;

import java.nio.file.Path;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.client.Minecraft;

/** Starts sounds of the server's library on this client. */
public final class SpeakerPlayback {
	@Nullable
	private static SpeakerSoundInstance preview;

	private SpeakerPlayback() {}

	/** Starts the file at the speakers; null when it is not cached (yet). */
	@Nullable
	public static SpeakerSoundInstance play(String path, String channel, List<Emitter> emitters) {
		Path file = cachedFile(path);
		if (file == null)
			return null;
		SpeakerSoundInstance sound = SpeakerSoundInstance.from(path, file, channel, emitters);
		Minecraft.getInstance().getSoundManager().play(sound);
		return sound;
	}

	/** Plays a file in the player's ears, stopping the previous preview. */
	public static void preview(String path) {
		stopPreview();
		Path file = cachedFile(path);
		if (file == null)
			return;
		preview = SpeakerSoundInstance.preview(path, file);
		Minecraft.getInstance().getSoundManager().play(preview);
	}

	public static void stopPreview() {
		if (preview != null)
			Minecraft.getInstance().getSoundManager().stop(preview);
		preview = null;
	}

	@Nullable
	private static Path cachedFile(String path) {
		SoundEntry entry = ClientSoundCache.byPath(path);
		Path file = entry == null ? null : ClientSoundCache.file(entry);
		if (file == null)
			RailwaysUnlimited.LOGGER.debug("Speaker sound {} is not available (yet)", path);
		return file;
	}
}
