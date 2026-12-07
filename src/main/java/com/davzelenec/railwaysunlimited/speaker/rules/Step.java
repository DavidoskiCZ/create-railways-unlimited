package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** One step of an announcement. Steps are plain data: they pick files and pauses, nothing is executed as code. */
public abstract sealed class Step {
	public enum Type { PLAY_FILE, PLAY_BY_VALUE, PAUSE, IF, CALL }

	public abstract Type type();

	public abstract Step copy();

	protected abstract void writeFields(CompoundTag tag);

	public final CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Type", type().name());
		writeFields(tag);
		return tag;
	}

	public static Step create(Type type) {
		return switch (type) {
			case PLAY_FILE -> new PlayFile();
			case PLAY_BY_VALUE -> new PlayByValue();
			case PAUSE -> new Pause();
			case IF -> new If();
			case CALL -> new Call();
		};
	}

	@Nullable
	static Step read(CompoundTag tag, int depth) {
		Type type;
		try {
			type = Type.valueOf(tag.getString("Type"));
		} catch (IllegalArgumentException e) {
			return null;
		}
		return switch (type) {
			case PLAY_FILE -> {
				PlayFile s = new PlayFile();
				s.path = RulesLimits.text(tag.getString("Path"));
				yield s;
			}
			case PLAY_BY_VALUE -> {
				PlayByValue s = new PlayByValue();
				s.folder = RulesLimits.text(tag.getString("Folder"));
				s.value = ValueRef.read(tag.getCompound("Value"));
				s.split = tag.getBoolean("Split");
				yield s;
			}
			case PAUSE -> {
				Pause s = new Pause();
				try {
					s.preset = Pause.Preset.valueOf(tag.getString("Preset"));
				} catch (IllegalArgumentException ignored) {
					// keep the default
				}
				s.millis = Math.clamp(tag.getInt("Millis"), 0, RulesLimits.MAX_PAUSE_MS);
				yield s;
			}
			case IF -> {
				If s = new If();
				s.conditions = readConditions(tag.getList("Conditions", Tag.TAG_COMPOUND));
				if (depth < RulesLimits.MAX_DEPTH) {
					s.then = readSteps(tag.getList("Then", Tag.TAG_COMPOUND), depth + 1);
					s.otherwise = readSteps(tag.getList("Else", Tag.TAG_COMPOUND), depth + 1);
				}
				yield s;
			}
			case CALL -> {
				Call s = new Call();
				s.function = RulesLimits.text(tag.getString("Function"));
				ListTag args = tag.getList("Args", Tag.TAG_COMPOUND);
				for (int i = 0; i < Math.min(args.size(), RulesLimits.MAX_PARAMS); i++)
					s.args.add(ValueRef.read(args.getCompound(i)));
				yield s;
			}
		};
	}

	public static ListTag writeSteps(List<Step> steps) {
		ListTag list = new ListTag();
		for (Step step : steps)
			list.add(step.write());
		return list;
	}

	public static List<Step> readSteps(ListTag list, int depth) {
		List<Step> steps = new ArrayList<>();
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_STEPS); i++) {
			Step step = read(list.getCompound(i), depth);
			if (step != null)
				steps.add(step);
		}
		return steps;
	}

	public static ListTag writeConditions(List<Condition> conditions) {
		ListTag list = new ListTag();
		for (Condition c : conditions)
			list.add(c.write());
		return list;
	}

	public static List<Condition> readConditions(ListTag list) {
		List<Condition> conditions = new ArrayList<>();
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_CONDITIONS); i++)
			conditions.add(Condition.read(list.getCompound(i)));
		return conditions;
	}

	public static List<Step> copySteps(List<Step> steps) {
		List<Step> copy = new ArrayList<>();
		for (Step step : steps)
			copy.add(step.copy());
		return copy;
	}

	public static List<Condition> copyConditions(List<Condition> conditions) {
		List<Condition> copy = new ArrayList<>();
		for (Condition c : conditions)
			copy.add(c.copy());
		return copy;
	}

	/** Plays one chosen file of the sound library. */
	public static final class PlayFile extends Step {
		public String path = "";

		@Override
		public Type type() {
			return Type.PLAY_FILE;
		}

		@Override
		public Step copy() {
			PlayFile s = new PlayFile();
			s.path = path;
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.putString("Path", path);
		}
	}

	/**
	 * Plays the file named like a value, e.g. folder "stations/" + next station = "stations/Main Station.ogg". Split:
	 * one file for each run of letters and each number in it, e.g. "S12" = "S" and "12", "IC 512" = "IC" and "512"
	 * (anything else only separates).
	 */
	public static final class PlayByValue extends Step {
		public String folder = "";
		public ValueRef value = ValueRef.variable(Variable.NEXT_STATION);
		public boolean split;

		@Override
		public Type type() {
			return Type.PLAY_BY_VALUE;
		}

		@Override
		public Step copy() {
			PlayByValue s = new PlayByValue();
			s.folder = folder;
			s.value = value;
			s.split = split;
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.putString("Folder", folder);
			tag.put("Value", value.write());
			if (split)
				tag.putBoolean("Split", true);
		}
	}

	/** A gap between recordings: a preset length (set in the server config) or a custom one in milliseconds. */
	public static final class Pause extends Step {
		public enum Preset { SHORT, MEDIUM, LONG, CUSTOM }

		public Preset preset = Preset.SHORT;
		public int millis = 500;

		@Override
		public Type type() {
			return Type.PAUSE;
		}

		@Override
		public Step copy() {
			Pause s = new Pause();
			s.preset = preset;
			s.millis = millis;
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.putString("Preset", preset.name());
			tag.putInt("Millis", millis);
		}
	}

	/** Runs {@code then} when all conditions hold, otherwise {@code otherwise}. */
	public static final class If extends Step {
		public List<Condition> conditions = new ArrayList<>(List.of(new Condition()));
		public List<Step> then = new ArrayList<>();
		public List<Step> otherwise = new ArrayList<>();

		@Override
		public Type type() {
			return Type.IF;
		}

		@Override
		public Step copy() {
			If s = new If();
			s.conditions = copyConditions(conditions);
			s.then = copySteps(then);
			s.otherwise = copySteps(otherwise);
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.put("Conditions", writeConditions(conditions));
			tag.put("Then", writeSteps(then));
			tag.put("Else", writeSteps(otherwise));
		}
	}

	/** Runs a function of the shared library with the given arguments. */
	public static final class Call extends Step {
		public String function = "";
		public List<ValueRef> args = new ArrayList<>();

		@Override
		public Type type() {
			return Type.CALL;
		}

		@Override
		public Step copy() {
			Call s = new Call();
			s.function = function;
			s.args = new ArrayList<>(args);
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.putString("Function", function);
			ListTag list = new ListTag();
			for (ValueRef arg : args)
				list.add(arg.write());
			tag.put("Args", list);
		}
	}
}
