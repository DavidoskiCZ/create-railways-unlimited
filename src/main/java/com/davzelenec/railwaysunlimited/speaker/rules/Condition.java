package com.davzelenec.railwaysunlimited.speaker.rules;

import net.minecraft.nbt.CompoundTag;

/** "left op right", e.g. train name starts with "R". Text comparisons are exact, upper and lower case differ. */
public final class Condition {
	public enum Op {
		EQUALS("equals"), NOT_EQUALS("not_equals"), CONTAINS("contains"), STARTS_WITH("starts_with"),
		ENDS_WITH("ends_with"), GREATER("greater"), GREATER_EQUAL("greater_equal"), LESS("less"),
		LESS_EQUAL("less_equal"), EMPTY("empty", true), NOT_EMPTY("not_empty", true), IS_NUMBER("is_number", true);

		public final String key;
		/** Looks only at the left value. */
		public final boolean unary;

		Op(String key) {
			this(key, false);
		}

		Op(String key, boolean unary) {
			this.key = key;
			this.unary = unary;
		}

		public String translationKey() {
			return "railways_unlimited.rules.op." + key;
		}
	}

	public ValueRef left = ValueRef.variable(Variable.TRAIN_NAME);
	public Op op = Op.EQUALS;
	public ValueRef right = ValueRef.EMPTY;

	public Condition copy() {
		Condition c = new Condition();
		c.left = left;
		c.op = op;
		c.right = right;
		return c;
	}

	/** A list "contains" an item when one of its items is exactly that text. */
	public boolean test(Value a, Value b) {
		String x = a.text();
		String y = b.text();
		return switch (op) {
			case EQUALS -> x.equals(y);
			case NOT_EQUALS -> !x.equals(y);
			case CONTAINS -> a.isList() ? a.items().contains(y) : x.contains(y);
			case STARTS_WITH -> x.startsWith(y);
			case ENDS_WITH -> x.endsWith(y);
			case GREATER -> compare(x, y) > 0;
			case GREATER_EQUAL -> compare(x, y) >= 0;
			case LESS -> compare(x, y) < 0;
			case LESS_EQUAL -> compare(x, y) <= 0;
			case EMPTY -> a.isEmpty();
			case NOT_EMPTY -> !a.isEmpty();
			case IS_NUMBER -> a.number() != null;
		};
	}

	/** Numbers compare by value, anything else by text. */
	private static int compare(String a, String b) {
		Double x = Value.parse(a);
		Double y = Value.parse(b);
		return x != null && y != null ? Double.compare(x, y) : a.compareTo(b);
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.put("Left", left.write());
		tag.putString("Op", op.name());
		if (!op.unary)
			tag.put("Right", right.write());
		return tag;
	}

	public static Condition read(CompoundTag tag) {
		Condition c = new Condition();
		c.left = ValueRef.read(tag.getCompound("Left"));
		try {
			c.op = Op.valueOf(tag.getString("Op"));
		} catch (IllegalArgumentException ignored) {
			// keep EQUALS
		}
		c.right = ValueRef.read(tag.getCompound("Right"));
		return c;
	}
}
