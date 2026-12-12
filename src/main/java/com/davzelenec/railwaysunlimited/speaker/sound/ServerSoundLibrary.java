package com.davzelenec.railwaysunlimited.speaker.sound;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;

import net.neoforged.fml.loading.FMLPaths;

/**
 * The sound files players share: everything with a supported extension in {@code config/railways_unlimited/sounds}
 * on the server (in single player the same folder of the local game, so one library for all worlds). Scanned when
 * the server starts and on the reload command.
 */
public final class ServerSoundLibrary {
	/** What one scan found; {@code skipped} lists files left out and why, for the admin. */
	public record ScanResult(int files, long bytes, List<String> skipped) {}

	private static final String README = """
		Sound files for speaker announcements of Create: Railways Unlimited.

		Put .ogg, .wav or .mp3 files here; subfolders are fine (e.g. gongs/, stations/). The server shares them with
		every player who joins. After changing files, run /railways_unlimited sounds reload (or restart the world).
		Files a rule picks by a station or train name are named exactly like it, e.g. "stations/Main Station.ogg".
		""";

	private static volatile List<SoundEntry> entries = List.of();
	private static volatile Map<String, SoundEntry> byHash = Map.of();

	private ServerSoundLibrary() {}

	public static Path folder() {
		return FMLPaths.CONFIGDIR.get().resolve(RailwaysUnlimited.MOD_ID).resolve("sounds");
	}

	public static List<SoundEntry> entries() {
		return entries;
	}

	@Nullable
	public static SoundEntry byHash(String hash) {
		return byHash.get(hash);
	}

	/** Reads one shared file for sending; null if it changed or vanished since the scan. */
	public static byte @Nullable [] read(SoundEntry entry) {
		Path file = folder().resolve(entry.path());
		try {
			if (!file.normalize().startsWith(folder().normalize()) || Files.size(file) != entry.size())
				return null;
			byte[] data = Files.readAllBytes(file);
			return sha1(data).equals(entry.hash()) ? data : null;
		} catch (IOException e) {
			return null;
		}
	}

	/** Scans the folder again and sends what changed to every player (the reload command, the sound browser). */
	public static ScanResult reload(net.minecraft.server.MinecraftServer server) {
		ScanResult result = scan();
		SoundTransfer.sendIndexToAll(server);
		return result;
	}

	public static synchronized ScanResult scan() {
		Path root = folder();
		List<String> skipped = new ArrayList<>();
		List<SoundEntry> found = new ArrayList<>();
		try {
			Files.createDirectories(root);
			Path readme = root.resolve("README.txt");
			if (!Files.exists(readme))
				Files.writeString(readme, README, StandardCharsets.UTF_8);
		} catch (IOException e) {
			RailwaysUnlimited.LOGGER.warn("Cannot create the sounds folder {}", root, e);
		}

		List<Path> files;
		try (Stream<Path> walk = Files.walk(root)) {
			files = walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
				.filter(p -> SoundEntry.isSupported(p.getFileName().toString()))
				.sorted(Comparator.comparing(p -> relative(root, p)))
				.toList();
		} catch (IOException e) {
			RailwaysUnlimited.LOGGER.warn("Cannot read the sounds folder {}", root, e);
			files = List.of();
		}

		long maxFile = RUServerConfig.maxSoundFileBytes();
		long maxTotal = RUServerConfig.maxSoundTotalBytes();
		long total = 0;
		for (Path file : files) {
			String path = relative(root, file);
			try {
				long size = Files.size(file);
				if (path.length() > SoundEntry.MAX_PATH_LENGTH) {
					skipped.add(path + ": path too long");
				} else if (size > maxFile) {
					skipped.add(path + ": larger than " + maxFile / 1024 + " kB");
				} else if (total + size > maxTotal) {
					skipped.add(path + ": over the total limit of " + maxTotal / (1024 * 1024) + " MB");
				} else {
					found.add(new SoundEntry(path, size, sha1(file)));
					total += size;
				}
			} catch (IOException e) {
				skipped.add(path + ": cannot be read");
			}
		}

		Map<String, SoundEntry> hashes = new LinkedHashMap<>();
		for (SoundEntry entry : found)
			hashes.putIfAbsent(entry.hash(), entry);
		entries = List.copyOf(found);
		byHash = Map.copyOf(hashes);
		RailwaysUnlimited.LOGGER.info("Speaker sounds: {} files, {} kB from {}", found.size(), total / 1024, root);
		for (String reason : skipped)
			RailwaysUnlimited.LOGGER.warn("Speaker sound skipped: {}", reason);
		return new ScanResult(found.size(), total, List.copyOf(skipped));
	}

	private static String relative(Path root, Path file) {
		return root.relativize(file).toString().replace('\\', '/');
	}

	private static String sha1(Path file) throws IOException {
		MessageDigest digest = newDigest();
		try (InputStream in = Files.newInputStream(file)) {
			byte[] buffer = new byte[65536];
			for (int n; (n = in.read(buffer)) > 0; )
				digest.update(buffer, 0, n);
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	public static String sha1(byte[] data) {
		return HexFormat.of().formatHex(newDigest().digest(data));
	}

	private static MessageDigest newDigest() {
		try {
			return MessageDigest.getInstance("SHA-1");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
