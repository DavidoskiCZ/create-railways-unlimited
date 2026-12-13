package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Runs a rule and works out what to play: a list of sound files and pauses. Game variables come from the event (the
 * train, the station), functions from the shared library, file names are checked against the sound library. Nothing
 * can stop it from ending: loops are bounded, and {@link RulesLimits} caps the steps run, depth and output. Problems
 * never stop an announcement; the value in question is empty and, when tracing, a warning is noted.
 */
public final class Announcer {
	/** A sound file to play, or (with {@code path} null) a pause. */
	public record Item(@Nullable String path, int pauseMillis) {
		public static Item sound(String path) {
			return new Item(path, 0);
		}

		public static Item pause(int millis) {
			return new Item(null, millis);
		}
	}

	/** Lengths of the pause presets, in milliseconds. */
	public record PausePresets(int shortMs, int mediumMs, int longMs) {}

	public enum TraceKind { STEP, PLAY, MISSING, WARN }

	/**
	 * One line of the trace shown after trying an announcement: a translation key under "railways_unlimited.trace."
	 * with its arguments, indented by {@code depth}.
	 */
	public record TraceLine(int depth, TraceKind kind, String key, List<String> args) {
		public CompoundTag write() {
			CompoundTag tag = new CompoundTag();
			tag.putInt("Depth", depth);
			tag.putString("Kind", kind.name());
			tag.putString("Key", key);
			ListTag list = new ListTag();
			for (String arg : args)
				list.add(StringTag.valueOf(arg));
			tag.put("Args", list);
			return tag;
		}

		public static TraceLine read(CompoundTag tag) {
			TraceKind kind;
			try {
				kind = TraceKind.valueOf(tag.getString("Kind"));
			} catch (IllegalArgumentException e) {
				kind = TraceKind.STEP;
			}
			List<String> args = new ArrayList<>();
			ListTag list = tag.getList("Args", Tag.TAG_STRING);
			for (int i = 0; i < Math.min(list.size(), 8); i++)
				args.add(RulesLimits.text(list.getString(i)));
			return new TraceLine(Math.clamp(tag.getInt("Depth"), 0, 32), kind,
				RulesLimits.text(tag.getString("Key")), args);
		}
	}

	/** Most trace lines kept, so a long loop does not flood the editor. */
	public static final int MAX_TRACE = 500;

	private static final String[] EXTENSIONS = { "ogg", "wav", "mp3" };

	private enum Flow { NEXT, BREAK, RETURN }

	/** The variables of the announcement or of one function call. */
	private static final class Frame {
		final Map<String, Value> locals = new HashMap<>();
		Value result = Value.EMPTY;
	}

	private final Map<Variable, String> values;
	private final List<AnnouncementFunction> functions;
	private final Set<String> files;
	private final PausePresets pauses;
	private final List<Item> out = new ArrayList<>();
	private int stepsRun;
	/** A limit was reached: everything stops. */
	private boolean stopped;
	@Nullable
	private List<TraceLine> trace;

	public Announcer(Map<Variable, String> values, List<AnnouncementFunction> functions, Set<String> files,
		PausePresets pauses) {
		this.values = values;
		this.functions = functions;
		this.files = files;
		this.pauses = pauses;
	}

	/** Notes what happens in the next {@link #announce(Rule)}, see {@link #trace()}. */
	public Announcer traced() {
		trace = new ArrayList<>();
		return this;
	}

	/** What the last announcement did, when {@link #traced()}. */
	public List<TraceLine> trace() {
		return trace == null ? List.of() : List.copyOf(trace);
	}

	/** Whether the rule's own conditions hold for this event. */
	public boolean matches(Rule rule) {
		return holds(rule.conditions, new Frame());
	}

	public List<Item> announce(Rule rule) {
		out.clear();
		stepsRun = 0;
		stopped = false;
		if (trace != null)
			trace.clear();
		run(rule.steps, new Frame(), 0);
		return List.copyOf(out);
	}

	private Flow run(List<Step> steps, Frame frame, int depth) {
		for (Step step : steps) {
			if (stopped)
				return Flow.RETURN;
			if (out.size() >= RulesLimits.MAX_OUTPUT || ++stepsRun > RulesLimits.MAX_STEPS_RUN) {
				stopped = true;
				warn(depth, "limit");
				return Flow.RETURN;
			}
			Flow flow = step(step, frame, depth);
			if (flow != Flow.NEXT)
				return flow;
		}
		return Flow.NEXT;
	}

	private Flow step(Step step, Frame frame, int depth) {
		switch (step) {
			case Step.PlayFile s -> {
				if (files.contains(s.path)) {
					out.add(Item.sound(s.path));
					note(depth, TraceKind.PLAY, "play", s.path);
				} else
					note(depth, TraceKind.MISSING, "missing", s.path);
			}
			case Step.PlayByValue s -> {
				Value value = resolve(s.value, frame);
				if (value.isEmpty())
					note(depth, TraceKind.WARN, "warn.empty_value");
				for (String item : value.items()) {
					if (out.size() >= RulesLimits.MAX_OUTPUT)
						break;
					String file = fileFor(s.folder, item);
					if (file != null) {
						out.add(Item.sound(file));
						note(depth, TraceKind.PLAY, "play", file);
					} else
						note(depth, TraceKind.MISSING, "missing", prefix(s.folder) + fileName(item) + ".*");
				}
			}
			case Step.Pause s -> {
				int ms = switch (s.preset) {
					case SHORT -> pauses.shortMs();
					case MEDIUM -> pauses.mediumMs();
					case LONG -> pauses.longMs();
					case CUSTOM -> Math.clamp(s.millis, RulesLimits.MIN_PAUSE_MS, RulesLimits.MAX_PAUSE_MS);
				};
				out.add(Item.pause(ms));
				if (ms < 0)
					note(depth, TraceKind.STEP, "overlap", String.valueOf(-ms));
				else
					note(depth, TraceKind.STEP, "pause", String.valueOf(ms));
			}
			case Step.Set s -> {
				Value value = s.fromCall ? call(s.call, frame, depth) : resolve(s.value, frame);
				if (!stopped) {
					frame.locals.put(s.name, value);
					note(depth, TraceKind.STEP, "set", s.name, value.describe());
				}
			}
			case Step.If s -> {
				if (tooDeep(depth))
					return Flow.NEXT;
				for (int i = 0; i < s.branches.size(); i++) {
					Step.If.Branch branch = s.branches.get(i);
					if (holds(branch.conditions, frame)) {
						note(depth, TraceKind.STEP, i == 0 ? "if" : "else_if", String.valueOf(i + 1));
						return run(branch.steps, frame, depth + 1);
					}
				}
				if (s.hasElse) {
					note(depth, TraceKind.STEP, "else");
					return run(s.otherwise, frame, depth + 1);
				}
				note(depth, TraceKind.STEP, "if_none");
			}
			case Step.ForEach s -> {
				if (tooDeep(depth))
					return Flow.NEXT;
				List<String> items = resolve(s.list, frame).items();
				if (items.isEmpty())
					note(depth, TraceKind.STEP, "for_each_empty");
				for (int i = 0; i < items.size() && !stopped; i++) {
					frame.locals.put(s.item, Value.text(items.get(i)));
					if (!s.index.isEmpty())
						frame.locals.put(s.index, Value.number(i + 1));
					note(depth, TraceKind.STEP, "for_each", s.item, Value.text(items.get(i)).describe(),
						String.valueOf(i + 1));
					Flow flow = run(s.body, frame, depth + 1);
					if (flow == Flow.BREAK)
						break;
					if (flow == Flow.RETURN)
						return flow;
				}
			}
			case Step.Repeat s -> {
				if (tooDeep(depth))
					return Flow.NEXT;
				Value count = resolve(s.count, frame);
				Double d = count.number();
				if (d == null) {
					warn(depth, "not_number", count.describe());
					return Flow.NEXT;
				}
				long n = (long) Math.floor(d);
				if (n > RulesLimits.MAX_REPEAT) {
					warn(depth, "repeat_capped", String.valueOf(RulesLimits.MAX_REPEAT));
					n = RulesLimits.MAX_REPEAT;
				}
				for (int i = 1; i <= n && !stopped; i++) {
					if (!s.index.isEmpty())
						frame.locals.put(s.index, Value.number(i));
					note(depth, TraceKind.STEP, "repeat", String.valueOf(i));
					Flow flow = run(s.body, frame, depth + 1);
					if (flow == Flow.BREAK)
						break;
					if (flow == Flow.RETURN)
						return flow;
				}
			}
			case Step.Break s -> {
				note(depth, TraceKind.STEP, "break");
				return Flow.BREAK;
			}
			case Step.Call s -> call(s, frame, depth);
			case Step.Return s -> {
				frame.result = resolve(s.value, frame);
				note(depth, TraceKind.STEP, "return", frame.result.describe());
				return Flow.RETURN;
			}
		}
		return Flow.NEXT;
	}

	/** Runs a function and gives what it returns (empty when it returns nothing). */
	private Value call(Step.Call call, Frame frame, int depth) {
		if (call.builtin) {
			List<Value> args = new ArrayList<>();
			for (ValueRef arg : call.args)
				args.add(resolve(arg, frame));
			Builtin builtin = Builtin.byKey(call.function);
			if (builtin == null) {
				warn(depth, "unknown_function", call.function);
				return Value.EMPTY;
			}
			return builtin.apply(args, (key, warnArgs) -> warn(depth, key, warnArgs));
		}
		AnnouncementFunction f = AnnouncementFunction.find(functions, call);
		if (f == null) {
			warn(depth, "unknown_function", call.function);
			return Value.EMPTY;
		}
		if (tooDeep(depth))
			return Value.EMPTY;
		Frame inner = new Frame();
		for (int i = 0; i < f.params.size(); i++)
			inner.locals.put(f.params.get(i).name(), resolve(f.argFor(call, i), frame));
		if (!f.leftOver(call).isEmpty())
			warn(depth, "removed_param", f.name);
		note(depth, TraceKind.STEP, "call", f.name);
		run(f.body, inner, depth + 1);
		return inner.result;
	}

	private boolean tooDeep(int depth) {
		if (depth < RulesLimits.MAX_DEPTH)
			return false;
		warn(depth, "too_deep", String.valueOf(RulesLimits.MAX_DEPTH));
		return true;
	}

	private boolean holds(Conditions conditions, Frame frame) {
		if (conditions.isEmpty())
			return true;
		for (Condition c : conditions.list) {
			boolean ok = c.test(resolve(c.left, frame), c.op.unary ? Value.EMPTY : resolve(c.right, frame));
			if (ok == conditions.any)
				return ok;
		}
		return !conditions.any;
	}

	private Value resolve(ValueRef ref, Frame frame) {
		return switch (ref.kind()) {
			case LITERAL -> Value.text(ref.text());
			case VARIABLE -> {
				Variable v = Variable.byKey(ref.text());
				yield v == null ? Value.EMPTY : Value.text(values.getOrDefault(v, ""));
			}
			case LOCAL -> frame.locals.getOrDefault(ref.text(), Value.EMPTY);
		};
	}

	private void warn(int depth, String key, String... args) {
		note(depth, TraceKind.WARN, "warn." + key, args);
	}

	private void note(int depth, TraceKind kind, String key, String... args) {
		if (trace != null && trace.size() < MAX_TRACE)
			trace.add(new TraceLine(depth, kind, key, List.of(args)));
	}

	/**
	 * The folder as library paths start: without leading slashes ("/numbers/" is "numbers/"), "\" as "/", ending
	 * with "/" unless empty.
	 */
	static String prefix(String folder) {
		String f = folder.trim().replace('\\', '/');
		while (f.startsWith("/"))
			f = f.substring(1);
		return f.isEmpty() || f.endsWith("/") ? f : f + "/";
	}

	/** The library file named like the value inside the folder, trying OGG, WAV, MP3 in this order. */
	@Nullable
	private String fileFor(String folder, String value) {
		String name = fileName(value);
		if (name.isEmpty())
			return null;
		for (String ext : EXTENSIONS) {
			String path = prefix(folder) + name + "." + ext;
			if (files.contains(path))
				return path;
		}
		return null;
	}

	/** A value as a file name: exactly the same text, only characters files cannot have become '_'. */
	public static String fileName(String value) {
		StringBuilder sb = new StringBuilder();
		for (char c : value.trim().toCharArray())
			sb.append("/\\:*?\"<>|".indexOf(c) >= 0 || c < 32 ? '_' : c);
		return sb.toString();
	}

	/** All files a value could map to, for the editor's warning when more than one exists. */
	public static List<String> candidates(String folder, String value, Set<String> files) {
		String name = fileName(value);
		List<String> found = new ArrayList<>();
		for (String ext : EXTENSIONS)
			if (files.contains(prefix(folder) + name + "." + ext))
				found.add(prefix(folder) + name + "." + ext);
		return found;
	}
}
