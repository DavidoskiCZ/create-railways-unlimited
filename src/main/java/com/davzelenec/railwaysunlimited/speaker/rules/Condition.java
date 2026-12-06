package com.davzelenec.railwaysunlimited.speaker.rules;

import net.minecraft.nbt.CompoundTag;

/** "left op right", e.g. train name starts with "R". Text comparisons are exact, upper and lower case differ. */
public final class Condition {
	public enum Op {
		EQUALS("equals"), NOT_EQUALS("not_equals"), STARTS_WITH("starts_with"), GREATER("greater"), LESS("less");

		public final String key;

		Op(String key) {
			this.key = key;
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

	public boolean test(String a, String b) {
		return switch (op) {
			case EQUALS -> a.equals(b);
			case NOT_EQUALS -> !a.equals(b);
			case STARTS_WITH -> a.startsWith(b);
			case GREATER -> compare(a, b) > 0;
			case LESS -> compare(a, b) < 0;
		};
	}

	/** Numbers compare by value, anything else by text. */
	private static int compare(String a, String b) {
		try {
			return Double.compare(Double.parseDouble(a.trim()), Double.parseDouble(b.trim()));
		} catch (NumberFormatException e) {
			return a.compareTo(b);
		}
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.put("Left", left.write());
		tag.putString("Op", op.name());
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
