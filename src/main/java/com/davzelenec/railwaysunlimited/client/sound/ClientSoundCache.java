package com.davzelenec.railwaysunlimited.client.sound;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.network.SoundRequestPayload;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The client's copy of the server's sound library. Files are kept in {@code railways_unlimited/sound_cache} of the
 * game folder, named by their hash, so they are downloaded once and shared between servers that use the same file.
 */
public final class ClientSoundCache {
	/** Hard limit for one download, whatever the server says. */
	private static final int MAX_FILE_BYTES = 64 * 1024 * 1024;

	private static final class Download {
		final SoundEntry entry;
		final ByteArrayOutputStream data;

		Download(SoundEntry entry) {
			this.entry = entry;
			this.data = new ByteArrayOutputStream((int) entry.size());
		}
	}

	private static List<SoundEntry> index = List.of();
	private static Map<String, SoundEntry> byPath = Map.of();
	private static final Map<String, Download> downloads = new LinkedHashMap<>();

	private ClientSoundCache() {}

	public static Path folder() {
		return FMLPaths.GAMEDIR.get().resolve(RailwaysUnlimited.MOD_ID).resolve("sound_cache");
	}

	/** All files of the current server's library, sorted by path. */
	public static List<SoundEntry> index() {
		return index;
	}

	@Nullable
	public static SoundEntry byPath(String path) {
		return byPath.get(path);
	}

	/** The cached file, or null while it is still downloading (or was never on the server). */
	@Nullable
	public static Path file(SoundEntry entry) {
		Path file = cacheFile(entry);
		return file != null && Files.isRegularFile(file) && !downloads.containsKey(entry.hash()) ? file : null;
	}

	public static int pendingDownloads() {
		return downloads.size();
	}

	public static void receiveIndex(List<SoundEntry> entries) {
		List<SoundEntry> valid = new ArrayList<>();
		Map<String, SoundEntry> paths = new HashMap<>();
		for (SoundEntry entry : entries) {
			if (!SoundEntry.isValidHash(entry.hash()) || !SoundEntry.isSupported(entry.path())
				|| entry.size() <= 0 || entry.size() > MAX_FILE_BYTES)
				continue;
			valid.add(entry);
			paths.putIfAbsent(entry.path(), entry);
		}
		index = List.copyOf(valid);
		byPath = Map.copyOf(paths);

		downloads.clear();
		for (SoundEntry entry : valid) {
			Path file = cacheFile(entry);
			if (file != null && !Files.isRegularFile(file))
				downloads.putIfAbsent(entry.hash(), new Download(entry));
		}
		if (!downloads.isEmpty()) {
			RailwaysUnlimited.LOGGER.info("Downloading {} speaker sounds from the server", downloads.size());
			PacketDistributor.sendToServer(new SoundRequestPayload(List.copyOf(downloads.keySet())));
		}
	}

	public static void receiveChunk(String hash, int offset, int total, byte[] data) {
		Download download = downloads.get(hash);
		if (download == null)
			return;
		if (total != download.entry.size() || offset != download.data.size()
			|| offset + data.length > total) {
			RailwaysUnlimited.LOGGER.warn("Speaker sound {} arrived out of order, dropped", download.entry.path());
			downloads.remove(hash);
			return;
		}
		download.data.write(data, 0, data.length);
		if (download.data.size() < total)
			return;

		downloads.remove(hash);
		byte[] content = download.data.toByteArray();
		if (!ServerSoundLibrary.sha1(content).equals(hash)) {
			RailwaysUnlimited.LOGGER.warn("Speaker sound {} arrived damaged, dropped", download.entry.path());
			return;
		}
		Path file = cacheFile(download.entry);
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".part");
			Files.write(temp, content);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			RailwaysUnlimited.LOGGER.warn("Cannot save speaker sound {}", download.entry.path(), e);
		}
	}

	public static void reset() {
		index = List.of();
		byPath = Map.of();
		downloads.clear();
	}

	@Nullable
	private static Path cacheFile(SoundEntry entry) {
		if (!SoundEntry.isValidHash(entry.hash()) || !SoundEntry.isSupported(entry.path()))
			return null;
		return folder().resolve(entry.hash() + "." + entry.extension());
	}
}
