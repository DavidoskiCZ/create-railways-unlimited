package com.davzelenec.railwaysunlimited.speaker.sound;

/**
 * Milliseconds that only run while the game runs: the speaker channels count in it, so while a single player game is
 * paused no file starts and no pause runs out (the sound engine pauses the playing files itself), and after it
 * everything goes on where it stopped.
 */
public final class PausableClock {
	private long time;
	private long lastReal = -1;
	private boolean wasPaused;

	/**
	 * The clock's time, given the wall clock and whether the game is paused now. The time since the last call counts
	 * only when the game ran then, so call it often (each client tick).
	 */
	public long now(long realMillis, boolean paused) {
		if (lastReal >= 0 && !wasPaused)
			time += Math.max(0, realMillis - lastReal);
		lastReal = realMillis;
		wasPaused = paused;
		return time;
	}
}
