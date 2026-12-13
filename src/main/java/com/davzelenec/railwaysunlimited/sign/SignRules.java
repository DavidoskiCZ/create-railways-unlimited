package com.davzelenec.railwaysunlimited.sign;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * What a speed sign tells trains: rules "when [condition] → [action]". A condition that holds beats "always" (see
 * {@link #evaluate}); when no rule applies the sign says nothing to the train. The sign shows every rule: a board for each, with a
 * plate under it naming its condition.
 */
public record SignRules(List<Rule> rules) {
	/** As many as fit on a sign. */
	public static final int MAX_RULES = 4;
	public static final int MIN_SPEED = 10;
	public static final int MAX_SPEED = 300;

	/** A new sign cancels all limits. */
	public static final SignRules DEFAULT = new SignRules(List.of(new Rule(Condition.ALWAYS, Action.CANCEL)));

	/** What is known about the train reading the sign; conditions about trains do not hold without one. */
	public record TrainContext(boolean passenger, boolean diverging) {}

	public enum Condition {
		ALWAYS,
		/** Rain or snow, also during a thunderstorm. */
		RAIN,
		THUNDER,
		DAY,
		NIGHT,
		/** A train with seats. */
		PASSENGER,
		/** A train without seats. */
		FREIGHT,
		/** The train takes a branch (not the straightest way) at the first switch past the sign. */
		DIVERGING;

		/** Ticks of the day when night starts and ends (when monsters may spawn). */
		private static final int NIGHT_START = 13000;
		private static final int NIGHT_END = 23000;

		/** {@code level} may be null for conditions that are {@link #fixed()}. */
		public boolean holds(@Nullable Level level, @Nullable TrainContext train) {
			return switch (this) {
				case ALWAYS -> true;
				case RAIN -> level.isRaining();
				case THUNDER -> level.isThundering();
				case DAY -> !isNight(level);
				case NIGHT -> isNight(level);
				case PASSENGER -> train != null && train.passenger();
				case FREIGHT -> train != null && !train.passenger();
				case DIVERGING -> train != null && train.diverging();
			};
		}

		/** Given by the train and its route, not by the weather or the time: the same on every run. */
		public boolean fixed() {
			return this == ALWAYS || this == PASSENGER || this == FREIGHT || this == DIVERGING;
		}

		private static boolean isNight(Level level) {
			long time = level.getDayTime() % 24000;
			return time >= NIGHT_START && time < NIGHT_END;
		}

		static Condition byIndex(int index) {
			Condition[] values = values();
			return values[Mth.clamp(index, 0, values.length - 1)];
		}
	}

	/** Limit the speed to {@code speed} km/h, or cancel all limits. */
	public record Action(boolean limit, int speed) {
		public static final Action CANCEL = new Action(false, 0);
		public static final StreamCodec<ByteBuf, Action> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, Action::limit,
			ByteBufCodecs.VAR_INT, Action::speed,
			Action::new);

		public Action {
			speed = limit ? clampSpeed(speed) : 0;
		}

		public static Action limit(int speed) {
			return new Action(true, speed);
		}
	}

	public record Rule(Condition condition, Action action) {
		public static final StreamCodec<ByteBuf, Rule> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT.map(Condition::byIndex, Condition::ordinal), Rule::condition,
			Action.STREAM_CODEC, Rule::action,
			Rule::new);
	}

	public static final StreamCodec<ByteBuf, SignRules> STREAM_CODEC = StreamCodec.composite(
		Rule.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_RULES)), SignRules::rules,
		SignRules::new);

	public SignRules {
		rules = List.copyOf(rules.size() > MAX_RULES ? rules.subList(0, MAX_RULES) : rules);
	}

	/** Within the range. */
	public static int clampSpeed(int speed) {
		return Mth.clamp(speed, MIN_SPEED, MAX_SPEED);
	}

	/**
	 * What the sign says to this train now, or null when no rule applies. A rule with a condition that holds beats
	 * one for always, wherever they are: the first such from the top wins, and only when none holds does the first
	 * rule for always apply.
	 */
	@Nullable
	public Action evaluate(Level level, @Nullable TrainContext train) {
		Rule rule = decide(level, train, false);
		return rule == null ? null : rule.action;
	}

	/**
	 * What the sign says to this train in any weather and at any time: only the conditions given by the train and
	 * its route count (kind of train, the way at the switch). For the timetable.
	 */
	@Nullable
	public Action baseline(@Nullable TrainContext train) {
		Rule rule = decide(null, train, true);
		return rule == null ? null : rule.action;
	}

	/** The rule that applies, or null; with {@code fixedOnly} conditions of weather and time never hold. */
	@Nullable
	public Rule decide(@Nullable Level level, @Nullable TrainContext train, boolean fixedOnly) {
		Rule always = null;
		for (Rule rule : rules) {
			if (rule.condition == Condition.ALWAYS) {
				if (always == null)
					always = rule;
			} else if ((rule.condition.fixed() || !fixedOnly && level != null) && rule.condition.holds(level, train))
				return rule;
		}
		return always;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		ListTag list = new ListTag();
		for (Rule rule : rules) {
			CompoundTag entry = new CompoundTag();
			entry.putString("When", rule.condition.name());
			entry.putBoolean("Limit", rule.action.limit());
			entry.putInt("Speed", rule.action.speed());
			list.add(entry);
		}
		tag.put("Rules", list);
		return tag;
	}

	/** Unknown conditions (from a newer version or damaged data) are left out. */
	public static SignRules read(CompoundTag tag) {
		if (!tag.contains("Rules", Tag.TAG_LIST))
			return DEFAULT;
		List<Rule> rules = new ArrayList<>();
		ListTag list = tag.getList("Rules", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size() && rules.size() < MAX_RULES; i++) {
			CompoundTag entry = list.getCompound(i);
			Condition condition;
			try {
				condition = Condition.valueOf(entry.getString("When"));
			} catch (IllegalArgumentException e) {
				continue;
			}
			rules.add(new Rule(condition, new Action(entry.getBoolean("Limit"), entry.getInt("Speed"))));
		}
		return new SignRules(rules);
	}

	/** km/h to Create's speed unit, blocks per tick. */
	public static double blocksPerTick(int kmh) {
		return kmh / 3.6 / 20;
	}
}
