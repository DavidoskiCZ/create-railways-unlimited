package com.davzelenec.railwaysunlimited.compat.client;

/**
 * Set while Navigator's departure board builds its info line at the bottom (client thread only): announcements
 * that the row's own info column already shows are left out of it.
 */
public final class BoardStatusLine {
	private static boolean building;

	private BoardStatusLine() {}

	public static boolean building() {
		return building;
	}

	public static void building(boolean value) {
		building = value;
	}
}
