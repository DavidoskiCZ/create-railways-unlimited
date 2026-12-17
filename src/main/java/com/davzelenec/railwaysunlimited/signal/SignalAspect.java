package com.davzelenec.railwaysunlimited.signal;

/**
 * What a light signal head shows. Only the look: Create's own signal state, which trains obey, is left as it is
 * (a yellow here is still a green for Create).
 */
public enum SignalAspect {
	/** No signal linked. */
	DARK,
	/** Stop. */
	RED,
	/** The Create signal is invalid. */
	RED_BLINK,
	/** Caution: the next signal on the train's way shows stop. */
	YELLOW,
	/** The way is not known (a manual train or none): only some of the ways on show stop. */
	YELLOW_BLINK,
	/** Clear. */
	GREEN;

	private static final SignalAspect[] VALUES = values();

	public static SignalAspect byId(int id) {
		return id >= 0 && id < VALUES.length ? VALUES[id] : DARK;
	}
}
