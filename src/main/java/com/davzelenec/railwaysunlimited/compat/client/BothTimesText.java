package com.davzelenec.railwaysunlimited.compat.client;

import java.util.function.LongFunction;

import de.mrjulsen.crn.api.core.CallDirection;
import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.core.timing.StopTimes;

/**
 * "Arrival – departure" in place of one time, for Navigator's displays that print a stop's time as text. Navigator
 * reads one of the stop's times and formats it right away; the read is remembered here, and when the very next
 * time formatted is that one, both of the stop's times are formatted instead. Client thread only.
 */
public final class BothTimesText {
	public static final String SEPARATOR = " – ";
	private static long arrival, departure, read = Long.MIN_VALUE;
	private static String lastText = "";

	private BothTimesText() {}

	/** A time of {@code times} was read. */
	public static long read(StopTimes times, long value) {
		return remember(times.arrival(), times.departure(), value);
	}

	/** A scheduled ({@code real} false) or real time of a board entry was read. */
	public static long read(BoardEntry entry, boolean real, long value) {
		return real
			? remember(entry.realtimeTime(CallDirection.ARRIVAL), entry.realtimeTime(CallDirection.DEPARTURE), value)
			: remember(entry.scheduledTime(CallDirection.ARRIVAL), entry.scheduledTime(CallDirection.DEPARTURE), value);
	}

	private static long remember(long arrival, long departure, long value) {
		BothTimesText.arrival = arrival;
		BothTimesText.departure = departure;
		read = value;
		return value;
	}

	/** Navigator formats {@code ticks}: both times when it is the time just read, else as it would. */
	public static String format(long ticks, LongFunction<String> formatter) {
		boolean both = ticks == read && arrival >= 0 && departure >= 0;
		read = Long.MIN_VALUE;
		if (!both)
			return formatter.apply(ticks);
		lastText = formatter.apply(arrival) + SEPARATOR + formatter.apply(departure);
		return lastText;
	}

	/** The last "arrival – departure" made, to place what follows it. */
	public static String lastText() {
		return lastText;
	}
}
