package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction.ParamType;

/**
 * Functions that come with the mod: everyone can use them, nobody can change them. They only work with values (no
 * sounds) and know no language, so "125" splits into digits or place values, never into words. Each is stored by its
 * fixed {@link #key}; the editor shows a translated name.
 */
public enum Builtin {
	// text
	LENGTH("length", Group.TEXT, ParamType.NUMBER, p("text"),
		(a, w) -> Value.number(a.get(0).text().codePointCount(0, a.get(0).text().length()))),
	SUBSTRING("substring", Group.TEXT, ParamType.TEXT, p("text", "from", "count"), (a, w) -> {
		int[] cps = a.get(0).text().codePoints().toArray();
		Integer from = whole(a.get(1), "from", w);
		if (from == null)
			return Value.EMPTY;
		Integer count = a.get(2).isEmpty() ? Integer.valueOf(cps.length) : whole(a.get(2), "count", w);
		if (count == null)
			return Value.EMPTY;
		int start = Math.max(from, 1) - 1;
		int end = (int) Math.min((long) start + Math.max(count, 0), cps.length);
		return start >= end ? Value.EMPTY : Value.text(new String(cps, start, end - start));
	}),
	CONCAT("concat", Group.TEXT, ParamType.TEXT, p("a", "b", "c", "d"),
		(a, w) -> Value.text(a.get(0).text() + a.get(1).text() + a.get(2).text() + a.get(3).text())),
	UPPER("upper", Group.TEXT, ParamType.TEXT, p("text"),
		(a, w) -> Value.text(a.get(0).text().toUpperCase(Locale.ROOT))),
	LOWER("lower", Group.TEXT, ParamType.TEXT, p("text"),
		(a, w) -> Value.text(a.get(0).text().toLowerCase(Locale.ROOT))),
	TRIM("trim", Group.TEXT, ParamType.TEXT, p("text"), (a, w) -> Value.text(a.get(0).text().strip())),
	REPLACE("replace", Group.TEXT, ParamType.TEXT, p("text", "what", "with"), (a, w) -> a.get(1).text().isEmpty()
		? Value.text(a.get(0).text()) : Value.text(a.get(0).text().replace(a.get(1).text(), a.get(2).text()))),
	CONTAINS("contains", Group.TEXT, ParamType.TEXT, p("text", "what"),
		(a, w) -> bool(a.get(0).text().contains(a.get(1).text()))),
	STARTS_WITH("starts_with", Group.TEXT, ParamType.TEXT, p("text", "what"),
		(a, w) -> bool(a.get(0).text().startsWith(a.get(1).text()))),
	ENDS_WITH("ends_with", Group.TEXT, ParamType.TEXT, p("text", "what"),
		(a, w) -> bool(a.get(0).text().endsWith(a.get(1).text()))),
	// lists
	COUNT("count", Group.LIST, ParamType.NUMBER, p("list"), (a, w) -> Value.number(a.get(0).items().size())),
	ITEM("item", Group.LIST, ParamType.TEXT, p("list", "position"), (a, w) -> {
		List<String> items = a.get(0).items();
		Integer pos = whole(a.get(1), "position", w);
		if (pos == null)
			return Value.EMPTY;
		if (pos < 1 || pos > items.size()) {
			w.warn("position", String.valueOf(pos), String.valueOf(items.size()));
			return Value.EMPTY;
		}
		return Value.text(items.get(pos - 1));
	}),
	FIRST("first", Group.LIST, ParamType.TEXT, p("list"),
		(a, w) -> a.get(0).items().isEmpty() ? Value.EMPTY : Value.text(a.get(0).items().getFirst())),
	LAST("last", Group.LIST, ParamType.TEXT, p("list"),
		(a, w) -> a.get(0).items().isEmpty() ? Value.EMPTY : Value.text(a.get(0).items().getLast())),
	JOIN("join", Group.LIST, ParamType.TEXT, p("list", "separator"),
		(a, w) -> Value.text(String.join(a.get(1).text(), a.get(0).items()))),
	MAKE_LIST("make_list", Group.LIST, ParamType.LIST, p("a", "b", "c", "d", "e", "f"), (a, w) -> {
		List<String> items = new ArrayList<>();
		for (Value v : a)
			items.addAll(v.items());
		return Value.list(items);
	}),
	APPEND("append", Group.LIST, ParamType.LIST, p("list", "value"), (a, w) -> {
		List<String> items = new ArrayList<>(a.get(0).items());
		items.addAll(a.get(1).items());
		if (items.size() > RulesLimits.MAX_LIST)
			w.warn("list_full", String.valueOf(RulesLimits.MAX_LIST));
		return Value.list(items);
	}),
	SPLIT_LETTERS_DIGITS("split_letters_digits", Group.LIST, ParamType.LIST, p("text"), (a, w) -> {
		List<String> parts = new ArrayList<>();
		StringBuilder part = new StringBuilder();
		int kind = 0; // 1 letters, 2 digits
		for (int c : a.get(0).text().codePoints().toArray()) {
			int k = Character.isDigit(c) ? 2 : Character.isLetter(c) ? 1 : 0;
			if (k != kind && !part.isEmpty()) {
				parts.add(part.toString());
				part.setLength(0);
			}
			if (k != 0)
				part.appendCodePoint(c);
			kind = k;
		}
		if (!part.isEmpty())
			parts.add(part.toString());
		return Value.list(parts);
	}),
	/** Empty separator: each character, spaces left out. A space: words, however many spaces between them. */
	SPLIT("split", Group.LIST, ParamType.LIST, p("text", "separator"), (a, w) -> {
		String text = a.get(0).text();
		String separator = a.get(1).text();
		List<String> items = new ArrayList<>();
		if (separator.isEmpty())
			text.codePoints().filter(c -> !Character.isWhitespace(c))
				.forEach(c -> items.add(new String(Character.toChars(c))));
		else if (separator.isBlank()) {
			for (String part : text.trim().split("\\s+"))
				if (!part.isEmpty())
					items.add(part);
		} else
			for (String part : text.split(java.util.regex.Pattern.quote(separator), -1))
				items.add(part.trim());
		return Value.list(items);
	}),
	// numbers
	ADD("add", Group.NUMBER, ParamType.NUMBER, p("a", "b"), (a, w) -> math(a, w, (x, y) -> x + y)),
	SUBTRACT("subtract", Group.NUMBER, ParamType.NUMBER, p("a", "b"), (a, w) -> math(a, w, (x, y) -> x - y)),
	MULTIPLY("multiply", Group.NUMBER, ParamType.NUMBER, p("a", "b"), (a, w) -> math(a, w, (x, y) -> x * y)),
	DIVIDE("divide", Group.NUMBER, ParamType.NUMBER, p("a", "b"), (a, w) -> {
		if (isZero(a.get(1))) {
			w.warn("divide_zero");
			return Value.EMPTY;
		}
		return math(a, w, (x, y) -> x / y);
	}),
	MOD("mod", Group.NUMBER, ParamType.NUMBER, p("a", "b"), (a, w) -> {
		if (isZero(a.get(1))) {
			w.warn("divide_zero");
			return Value.EMPTY;
		}
		return math(a, w, (x, y) -> x % y);
	}),
	ROUND("round", Group.NUMBER, ParamType.NUMBER, p("number"), (a, w) -> {
		Double x = number(a.get(0), "number", w);
		return x == null ? Value.EMPTY : Value.number(Math.round(x));
	}),
	DIGITS("digits", Group.NUMBER, ParamType.LIST, p("number"), (a, w) -> {
		Long x = integer(a.get(0), w);
		if (x == null)
			return Value.EMPTY;
		List<String> digits = new ArrayList<>();
		for (char c : Long.toString(x).toCharArray())
			digits.add(String.valueOf(c));
		return Value.list(digits);
	}),
	PLACE_VALUES("place_values", Group.NUMBER, ParamType.LIST, p("number"), (a, w) -> {
		Long x = integer(a.get(0), w);
		if (x == null)
			return Value.EMPTY;
		if (x == 0)
			return Value.list(List.of("0"));
		String s = Long.toString(x);
		List<String> parts = new ArrayList<>();
		for (int i = 0; i < s.length(); i++)
			if (s.charAt(i) != '0')
				parts.add(s.charAt(i) + "0".repeat(s.length() - 1 - i));
		return Value.list(parts);
	}),
	// time
	SECONDS_TO_TIME("seconds_to_time", Group.TIME, ParamType.LIST, p("seconds"), (a, w) -> {
		Long x = integer(a.get(0), w);
		if (x == null)
			return Value.EMPTY;
		return Value.list(List.of(Long.toString(x / 3600), Long.toString(x / 60 % 60), Long.toString(x % 60)));
	}),
	TIME_PARTS("time_parts", Group.TIME, ParamType.LIST, p("time"), (a, w) -> {
		List<String> parts = new ArrayList<>();
		for (String part : a.get(0).text().trim().split("[:.]")) {
			Double d = Value.parse(part);
			if (d == null) {
				w.warn("not_time", a.get(0).text());
				return Value.EMPTY;
			}
			parts.add(Value.format(d));
		}
		return Value.list(parts);
	});

	public enum Group {
		TEXT, LIST, NUMBER, TIME;

		public String translationKey() {
			return "railways_unlimited.builtin.group." + name().toLowerCase(Locale.ROOT);
		}
	}

	/** Problems while working something out; the announcement goes on with an empty value. */
	public interface Warnings {
		/** {@code key} under "railways_unlimited.trace.warn.". */
		void warn(String key, String... args);
	}

	private interface Body {
		Value apply(List<Value> args, Warnings warnings);
	}

	public final String key;
	public final Group group;
	public final ParamType returns;
	/** Parameter names, translated under "railways_unlimited.builtin.param.". */
	public final List<String> params;
	private final Body body;

	Builtin(String key, Group group, ParamType returns, List<String> params, Body body) {
		this.key = key;
		this.group = group;
		this.returns = returns;
		this.params = params;
		this.body = body;
	}

	public String translationKey() {
		return "railways_unlimited.builtin." + key;
	}

	/** Missing arguments are empty. */
	public Value apply(List<Value> args, Warnings warnings) {
		List<Value> all = new ArrayList<>(args);
		while (all.size() < params.size())
			all.add(Value.EMPTY);
		return body.apply(all, warnings);
	}

	/**
	 * Kept only so older announcements keep working: not offered when picking, shown with a warning naming the
	 * replacement (or none: null). A key is never removed or renamed; see {@link RulesLimits#FORMAT}.
	 */
	private static final java.util.Map<Builtin, java.util.Optional<Builtin>> DEPRECATED = java.util.Map.of();
	/** Keys renamed with the same meaning: old key to new. */
	private static final java.util.Map<String, Builtin> RENAMED = java.util.Map.of();

	public boolean deprecated() {
		return DEPRECATED.containsKey(this);
	}

	/** What to use instead of a {@link #deprecated()} function, if anything. */
	@Nullable
	public Builtin replacement() {
		return DEPRECATED.getOrDefault(this, java.util.Optional.empty()).orElse(null);
	}

	@Nullable
	public static Builtin byKey(String key) {
		for (Builtin b : values())
			if (b.key.equals(key))
				return b;
		return RENAMED.get(key);
	}

	private static List<String> p(String... names) {
		return List.of(names);
	}

	private static Value bool(boolean b) {
		return Value.text(b ? "true" : "false");
	}

	@Nullable
	private static Double number(Value v, String param, Warnings w) {
		Double d = v.number();
		if (d == null)
			w.warn("not_number", v.describe());
		return d;
	}

	@Nullable
	private static Integer whole(Value v, String param, Warnings w) {
		Double d = number(v, param, w);
		return d == null ? null : (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.floor(d)));
	}

	/** The whole part, without the sign. */
	@Nullable
	private static Long integer(Value v, Warnings w) {
		Double d = number(v, "number", w);
		return d == null ? null : (long) Math.min(Math.abs(Math.floor(Math.abs(d))), 1e15);
	}

	private static boolean isZero(Value v) {
		Double d = v.number();
		return d != null && d == 0;
	}

	private static Value math(List<Value> a, Warnings w, java.util.function.DoubleBinaryOperator op) {
		Double x = number(a.get(0), "a", w);
		Double y = number(a.get(1), "b", w);
		return x == null || y == null ? Value.EMPTY : Value.number(op.applyAsDouble(x, y));
	}
}
