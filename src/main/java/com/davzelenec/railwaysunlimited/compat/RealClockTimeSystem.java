package com.davzelenec.railwaysunlimited.compat;

import java.util.List;

import de.mrjulsen.mcdragonlib.util.time.ITimeSystem;
import de.mrjulsen.mcdragonlib.util.time.TimeZone;

/** DragonLib's (older) time system for the real clock: a 24 hour day at 20 ticks per second, shifted onto the wall clock. */
public final class RealClockTimeSystem implements ITimeSystem {
	public static final RealClockTimeSystem INSTANCE = new RealClockTimeSystem();
	private static final List<TimeZone> ZONES = List.of(new TimeZone(0, RealClock.TICKS_PER_DAY, 20.0));

	private RealClockTimeSystem() {}

	@Override
	public long getTicksPerDay() {
		return RealClock.TICKS_PER_DAY;
	}

	@Override
	public List<TimeZone> getTimeZones() {
		return ZONES;
	}

	@Override
	public double getDaytimeOffset() {
		return RealClock.offset();
	}
}
