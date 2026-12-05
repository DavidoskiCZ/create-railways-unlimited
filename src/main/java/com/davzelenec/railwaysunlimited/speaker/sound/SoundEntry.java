package com.davzelenec.railwaysunlimited.speaker.sound;

import java.util.Locale;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One sound file of the server's library: its path inside the sounds folder ("gongs/gong 2.ogg", always with '/'),
 * size in bytes and SHA-1 of its content. Clients cache files by the hash, so a changed file is fetched again.
 */
public record SoundEntry(String path, long size, String hash) {
	public static final int MAX_PATH_LENGTH = 512;

	public static final StreamCodec<ByteBuf, SoundEntry> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(MAX_PATH_LENGTH), SoundEntry::path,
		ByteBufCodecs.VAR_LONG, SoundEntry::size,
		ByteBufCodecs.stringUtf8(40), SoundEntry::hash,
		SoundEntry::new);

	/** Lower-case file extension without the dot ("ogg", "wav", "mp3"). */
	public String extension() {
		return extensionOf(path);
	}

	/** File name without folders and extension, as shown in the browser. */
	public String displayName() {
		String name = path.substring(path.lastIndexOf('/') + 1);
		int dot = name.lastIndexOf('.');
		return dot > 0 ? name.substring(0, dot) : name;
	}

	public static String extensionOf(String name) {
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
	}

	public static boolean isSupported(String name) {
		String ext = extensionOf(name);
		return ext.equals("ogg") || ext.equals("wav") || ext.equals("mp3");
	}

	/** A SHA-1 in lower-case hex; anything else from the network is rejected before it is used as a file name. */
	public static boolean isValidHash(String hash) {
		return hash.length() == 40 && hash.chars().allMatch(c -> (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'));
	}
}
