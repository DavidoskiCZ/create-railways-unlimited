package com.davzelenec.railwaysunlimited.speaker.rules;

/** Size limits that keep rules from the network small and cheap to run. */
public final class RulesLimits {
	public static final int MAX_TEXT = 256;
	public static final int MAX_RULES = 32;
	public static final int MAX_CONDITIONS = 8;
	public static final int MAX_STEPS = 64;
	public static final int MAX_DEPTH = 8;
	public static final int MAX_FUNCTIONS = 128;
	public static final int MAX_PARAMS = 8;
	/** Most sounds and pauses one announcement may produce. */
	public static final int MAX_OUTPUT = 128;
	public static final int MAX_PAUSE_MS = 10_000;

	private RulesLimits() {}

	public static String text(String s) {
		return s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
	}
}
