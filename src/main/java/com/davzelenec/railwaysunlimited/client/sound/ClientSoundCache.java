package com.davzelenec.railwaysunlimited.client.sound;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUClientConfig;
import com.davzelenec.railwaysunlimited.network.SoundRequestPayload;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The client's copy of the server's sound library. Files are kept in {@code railways_unlimited/sound_cache} of the
 * game folder, named by their hash, so they are downloaded once and shared between servers that use the same file.
 * Names never come from the server: a hash and a known extension only. One server may fill at most the configured
 * cache size; files no server used for a month are deleted.
 */
public final class ClientSoundCache {
	/** Hard limit for one download, whatever the server says. */
	private static final int MAX_FILE_BYTES = 64 * 1024 * 1024;
	private static final long DAY = 24L * 60 * 60 * 1000;
	/** Files no server the player joined used for this long are deleted. */
	private static final long UNUSED_DAYS = 30;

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

	/** Volumes being tried in the volume screen, not saved yet: previews play at them. */
	private static final Map<String, Integer> trying = new java.util.concurrent.ConcurrentHashMap<>();

	/** The volume a file plays at, in percent. */
	public static int volume(String path) {
		Integer tried = trying.get(path);
		if (tried != null)
			return tried;
		SoundEntry entry = byPath.get(path);
		return entry == null ? SoundEntry.DEFAULT_VOLUME : entry.volume();
	}

	/** Plays a file at this volume until {@link #stopTrying()}, e.g. while a slider is moved. */
	public static void tryVolume(String path, int volume) {
		trying.put(path, volume);
	}

	public static void stopTrying() {
		trying.clear();
	}

	public static int pendingDownloads() {
		return downloads.size();
	}

	public static void receiveIndex(List<SoundEntry> entries) {
		List<SoundEntry> valid = new ArrayList<>();
		Map<String, SoundEntry> paths = new HashMap<>();
		// what this server makes the player keep: at most the cache limit, in the server's order
		long limit = RUClientConfig.soundCacheBytes();
		long total = 0;
		int left = 0;
		Set<String> kept = new HashSet<>();
		for (SoundEntry entry : entries) {
			if (!SoundEntry.isValidHash(entry.hash()) || !SoundEntry.isSupported(entry.path())
				|| entry.size() <= 0 || entry.size() > MAX_FILE_BYTES)
				continue;
			if (!kept.contains(entry.hash())) {
				if (total + entry.size() > limit) {
					left++;
					continue;
				}
				total += entry.size();
				kept.add(entry.hash());
			}
			valid.add(entry);
			paths.putIfAbsent(entry.path(), entry);
		}
		index = List.copyOf(valid);
		byPath = Map.copyOf(paths);
		if (left > 0) {
			RailwaysUnlimited.LOGGER.warn("{} speaker sounds of this server are over the cache limit of {} MB and"
				+ " are left out", left, limit / (1024 * 1024));
			Component message = Component.translatable("railways_unlimited.sound.cache_full", left,
				limit / (1024 * 1024)).withStyle(ChatFormatting.GOLD);
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> {
				if (mc.player != null)
					mc.player.displayClientMessage(message, false);
			});
		}
		Set<String> keep = new HashSet<>();
		for (SoundEntry entry : valid) {
			Path file = cacheFile(entry);
			if (file != null)
				keep.add(file.getFileName().toString());
		}
		Util.ioPool().execute(() -> cleanUp(keep, limit));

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
		if (file == null)
			return;
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".part");
			Files.write(temp, content);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			RailwaysUnlimited.LOGGER.warn("Cannot save speaker sound {}", download.entry.path(), e);
		}
	}

	/**
	 * Keeps the cache small: the current server's files ({@code keep}) are marked as used now and never touched;
	 * other files unused for {@link #UNUSED_DAYS} days go, and then the oldest others while the cache is larger than
	 * {@code limit}. Half-written downloads left by a crash go after a day. Runs off the game thread.
	 */
	private static void cleanUp(Set<String> keep, long limit) {
		Path root = folder();
		if (!Files.isDirectory(root))
			return;
		long now = System.currentTimeMillis();
		record CachedFile(Path path, long size, long used) {}
		List<CachedFile> others = new ArrayList<>();
		long total = 0;
		try (Stream<Path> list = Files.list(root)) {
			for (Path file : (Iterable<Path>) list::iterator) {
				if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
					continue;
				String name = file.getFileName().toString();
				long size = Files.size(file);
				if (keep.contains(name)) {
					Files.setLastModifiedTime(file, FileTime.fromMillis(now));
					total += size;
					continue;
				}
				long used = Files.getLastModifiedTime(file).toMillis();
				if (name.endsWith(".part") ? now - used > DAY : now - used > UNUSED_DAYS * DAY) {
					Files.deleteIfExists(file);
					continue;
				}
				if (!name.endsWith(".part")) {
					others.add(new CachedFile(file, size, used));
					total += size;
				}
			}
			others.sort(Comparator.comparingLong(CachedFile::used));
			for (CachedFile file : others) {
				if (total <= limit)
					break;
				Files.deleteIfExists(file.path());
				total -= file.size();
			}
		} catch (IOException | UncheckedIOException e) {
			RailwaysUnlimited.LOGGER.warn("Cannot clean up the speaker sound cache {}", root, e);
		}
	}

	public static void reset() {
		index = List.of();
		byPath = Map.of();
		downloads.clear();
		trying.clear();
	}

	@Nullable
	private static Path cacheFile(SoundEntry entry) {
		if (!SoundEntry.isValidHash(entry.hash()) || !SoundEntry.isSupported(entry.path()))
			return null;
		return folder().resolve(entry.hash() + "." + entry.extension());
	}
}
