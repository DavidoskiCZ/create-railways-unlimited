package com.davzelenec.railwaysunlimited.speaker.rules;

/** Size limits that keep rules from the network small and cheap to run. */
public final class RulesLimits {
	public static final int MAX_TEXT = 256;
	public static final int MAX_NAME = 32;
	public static final int MAX_RULES = 32;
	public static final int MAX_CONDITIONS = 8;
	public static final int MAX_BRANCHES = 8;
	public static final int MAX_STEPS = 64;
	public static final int MAX_DEPTH = 8;
	public static final int MAX_FUNCTIONS = 128;
	public static final int MAX_PARAMS = 8;
	/** Most items a list may hold. */
	public static final int MAX_LIST = 64;
	/** Most rounds of "repeat". */
	public static final int MAX_REPEAT = 64;
	/** Most sounds and pauses one announcement may produce. */
	public static final int MAX_OUTPUT = 128;
	/** Steps one announcement may run in total, loops and calls included. */
	public static final int MAX_STEPS_RUN = 2000;
	public static final int MAX_PAUSE_MS = 10_000;
	/** A negative pause is an overlap: the next recording starts that long before the one before it ends. */
	public static final int MIN_PAUSE_MS = -MAX_PAUSE_MS;

	/**
	 * The version of the saved form of announcements, jingles and functions ("Format", missing = 1). Raise it when
	 * the saved form changes in a way an older reader would get wrong, and convert older forms when reading.
	 * Keys of built-in functions, game values, step types and operators are saved too: never rename or remove one
	 * (mark it deprecated instead).
	 * <ul>
	 * <li>1: the first.</li>
	 * <li>2: calls point at shared functions by id; parameters have ids and defaults.</li>
	 * </ul>
	 */
	public static final int FORMAT = 2;

	private RulesLimits() {}

	public static String text(String s) {
		return s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
	}

	/** Names of functions, parameters and variables: letters, digits and '_', no spaces. */
	public static boolean nameChar(int c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	public static boolean validName(String name) {
		return !name.isEmpty() && name.length() <= MAX_NAME && name.chars().allMatch(RulesLimits::nameChar);
	}

	/** A stored name made valid: other characters become '_'. */
	public static String name(String s) {
		StringBuilder sb = new StringBuilder();
		s.codePoints().limit(MAX_NAME).forEach(c -> sb.appendCodePoint(nameChar(c) ? c : '_'));
		return sb.toString();
	}
}
