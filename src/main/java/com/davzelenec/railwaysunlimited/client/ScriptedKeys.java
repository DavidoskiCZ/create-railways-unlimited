package com.davzelenec.railwaysunlimited.client;

import java.util.HashSet;
import java.util.Set;

/**
 * Keys a development test script holds down (the scripted test client, left out of the jar). Anything that reads
 * the keyboard itself through {@code InputConstants.isKeyDown} (Create's train controls, F3 combinations, the
 * parallel track key) sees them as held, see {@code ScriptedKeysMixin}. Empty in normal play.
 */
public final class ScriptedKeys {
	public static final Set<Integer> HELD = new HashSet<>();

	private ScriptedKeys() {
	}
}
