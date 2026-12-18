package com.davzelenec.railwaysunlimited.config;

import com.davzelenec.railwaysunlimited.gantry.GantryLayout;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Purely visual, per-installation preferences. Gameplay settings such as the angle step are stored per player in each
 * save instead (see {@code WorldSettings}).
 */
public final class RUClientConfig {
	public static final ModConfigSpec SPEC;
	public static final ModConfigSpec.BooleanValue SHOW_OVERLAY;
	public static final ModConfigSpec.BooleanValue SPEAKER_DIRECTION;
	public static final ModConfigSpec.IntValue SPEAKER_VOLUME;
	public static final ModConfigSpec.IntValue SPEAKER_DUCK_VOLUME;
	public static final ModConfigSpec.BooleanValue NAVIGATOR_SECONDS;
	public static final ModConfigSpec.BooleanValue NAVIGATOR_BOTH_TIMES;
	public static final ModConfigSpec.IntValue SOUND_CACHE_MB;
	public static final ModConfigSpec.IntValue GANTRY_HEIGHT;
	public static final ModConfigSpec.IntValue GANTRY_DISTANCE;
	public static final ModConfigSpec.ConfigValue<String> GANTRY_STYLE;
	/** Below 256 steps NeoForge's config screen shows a slider. */
	public static final int MAX_SPEAKER_VOLUME = 250;

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
		SHOW_OVERLAY = builder
			.comment("Show the placement angle next to the crosshair while wearing Engineer's Goggles and holding track.")
			.translation("railways_unlimited.configuration.showOverlay")
			.define("showOverlay", true);
		SPEAKER_DIRECTION = builder
			.comment("Hear announcements from the direction of the speakers around (between them, nearer ones pulling",
				"more). Off (default): the same in both ears anywhere in range, fading out at its end.")
			.translation("railways_unlimited.configuration.speakerDirection")
			.define("speakerDirection", false);
		SPEAKER_VOLUME = builder
			.comment("Volume of speaker announcements only, in percent; above 100 they get louder than recorded",
				"(very loud recordings may then distort). Also scaled by the Voice/Speech slider.")
			.translation("railways_unlimited.configuration.speakerVolume")
			.defineInRange("speakerVolume", 100, 0, MAX_SPEAKER_VOLUME);
		SPEAKER_DUCK_VOLUME = builder
			.comment("Volume of announcements that are not yours, in percent of normal: on a train the station's and",
				"other trains', elsewhere the trains' and those of farther stations playing at the same time.")
			.translation("railways_unlimited.configuration.speakerDuckVolume")
			.defineInRange("speakerDuckVolume", 20, 0, 100);
		NAVIGATOR_SECONDS = builder
			.comment("With Create Railways Navigator and the server's real clock on: show times with seconds",
				"(hh:mm:ss instead of hh:mm).")
			.translation("railways_unlimited.configuration.navigatorSeconds")
			.define("navigatorSeconds", false);
		NAVIGATOR_BOTH_TIMES = builder
			.comment("With Create Railways Navigator: show both the arrival and the departure time of a stop where",
				"Navigator shows only one of them.")
			.translation("railways_unlimited.configuration.navigatorBothTimes")
			.define("navigatorArrivalDeparture", false);
		SOUND_CACHE_MB = builder
			.comment("Most speaker sounds one server may make you download, in MB; files beyond it are left out",
				"(and do not play). Sounds no server you joined used for 30 days are deleted, and the oldest unused",
				"ones also when the cache grows past this size.")
			.translation("railways_unlimited.configuration.soundCacheMegabytes")
			.defineInRange("soundCacheMegabytes", 512, 16, 16384);
		GANTRY_HEIGHT = builder
			.comment("A new signal gantry's height to start with: how far its deck is above the tracks, in blocks",
				"(changed with Ctrl + mouse wheel while placing it).")
			.translation("railways_unlimited.configuration.gantryHeight")
			.defineInRange("gantryHeight", 7, GantryLayout.MIN_HEIGHT, GantryLayout.MAX_HEIGHT);
		GANTRY_DISTANCE = builder
			.comment("A new signal gantry's column distance to start with: how far its columns stand beyond the",
				"middle of the outer tracks, in blocks (changed with Shift + mouse wheel while placing it).")
			.translation("railways_unlimited.configuration.gantryDistance")
			.defineInRange("gantryDistance", 3, GantryLayout.MIN_DISTANCE, GantryLayout.MAX_DISTANCE);
		GANTRY_STYLE = builder
			.comment("The style of the last signal gantry placed, used for the next one (changed with Alt + mouse",
				"wheel while placing it): steel, dark_steel, wood, brass or copper.")
			.translation("railways_unlimited.configuration.gantryStyle")
			.define("gantryStyle", "steel");
		SPEC = builder.build();
	}

	/** 1 = as recorded. */
	public static float speakerGain() {
		return SPEC.isLoaded() ? SPEAKER_VOLUME.get() / 100f : 1;
	}

	public static float duckGain() {
		return SPEC.isLoaded() ? SPEAKER_DUCK_VOLUME.get() / 100f : 0.2f;
	}

	public static long soundCacheBytes() {
		return (SPEC.isLoaded() ? SOUND_CACHE_MB.get() : 512) * 1024L * 1024L;
	}

	private RUClientConfig() {}
}
