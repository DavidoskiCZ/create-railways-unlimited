package com.davzelenec.railwaysunlimited.client.sound;

import java.nio.file.Path;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Starts sounds of the server's library on this client. */
public final class SpeakerPlayback {
	@Nullable
	private static SpeakerSoundInstance preview;

	private SpeakerPlayback() {}

	public static void playAt(BlockPos pos, String path, int range) {
		Path file = cachedFile(path);
		if (file != null)
			Minecraft.getInstance().getSoundManager().play(
				SpeakerSoundInstance.at(file, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, range));
	}

	/** Plays a file in the player's ears, stopping the previous preview. */
	public static void preview(String path) {
		stopPreview();
		Path file = cachedFile(path);
		if (file == null)
			return;
		preview = SpeakerSoundInstance.preview(file);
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
