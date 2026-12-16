package com.davzelenec.railwaysunlimited.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-world settings chosen by the server admin; NeoForge sends them to joining players. */
public final class RUServerConfig {
	public static final ModConfigSpec SPEC;
	public static final ModConfigSpec.IntValue SPEAKER_MAX_RANGE;
	public static final ModConfigSpec.IntValue SPEAKER_MAX_STATION_DISTANCE;
	public static final ModConfigSpec.IntValue SOUND_MAX_FILE_KB;
	public static final ModConfigSpec.IntValue SOUND_MAX_TOTAL_MB;
	public static final ModConfigSpec.IntValue PAUSE_SHORT_MS;
	public static final ModConfigSpec.IntValue PAUSE_MEDIUM_MS;
	public static final ModConfigSpec.IntValue PAUSE_LONG_MS;
	public static final ModConfigSpec.EnumValue<Editing> SPEAKER_EDITING;
	public static final ModConfigSpec.BooleanValue REAL_CLOCK;
	public static final ModConfigSpec.BooleanValue KEEP_DELAYS;
	public static final ModConfigSpec.BooleanValue TRACK_MAP_TRAINS;
	public static final ModConfigSpec.BooleanValue TRACK_MAP_SIGNS;
	public static final ModConfigSpec.IntValue TRACK_MAP_LATE_SECONDS;
	public static final ModConfigSpec.IntValue TRACK_MAP_VERY_LATE_SECONDS;
	public static final ModConfigSpec.IntValue LIT_SIGN_RANGE;

	/** Who may change speakers. */
	public enum Editing { ANYONE, ADMINS }

	public static final int MIN_RANGE = 4;
	public static final int DEFAULT_RANGE = 16;
	/** The highest the max range setting goes. */
	public static final int ABSOLUTE_MAX_RANGE = 128;

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
		builder.push("speaker");
		SPEAKER_MAX_RANGE = builder
			.comment("The farthest a speaker can be set to be heard, in blocks.")
			.translation("railways_unlimited.configuration.speakerMaxRange")
			.defineInRange("maxRange", 32, MIN_RANGE, ABSOLUTE_MAX_RANGE);
		SPEAKER_EDITING = builder
			.comment("Who may change speakers: their settings, announcements and linked stations, and trying",
				"announcements out. ANYONE, or ADMINS (operators). In single player the owner always may.")
			.translation("railways_unlimited.configuration.speakerEditing")
			.defineEnum("editing", Editing.ANYONE);
		SPEAKER_MAX_STATION_DISTANCE = builder
			.comment("How far a speaker may be from each station it is linked to, in blocks.")
			.translation("railways_unlimited.configuration.speakerMaxStationDistance")
			.defineInRange("maxStationDistance", 128, 8, 1024);
		PAUSE_SHORT_MS = builder
			.comment("Length of the \"short\" pause between recordings, in milliseconds.")
			.translation("railways_unlimited.configuration.pauseShortMs")
			.defineInRange("pauseShortMs", 150, 0, 10000);
		PAUSE_MEDIUM_MS = builder
			.comment("Length of the \"medium\" pause between recordings, in milliseconds.")
			.translation("railways_unlimited.configuration.pauseMediumMs")
			.defineInRange("pauseMediumMs", 400, 0, 10000);
		PAUSE_LONG_MS = builder
			.comment("Length of the \"long\" pause between recordings, in milliseconds.")
			.translation("railways_unlimited.configuration.pauseLongMs")
			.defineInRange("pauseLongMs", 1000, 0, 10000);
		builder.pop();
		builder.push("speedSign");
		LIT_SIGN_RANGE = builder
			.comment("A lit speed sign lights up for the nearest train coming towards it within this distance along the",
				"track, in blocks; also for a train standing in a station before it.")
			.translation("railways_unlimited.configuration.litSignRange")
			.defineInRange("litRange", 64, 8, 256);
		builder.pop();
		builder.push("sounds");
		SOUND_MAX_FILE_KB = builder
			.comment("Largest sound file that is shared with players, in kilobytes. Larger files are skipped.")
			.translation("railways_unlimited.configuration.soundMaxFileKb")
			.defineInRange("maxFileKb", 5 * 1024, 16, 64 * 1024);
		SOUND_MAX_TOTAL_MB = builder
			.comment("Most sound data shared with players in total, in megabytes. Files past this are skipped.")
			.translation("railways_unlimited.configuration.soundMaxTotalMb")
			.defineInRange("maxTotalMb", 100, 1, 2048);
		builder.pop();
		builder.push("navigator");
		REAL_CLOCK = builder
			.comment("With Create Railways Navigator installed: its clock shows the server's real time of day and runs",
				"one real second per second. Day and night in the world go on as always.")
			.translation("railways_unlimited.configuration.realClock")
			.define("realClock", false);
		KEEP_DELAYS = builder
			.comment("With Create Railways Navigator installed: a train with at least one \"Dynamic Delay\" wait keeps its",
				"delay until it has caught up, instead of Navigator's regular timetable reset (\"auto_reset_timings\"",
				"in its server settings). Trains without one still reset at each new schedule section.")
			.translation("railways_unlimited.configuration.keepDelays")
			.define("keepDelays", false);
		builder.pop();
		builder.push("trackmap");
		TRACK_MAP_TRAINS = builder
			.comment("With Create Track Map installed: its web map shows a train driving by schedule by its line (from",
				"Create Railways Navigator) and destination when hovered, e.g. \"S1 → C\", and draws it green, orange",
				"or red by its delay. Trains without a schedule stay as they are.")
			.translation("railways_unlimited.configuration.trackMapTrains")
			.define("trains", false);
		TRACK_MAP_LATE_SECONDS = builder
			.comment("Delay from which a train is drawn orange on Create Track Map's map, in seconds.")
			.translation("railways_unlimited.configuration.trackMapLateSeconds")
			.defineInRange("lateSeconds", 60, 1, 86400);
		TRACK_MAP_VERY_LATE_SECONDS = builder
			.comment("Delay from which a train is drawn red on Create Track Map's map, in seconds.")
			.translation("railways_unlimited.configuration.trackMapVeryLateSeconds")
			.defineInRange("veryLateSeconds", 300, 1, 86400);
		TRACK_MAP_SIGNS = builder
			.comment("With Create Track Map installed: its web map draws the speed signs as small icons beside the track,",
				"and hovering one tells what it says to each kind of train now and all its rules.")
			.translation("railways_unlimited.configuration.trackMapSigns")
			.define("signs", true);
		builder.pop();
		SPEC = builder.build();
	}

	/** Safe before the config is loaded (e.g. in the main menu). */
	public static int maxRange() {
		return SPEC.isLoaded() ? SPEAKER_MAX_RANGE.get() : 32;
	}

	public static Editing speakerEditing() {
		return SPEC.isLoaded() ? SPEAKER_EDITING.get() : Editing.ANYONE;
	}

	public static int maxStationDistance() {
		return SPEC.isLoaded() ? SPEAKER_MAX_STATION_DISTANCE.get() : 128;
	}

	public static long maxSoundFileBytes() {
		return (SPEC.isLoaded() ? SOUND_MAX_FILE_KB.get() : 5 * 1024) * 1024L;
	}

	public static long maxSoundTotalBytes() {
		return (SPEC.isLoaded() ? SOUND_MAX_TOTAL_MB.get() : 100) * 1024L * 1024L;
	}

	public static com.davzelenec.railwaysunlimited.speaker.rules.Announcer.PausePresets pausePresets() {
		return SPEC.isLoaded()
			? new com.davzelenec.railwaysunlimited.speaker.rules.Announcer.PausePresets(PAUSE_SHORT_MS.get(),
				PAUSE_MEDIUM_MS.get(), PAUSE_LONG_MS.get())
			: new com.davzelenec.railwaysunlimited.speaker.rules.Announcer.PausePresets(150, 400, 1000);
	}

	public static int litSignRange() {
		return SPEC.isLoaded() ? LIT_SIGN_RANGE.get() : 64;
	}

	public static boolean keepDelays() {
		return SPEC.isLoaded() && KEEP_DELAYS.get();
	}

	private RUServerConfig() {}
}
