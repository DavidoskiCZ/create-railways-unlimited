package com.davzelenec.railwaysunlimited.compat;

import java.util.UUID;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;

import net.neoforged.fml.ModList;

/** Optional Create Railways Navigator: its delays when it is installed, nothing otherwise. */
public final class Navigator {
	public static final String MOD_ID = "createrailwaysnavigator";
	private static Boolean loaded;
	private static boolean failed;

	private Navigator() {}

	public static boolean loaded() {
		if (loaded == null)
			loaded = ModList.get().isLoaded(MOD_ID);
		return loaded && !failed;
	}

	/** The train's delay in ticks by Navigator, or -1 (not installed, not followed, or its API changed). */
	public static long delay(UUID train) {
		if (!loaded())
			return -1;
		try {
			return NavigatorDelays.train(train);
		} catch (LinkageError | RuntimeException e) {
			fail(e);
			return -1;
		}
	}

	/** Expected lateness at the train's next stop at {@code station}, in ticks, or -1. */
	public static long delayAt(UUID train, String station) {
		if (!loaded())
			return -1;
		try {
			return NavigatorDelays.at(train, station);
		} catch (LinkageError | RuntimeException e) {
			fail(e);
			return -1;
		}
	}

	private static void fail(Throwable e) {
		failed = true;
		RailwaysUnlimited.LOGGER.warn("Create Railways Navigator's delays could not be read; using our own", e);
	}
}
