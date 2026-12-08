package com.davzelenec.railwaysunlimited.speaker.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

/**
 * A value while an announcement runs: a text (numbers are texts that read as numbers) or a list of texts. Sizes are
 * capped by {@link RulesLimits}, so no value can grow without bound.
 */
public final class Value {
	public static final Value EMPTY = new Value("", null);

	private final String text;
	@Nullable
	private final List<String> items;

	private Value(String text, @Nullable List<String> items) {
		this.text = text;
		this.items = items;
	}

	public static Value text(String text) {
		return text.isEmpty() ? EMPTY : new Value(RulesLimits.text(text), null);
	}

	public static Value number(double number) {
		return text(format(number));
	}

	public static Value list(List<String> items) {
		List<String> capped = new ArrayList<>();
		for (String item : items) {
			if (capped.size() >= RulesLimits.MAX_LIST)
				break;
			capped.add(RulesLimits.text(item));
		}
		return new Value("", List.copyOf(capped));
	}

	public boolean isList() {
		return items != null;
	}

	/** The text; a list as its items separated by ", ". */
	public String text() {
		return items == null ? text : String.join(", ", items);
	}

	/** The items; a text is a list of itself (none when empty). */
	public List<String> items() {
		if (items != null)
			return items;
		return text.isEmpty() ? List.of() : List.of(text);
	}

	public boolean isEmpty() {
		return items != null ? items.isEmpty() : text.isBlank();
	}

	/** The value as a number, or null when it is not one. Accepts "," as the decimal point. */
	@Nullable
	public Double number() {
		return items != null ? null : parse(text);
	}

	@Nullable
	public static Double parse(String text) {
		String t = text.trim().replace(',', '.');
		if (t.isEmpty())
			return null;
		for (int i = 0; i < t.length(); i++) {
			char c = t.charAt(i);
			if (!(Character.isDigit(c) || c == '.' || (i == 0 && (c == '-' || c == '+'))))
				return null;
		}
		try {
			double d = Double.parseDouble(t);
			return Double.isFinite(d) ? d : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** 2.0 as "2", 2.50 as "2.5"; at most 6 decimal places. */
	public static String format(double number) {
		if (!Double.isFinite(number))
			return "";
		if (number == Math.rint(number) && Math.abs(number) < 1e15)
			return Long.toString((long) number);
		String s = BigDecimal.valueOf(number).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
		return "-0".equals(s) ? "0" : s;
	}

	/** How the trace shows the value: „text“ or [a, b]. */
	public String describe() {
		return items == null ? quote(text) : "[" + String.join(", ", items) + "]";
	}

	/** A typed text in quotes; one made only of spaces as „␣“ (one per space), so it can be seen. */
	public static String quote(String text) {
		return "„" + (!text.isEmpty() && text.isBlank() ? "␣".repeat(text.length()) : text) + "“";
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Value v && text.equals(v.text) && java.util.Objects.equals(items, v.items);
	}

	@Override
	public int hashCode() {
		return text.hashCode() * 31 + (items == null ? 0 : items.hashCode());
	}

	@Override
	public String toString() {
		return describe();
	}
}
