package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * One step of an announcement, picked from predefined blocks (nobody types code). Blocks with steps inside ("if",
 * the loops) hold their {@link #bodies()}.
 */
public abstract sealed class Step {
	public enum Type { PLAY_FILE, PLAY_BY_VALUE, PAUSE, SET, IF, FOR_EACH, REPEAT, BREAK, CALL, RETURN }

	public abstract Type type();

	public abstract Step copy();

	protected abstract void writeFields(CompoundTag tag);

	/** The step lists inside this step, in the order they are shown; none for a simple step. */
	public List<List<Step>> bodies() {
		return List.of();
	}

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
			case SET -> new Set();
			case IF -> new If();
			case FOR_EACH -> new ForEach();
			case REPEAT -> new Repeat();
			case BREAK -> new Break();
			case CALL -> new Call();
			case RETURN -> new Return();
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
		boolean deeper = depth < RulesLimits.MAX_DEPTH;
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
			case SET -> {
				Set s = new Set();
				s.name = RulesLimits.name(tag.getString("Name"));
				s.fromCall = tag.getBoolean("FromCall");
				s.value = ValueRef.read(tag.getCompound("Value"));
				s.call = Call.readCall(tag.getCompound("Call"));
				yield s;
			}
			case IF -> {
				If s = new If();
				s.branches.clear();
				ListTag branches = tag.getList("Branches", Tag.TAG_COMPOUND);
				for (int i = 0; i < Math.min(branches.size(), RulesLimits.MAX_BRANCHES); i++) {
					CompoundTag b = branches.getCompound(i);
					If.Branch branch = new If.Branch();
					branch.conditions = Conditions.read(b.getCompound("Conditions"));
					if (deeper)
						branch.steps = readSteps(b.getList("Steps", Tag.TAG_COMPOUND), depth + 1);
					s.branches.add(branch);
				}
				if (s.branches.isEmpty())
					s.branches.add(new If.Branch());
				s.hasElse = tag.getBoolean("HasElse");
				if (deeper && s.hasElse)
					s.otherwise = readSteps(tag.getList("Else", Tag.TAG_COMPOUND), depth + 1);
				yield s;
			}
			case FOR_EACH -> {
				ForEach s = new ForEach();
				s.list = ValueRef.read(tag.getCompound("List"));
				s.item = RulesLimits.name(tag.getString("Item"));
				s.index = RulesLimits.name(tag.getString("Index"));
				if (deeper)
					s.body = readSteps(tag.getList("Body", Tag.TAG_COMPOUND), depth + 1);
				yield s;
			}
			case REPEAT -> {
				Repeat s = new Repeat();
				s.count = ValueRef.read(tag.getCompound("Count"));
				s.index = RulesLimits.name(tag.getString("Index"));
				if (deeper)
					s.body = readSteps(tag.getList("Body", Tag.TAG_COMPOUND), depth + 1);
				yield s;
			}
			case BREAK -> new Break();
			case CALL -> Call.readCall(tag);
			case RETURN -> {
				Return s = new Return();
				s.value = ValueRef.read(tag.getCompound("Value"));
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

	public static List<Step> copySteps(List<Step> steps) {
		List<Step> copy = new ArrayList<>();
		for (Step step : steps)
			copy.add(step.copy());
		return copy;
	}

	/** Every step of the list and of the blocks inside it, depth first. */
	public static void forEachDeep(List<Step> steps, java.util.function.Consumer<Step> action) {
		for (Step step : steps) {
			action.accept(step);
			for (List<Step> body : step.bodies())
				forEachDeep(body, action);
		}
	}

	/** Names of the variables the steps set (and loops fill), in the order they first appear. */
	public static List<String> localNames(List<Step> steps) {
		java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
		forEachDeep(steps, step -> {
			switch (step) {
				case Set s -> names.add(s.name);
				case ForEach s -> {
					names.add(s.item);
					names.add(s.index);
				}
				case Repeat s -> names.add(s.index);
				default -> {}
			}
		});
		names.remove("");
		return List.copyOf(names);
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
	 * Plays the file named like a value, e.g. folder "stations/" + next station = "stations/Main Station.ogg". A list
	 * plays the file of each item in turn.
	 */
	public static final class PlayByValue extends Step {
		public String folder = "";
		public ValueRef value = ValueRef.variable(Variable.NEXT_STATION);

		@Override
		public Type type() {
			return Type.PLAY_BY_VALUE;
		}

		@Override
		public Step copy() {
			PlayByValue s = new PlayByValue();
			s.folder = folder;
			s.value = value;
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.putString("Folder", folder);
			tag.put("Value", value.write());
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

	/** "x = value" or "x = result of a function". The variable lives until the announcement or function ends. */
	public static final class Set extends Step {
		public String name = "x";
		public boolean fromCall;
		public ValueRef value = ValueRef.EMPTY;
		public Call call = new Call();

		@Override
		public Type type() {
			return Type.SET;
		}

		@Override
		public Step copy() {
			Set s = new Set();
			s.name = name;
			s.fromCall = fromCall;
			s.value = value;
			s.call = (Call) call.copy();
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.putString("Name", name);
			tag.putBoolean("FromCall", fromCall);
			tag.put("Value", value.write());
			CompoundTag call = new CompoundTag();
			this.call.writeFields(call);
			tag.put("Call", call);
		}
	}

	/** "if ... else if ... else": runs the steps of the first branch whose conditions hold. */
	public static final class If extends Step {
		public static final class Branch {
			public Conditions conditions = Conditions.of(new Condition());
			public List<Step> steps = new ArrayList<>();

			public Branch copy() {
				Branch b = new Branch();
				b.conditions = conditions.copy();
				b.steps = copySteps(steps);
				return b;
			}
		}

		public List<Branch> branches = new ArrayList<>(List.of(new Branch()));
		public boolean hasElse;
		public List<Step> otherwise = new ArrayList<>();

		@Override
		public Type type() {
			return Type.IF;
		}

		@Override
		public List<List<Step>> bodies() {
			List<List<Step>> bodies = new ArrayList<>();
			for (Branch b : branches)
				bodies.add(b.steps);
			if (hasElse)
				bodies.add(otherwise);
			return bodies;
		}

		@Override
		public Step copy() {
			If s = new If();
			s.branches = new ArrayList<>();
			for (Branch b : branches)
				s.branches.add(b.copy());
			s.hasElse = hasElse;
			s.otherwise = copySteps(otherwise);
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			ListTag list = new ListTag();
			for (Branch b : branches) {
				CompoundTag bt = new CompoundTag();
				bt.put("Conditions", b.conditions.write());
				bt.put("Steps", writeSteps(b.steps));
				list.add(bt);
			}
			tag.put("Branches", list);
			if (hasElse) {
				tag.putBoolean("HasElse", true);
				tag.put("Else", writeSteps(otherwise));
			}
		}
	}

	/** "for each item in list": runs the body once per item, with its position (from 1) in {@link #index}. */
	public static final class ForEach extends Step {
		public ValueRef list = ValueRef.EMPTY;
		public String item = "item";
		/** Variable for the position, empty for none. */
		public String index = "";
		public List<Step> body = new ArrayList<>();

		@Override
		public Type type() {
			return Type.FOR_EACH;
		}

		@Override
		public List<List<Step>> bodies() {
			return List.of(body);
		}

		@Override
		public Step copy() {
			ForEach s = new ForEach();
			s.list = list;
			s.item = item;
			s.index = index;
			s.body = copySteps(body);
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.put("List", list.write());
			tag.putString("Item", item);
			tag.putString("Index", index);
			tag.put("Body", writeSteps(body));
		}
	}

	/** "repeat n times", n at most {@link RulesLimits#MAX_REPEAT}; the round (from 1) in {@link #index}. */
	public static final class Repeat extends Step {
		public ValueRef count = ValueRef.literal("2");
		public String index = "";
		public List<Step> body = new ArrayList<>();

		@Override
		public Type type() {
			return Type.REPEAT;
		}

		@Override
		public List<List<Step>> bodies() {
			return List.of(body);
		}

		@Override
		public Step copy() {
			Repeat s = new Repeat();
			s.count = count;
			s.index = index;
			s.body = copySteps(body);
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.put("Count", count.write());
			tag.putString("Index", index);
			tag.put("Body", writeSteps(body));
		}
	}

	/** Leaves the loop it is in. */
	public static final class Break extends Step {
		@Override
		public Type type() {
			return Type.BREAK;
		}

		@Override
		public Step copy() {
			return new Break();
		}

		@Override
		protected void writeFields(CompoundTag tag) {}
	}

	/**
	 * Runs a function: one of the shared library or (with {@link #builtin}) one that comes with the mod. As a step it
	 * plays what the function plays; {@link Set} keeps what it returns.
	 */
	public static final class Call extends Step {
		public boolean builtin;
		/** The key of a built-in function; for a shared one its name when the call was made (found by it if the id is not). */
		public String function = "";
		/** The shared function called, 0 when not known (calls saved before ids): then it is found by name. */
		public long functionId;
		/** In the order of the parameters of a built-in function; for a shared one see {@link #argParams}. */
		public List<ValueRef> args = new ArrayList<>();
		/** For a shared function: the id of the parameter each of {@link #args} is for. */
		public List<Long> argParams = new ArrayList<>();

		@Override
		public Type type() {
			return Type.CALL;
		}

		@Override
		public Step copy() {
			Call s = new Call();
			s.builtin = builtin;
			s.function = function;
			s.functionId = functionId;
			s.args = new ArrayList<>(args);
			s.argParams = new ArrayList<>(argParams);
			return s;
		}

		/** The value handed to the parameter with this id, null when none is. */
		@Nullable
		public ValueRef arg(long param) {
			for (int i = 0; i < Math.min(args.size(), argParams.size()); i++)
				if (argParams.get(i) == param)
					return args.get(i);
			return null;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			if (builtin)
				tag.putBoolean("Builtin", true);
			tag.putString("Function", function);
			if (!builtin && functionId != 0)
				tag.putLong("FunctionId", functionId);
			ListTag list = new ListTag();
			for (int i = 0; i < args.size(); i++) {
				CompoundTag arg = args.get(i).write();
				if (!builtin && i < argParams.size())
					arg.putLong("Param", argParams.get(i));
				list.add(arg);
			}
			tag.put("Args", list);
		}

		static Call readCall(CompoundTag tag) {
			Call s = new Call();
			s.builtin = tag.getBoolean("Builtin");
			s.function = RulesLimits.name(tag.getString("Function"));
			s.functionId = s.builtin ? 0 : tag.getLong("FunctionId");
			ListTag args = tag.getList("Args", Tag.TAG_COMPOUND);
			for (int i = 0; i < Math.min(args.size(), RulesLimits.MAX_PARAMS); i++) {
				CompoundTag arg = args.getCompound(i);
				s.args.add(ValueRef.read(arg));
				if (!s.builtin) // saved before ids: by position, which old parameters have as id (1, 2, ...)
					s.argParams.add(arg.contains("Param") ? arg.getLong("Param") : i + 1);
			}
			return s;
		}
	}

	/** In a function: ends it and hands back the value. In an announcement: ends the announcement. */
	public static final class Return extends Step {
		public ValueRef value = ValueRef.EMPTY;

		@Override
		public Type type() {
			return Type.RETURN;
		}

		@Override
		public Step copy() {
			Return s = new Return();
			s.value = value;
			return s;
		}

		@Override
		protected void writeFields(CompoundTag tag) {
			tag.put("Value", value.write());
		}
	}
}
