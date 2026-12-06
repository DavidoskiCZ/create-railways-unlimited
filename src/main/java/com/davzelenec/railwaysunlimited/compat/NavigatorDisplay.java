package com.davzelenec.railwaysunlimited.compat;

import com.davzelenec.railwaysunlimited.config.RUClientConfig;

import net.neoforged.fml.loading.FMLEnvironment;

/** How this player wants Create Railways Navigator's times shown (client settings). */
public final class NavigatorDisplay {
	private NavigatorDisplay() {}

	/** Both arrival and departure where Navigator shows only one of them. */
	public static boolean bothTimes() {
		if (!FMLEnvironment.dist.isClient())
			return false;
		try {
			return RUClientConfig.NAVIGATOR_BOTH_TIMES.get();
		} catch (IllegalStateException notLoaded) {
			return false;
		}
	}
}
