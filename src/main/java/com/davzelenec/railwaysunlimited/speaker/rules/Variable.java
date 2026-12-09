package com.davzelenec.railwaysunlimited.speaker.rules;

import org.jetbrains.annotations.Nullable;

/**
 * Values an announcement can use. Which ones are known depends on the trigger. {@link #STATION_NAME}: for a station
 * speaker its own station, for a train the station it stands in (empty while moving). {@link #NEXT_STATION}: the
 * train's next stop, already the following one while it stands in a station. Train values at a station speaker come
 * from the train that started the announcement.
 */
public enum Variable {
	STATION_NAME("station_name", false),
	PLATFORM("platform", true),
	TRAIN_NAME("train_name", false),
	DESTINATION("destination", false),
	NEXT_STATION("next_station", false),
	/** The train's delay as "5 min 30 s": whole minutes and the seconds left over (0-59). 0 when on time. */
	DELAY_MINUTES("delay_minutes", true),
	DELAY_SECONDS("delay_seconds", true),
	/**
	 * Timetable times at the stop (Create Railways Navigator's), as its clock shows them: hour, minute, second
	 * (the second is 0 unless the real clock is on).
	 */
	ARRIVAL_HOUR("arrival_hour", true),
	ARRIVAL_MINUTE("arrival_minute", true),
	ARRIVAL_SECOND("arrival_second", true),
	DEPARTURE_HOUR("departure_hour", true),
	DEPARTURE_MINUTE("departure_minute", true),
	DEPARTURE_SECOND("departure_second", true),
	/** Create Railways Navigator's train line and train category of the schedule section (e.g. "S1", "IC"). */
	LINE("line", false),
	CATEGORY("category", false);

	public final String key;
	public final boolean number;

	Variable(String key, boolean number) {
		this.key = key;
		this.number = number;
	}

	public String translationKey() {
		return "railways_unlimited.rules.variable." + key;
	}

	/**
	 * Kept only so older announcements keep working: not offered when picking, shown with a warning naming the
	 * replacement (or none). A key is never removed or renamed; see {@link RulesLimits#FORMAT}.
	 */
	private static final java.util.Map<Variable, java.util.Optional<Variable>> DEPRECATED = java.util.Map.of();
	/** Keys renamed or merged with the same meaning: old key to new. */
	private static final java.util.Map<String, Variable> RENAMED = java.util.Map.of("current_station", STATION_NAME);

	public boolean deprecated() {
		return DEPRECATED.containsKey(this);
	}

	/** What to use instead of a {@link #deprecated()} value, if anything. */
	@Nullable
	public Variable replacement() {
		return DEPRECATED.getOrDefault(this, java.util.Optional.empty()).orElse(null);
	}

	@Nullable
	public static Variable byKey(String key) {
		for (Variable v : values())
			if (v.key.equals(key))
				return v;
		return RENAMED.get(key);
	}
}
