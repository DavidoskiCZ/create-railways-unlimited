package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

/**
 * Turns a rule into what to play: a list of sound files and pauses. Variables come from the event (the train, the
 * station), functions from the shared library, file names are checked against the sound library.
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

	private static final String[] EXTENSIONS = { "ogg", "wav", "mp3" };
	/** Steps one announcement may run in total, so nested calls cannot blow up. */
	private static final int MAX_STEPS_RUN = 2000;

	private final Map<Variable, String> values;
	private final Map<String, AnnouncementFunction> functions;
	private final Set<String> files;
	private final PausePresets pauses;
	private final List<Item> out = new ArrayList<>();
	private int stepsRun;

	public Announcer(Map<Variable, String> values, List<AnnouncementFunction> functions, Set<String> files,
		PausePresets pauses) {
		this.values = values;
		this.functions = new HashMap<>();
		for (AnnouncementFunction f : functions)
			this.functions.putIfAbsent(f.name, f);
		this.files = files;
		this.pauses = pauses;
	}

	/** Whether the rule's own conditions hold for this event. */
	public boolean matches(Rule rule) {
		return holds(rule.conditions, Map.of());
	}

	public List<Item> announce(Rule rule) {
		out.clear();
		stepsRun = 0;
		run(rule.steps, Map.of(), 0);
		return List.copyOf(out);
	}

	private void run(List<Step> steps, Map<String, String> params, int depth) {
		for (Step step : steps) {
			if (out.size() >= RulesLimits.MAX_OUTPUT || ++stepsRun > MAX_STEPS_RUN)
				return;
			switch (step) {
				case Step.PlayFile s -> {
					if (files.contains(s.path))
						out.add(Item.sound(s.path));
				}
				case Step.PlayByValue s -> {
					String value = resolve(s.value, params);
					for (String part : s.split ? parts(value) : List.of(value)) {
						String file = fileFor(s.folder, part);
						if (file != null && out.size() < RulesLimits.MAX_OUTPUT)
							out.add(Item.sound(file));
					}
				}
				case Step.Pause s -> out.add(Item.pause(switch (s.preset) {
					case SHORT -> pauses.shortMs();
					case MEDIUM -> pauses.mediumMs();
					case LONG -> pauses.longMs();
					case CUSTOM -> Math.clamp(s.millis, 0, RulesLimits.MAX_PAUSE_MS);
				}));
				case Step.If s -> {
					if (depth < RulesLimits.MAX_DEPTH)
						run(holds(s.conditions, params) ? s.then : s.otherwise, params, depth + 1);
				}
				case Step.Call s -> {
					AnnouncementFunction f = functions.get(s.function);
					if (f == null || depth >= RulesLimits.MAX_DEPTH)
						continue;
					Map<String, String> args = new HashMap<>();
					for (int i = 0; i < f.params.size(); i++)
						args.put(f.params.get(i).name(), i < s.args.size() ? resolve(s.args.get(i), params) : "");
					run(f.body, args, depth + 1);
				}
			}
		}
	}

	private boolean holds(List<Condition> conditions, Map<String, String> params) {
		for (Condition c : conditions)
			if (!c.test(resolve(c.left, params), resolve(c.right, params)))
				return false;
		return true;
	}

	public String resolve(ValueRef ref, Map<String, String> params) {
		return switch (ref.kind()) {
			case LITERAL -> ref.text();
			case VARIABLE -> {
				Variable v = Variable.byKey(ref.text());
				yield v == null ? "" : values.getOrDefault(v, "");
			}
			case PARAMETER -> params.getOrDefault(ref.text(), "");
		};
	}

	/** The library file named like the value inside the folder, trying OGG, WAV, MP3 in this order. */
	@Nullable
	private String fileFor(String folder, String value) {
		String name = fileName(value);
		if (name.isEmpty())
			return null;
		String prefix = folder.isEmpty() || folder.endsWith("/") ? folder : folder + "/";
		for (String ext : EXTENSIONS) {
			String path = prefix + name + "." + ext;
			if (files.contains(path))
				return path;
		}
		return null;
	}

	/** A value as a file name: exactly the same text, only characters files cannot have become '_'. */
	/** The runs of letters and the numbers of a value, in order: "S12" = [S, 12], "IC 512" = [IC, 512]. */
	public static List<String> parts(String value) {
		List<String> parts = new ArrayList<>();
		StringBuilder run = new StringBuilder();
		int kind = 0; // 1 letters, 2 digits
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			int k = Character.isDigit(c) ? 2 : Character.isLetter(c) ? 1 : 0;
			if (k != kind && !run.isEmpty()) {
				parts.add(run.toString());
				run.setLength(0);
			}
			kind = k;
			if (k != 0)
				run.append(c);
		}
		if (!run.isEmpty())
			parts.add(run.toString());
		return parts;
	}

	public static String fileName(String value) {
		StringBuilder sb = new StringBuilder();
		for (char c : value.trim().toCharArray())
			sb.append("/\\:*?\"<>|".indexOf(c) >= 0 || c < 32 ? '_' : c);
		return sb.toString();
	}

	/** All files a value could map to, for the editor's warning when more than one exists. */
	public static List<String> candidates(String folder, String value, Set<String> files) {
		String name = fileName(value);
		String prefix = folder.isEmpty() || folder.endsWith("/") ? folder : folder + "/";
		List<String> found = new ArrayList<>();
		for (String ext : EXTENSIONS)
			if (files.contains(prefix + name + "." + ext))
				found.add(prefix + name + "." + ext);
		return found;
	}
}
