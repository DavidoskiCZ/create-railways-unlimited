package com.davzelenec.railwaysunlimited.speaker.rules;

import net.minecraft.nbt.CompoundTag;

/**
 * A value in a rule: fixed text or number typed by the player, a game {@link Variable}, or a parameter of the
 * function the step is in.
 */
public record ValueRef(Kind kind, String text) {
	public enum Kind { LITERAL, VARIABLE, PARAMETER }

	public static final ValueRef EMPTY = new ValueRef(Kind.LITERAL, "");

	public static ValueRef literal(String text) {
		return new ValueRef(Kind.LITERAL, text);
	}

	public static ValueRef variable(Variable variable) {
		return new ValueRef(Kind.VARIABLE, variable.key);
	}

	public static ValueRef parameter(String name) {
		return new ValueRef(Kind.PARAMETER, name);
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Kind", kind.name());
		tag.putString("Text", text);
		return tag;
	}

	public static ValueRef read(CompoundTag tag) {
		Kind kind;
		try {
			kind = Kind.valueOf(tag.getString("Kind"));
		} catch (IllegalArgumentException e) {
			kind = Kind.LITERAL;
		}
		return new ValueRef(kind, RulesLimits.text(tag.getString("Text")));
	}
}
