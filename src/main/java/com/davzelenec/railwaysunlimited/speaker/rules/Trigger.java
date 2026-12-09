package com.davzelenec.railwaysunlimited.speaker.rules;

import net.minecraft.nbt.CompoundTag;

/** When a rule plays. "Approaching" triggers fire a set time or distance before the event. */
public final class Trigger {
	public enum Type {
		// speakers linked to stations
		STATION_TRAIN_APPROACHING("station_train_approaching", true, true),
		STATION_DEPARTURE_SOON("station_departure_soon", true, false),
		STATION_TRAIN_PASSING("station_train_passing", true, true),
		STATION_PERIODIC("station_periodic", true, false),
		STATION_TRAIN_DELAYED("station_train_delayed", true, false),
		// speakers on trains
		TRAIN_APPROACHING_STATION("train_approaching_station", false, true),
		TRAIN_DEPARTURE_SOON("train_departure_soon", false, false),
		TRAIN_DEPARTED("train_departed", false, true),
		TRAIN_PASSING_STATION("train_passing_station", false, true),
		TRAIN_PERIODIC("train_periodic", false, false),
		TRAIN_DELAYED("train_delayed", false, false);

		public final String key;
		public final boolean station;
		/** Can be measured in blocks as well as in seconds. */
		public final boolean distance;

		Type(String key, boolean station, boolean distance) {
			this.key = key;
			this.station = station;
			this.distance = distance;
		}

		/**
		 * "Every N seconds": plays wherever the speaker is (at a station, alone, on a train), whichever list it was
		 * picked from; turn the announcement off to silence it.
		 */
		public boolean periodic() {
			return this == STATION_PERIODIC || this == TRAIN_PERIODIC;
		}

		/** Can play for a speaker of this kind (linked to stations, or on a train / alone). */
		public boolean playsFor(boolean stationMode) {
			return periodic() || station == stationMode;
		}

		public String translationKey() {
			return "railways_unlimited.rules.trigger." + key;
		}

		/**
		 * Can be picked in the editor. Passing needs waypoints, which only Steam 'n' Rails adds to schedules
		 * ("Waypoint through Station"); without it such a trigger would never play.
		 */
		public boolean available() {
			if (this == STATION_TRAIN_PASSING || this == TRAIN_PASSING_STATION)
				return net.neoforged.fml.ModList.get().isLoaded("railways");
			return true;
		}

		/** Plays each time the delay grows by another {@code amount} seconds. */
		public boolean delay() {
			return this == STATION_TRAIN_DELAYED || this == TRAIN_DELAYED;
		}

		public boolean hasAmount() {
			return true;
		}

		/** "Departed" and passing may play right away / at the moment (0); the others need at least 1. */
		public int minAmount() {
			return this == TRAIN_DEPARTED || this == STATION_TRAIN_PASSING || this == TRAIN_PASSING_STATION ? 0 : 1;
		}
	}

	public enum Unit { SECONDS, BLOCKS }

	public Type type = Type.STATION_TRAIN_APPROACHING;
	public int amount = 30;
	public Unit unit = Unit.SECONDS;

	public Trigger copy() {
		Trigger t = new Trigger();
		t.type = type;
		t.amount = amount;
		t.unit = unit;
		return t;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Type", type.name());
		tag.putInt("Amount", amount);
		tag.putString("Unit", unit.name());
		return tag;
	}

	public static Trigger read(CompoundTag tag) {
		Trigger t = new Trigger();
		try {
			t.type = Type.valueOf(tag.getString("Type"));
		} catch (IllegalArgumentException ignored) {
			// keep the default
		}
		t.amount = Math.clamp(tag.getInt("Amount"), t.type.minAmount(), 3600);
		t.unit = "BLOCKS".equals(tag.getString("Unit")) && t.type.distance ? Unit.BLOCKS : Unit.SECONDS;
		return t;
	}
}
