package com.davzelenec.railwaysunlimited.config;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.network.ServerConfigSyncPayload;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundTransfer;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Changing {@link RUServerConfig} from inside the game. NeoForge's own config screen cannot edit the settings of a
 * server the player is connected to, so operators get a screen of this mod instead: the server checks the
 * permission and every value, saves the config file and sends the new file to all players, since NeoForge only
 * sends it when they join. The settings are read where they are used, so changes apply at once.
 */
public final class ServerOptions {
	private ServerOptions() {}

	/** Permission level needed, the same as for editing speakers and shared functions. */
	public static final int PERMISSION = 2;

	/** The loaded server config file, set when NeoForge loads it (on the server, and on clients when synced). */
	private static volatile ModConfig config;

	public static void loaded(ModConfig modConfig) {
		if (modConfig.getSpec() == RUServerConfig.SPEC)
			config = modConfig;
	}

	/** The options in the order of the config file. */
	public static List<ModConfigSpec.ConfigValue<?>> all() {
		return List.of(RUServerConfig.SPEAKER_MAX_RANGE, RUServerConfig.SPEAKER_EDITING,
			RUServerConfig.SPEAKER_MAX_STATION_DISTANCE, RUServerConfig.PAUSE_SHORT_MS, RUServerConfig.PAUSE_MEDIUM_MS,
			RUServerConfig.PAUSE_LONG_MS, RUServerConfig.SOUND_MAX_FILE_KB, RUServerConfig.SOUND_MAX_TOTAL_MB,
			RUServerConfig.REAL_CLOCK, RUServerConfig.KEEP_DELAYS, RUServerConfig.TRACK_MAP_TRAINS,
			RUServerConfig.TRACK_MAP_LATE_SECONDS, RUServerConfig.TRACK_MAP_VERY_LATE_SECONDS);
	}

	public static String key(ModConfigSpec.ConfigValue<?> value) {
		return String.join(".", value.getPath());
	}

	public static boolean mayChange(ServerPlayer player) {
		return player.hasPermissions(PERMISSION) || player.server.isSingleplayerOwner(player.getGameProfile());
	}

	/** The value typed for {@code value}, or null when it is not one the option takes. */
	public static Object parse(ModConfigSpec.ConfigValue<?> value, String text) {
		Object current = value.get();
		Object parsed;
		try {
			if (current instanceof Boolean)
				parsed = text.equals("true") ? Boolean.TRUE : text.equals("false") ? Boolean.FALSE : null;
			else if (current instanceof Integer)
				parsed = Integer.valueOf(text.trim());
			else if (current instanceof Enum<?> e)
				parsed = Enum.valueOf(e.getDeclaringClass(), text);
			else
				parsed = null;
		} catch (IllegalArgumentException ex) {
			return null;
		}
		return parsed != null && value.getSpec().test(parsed) ? parsed : null;
	}

	public static String text(Object value) {
		return value instanceof Enum<?> e ? e.name() : String.valueOf(value);
	}

	/** Applies the changes an operator sent ({@code key -> value as text}); nothing is applied if one is wrong. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void apply(ServerPlayer player, CompoundTag changes) {
		if (!mayChange(player)) {
			player.sendSystemMessage(Component.translatable("railways_unlimited.server_options.no_permission")
				.withStyle(ChatFormatting.RED));
			return;
		}
		List<ModConfigSpec.ConfigValue<?>> changed = new ArrayList<>();
		List<Object> values = new ArrayList<>();
		for (ModConfigSpec.ConfigValue<?> value : all()) {
			String key = key(value);
			if (!changes.contains(key))
				continue;
			Object parsed = parse(value, changes.getString(key));
			if (parsed == null) {
				player.sendSystemMessage(Component.translatable("railways_unlimited.server_options.invalid",
					Component.translatable(value.getSpec().getTranslationKey())).withStyle(ChatFormatting.RED));
				return;
			}
			if (!parsed.equals(value.get())) {
				changed.add(value);
				values.add(parsed);
			}
		}
		if (changed.isEmpty())
			return;
		List<String> told = new ArrayList<>();
		for (int i = 0; i < changed.size(); i++) {
			ModConfigSpec.ConfigValue value = changed.get(i);
			value.set(values.get(i));
			told.add(key(value) + " = " + text(values.get(i)));
		}
		RUServerConfig.SPEC.save();
		RailwaysUnlimited.LOGGER.info("{} changed the server options: {}", player.getGameProfile().getName(),
			String.join(", ", told));
		player.sendSystemMessage(Component.translatable("railways_unlimited.server_options.saved",
			String.join(", ", told)).withStyle(ChatFormatting.GREEN));
		sendToAll(player.server);
		if (changed.contains(RUServerConfig.SOUND_MAX_FILE_KB) || changed.contains(RUServerConfig.SOUND_MAX_TOTAL_MB)) {
			ServerSoundLibrary.scan();
			SoundTransfer.sendIndexToAll(player.server);
		}
	}

	/** Sends the saved config file to every player, as NeoForge does when they join. */
	private static void sendToAll(MinecraftServer server) {
		ModConfig modConfig = config;
		if (modConfig == null)
			return;
		try {
			byte[] contents = Files.readAllBytes(modConfig.getFullPath());
			PacketDistributor.sendToAllPlayers(new ServerConfigSyncPayload(contents));
		} catch (IOException e) {
			RailwaysUnlimited.LOGGER.warn("Cannot send the changed server options to players", e);
		}
	}

	/** On a client connected to another server: takes the file the server sent. */
	public static void receive(byte[] contents) {
		ModConfig modConfig = config;
		if (modConfig != null)
			net.neoforged.fml.config.ConfigTracker.acceptSyncedConfig(modConfig, contents);
	}
}
