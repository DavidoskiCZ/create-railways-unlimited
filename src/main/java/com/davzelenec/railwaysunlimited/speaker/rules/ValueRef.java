package com.davzelenec.railwaysunlimited.speaker.rules;

import net.minecraft.nbt.CompoundTag;

/**
 * A value in a rule: fixed text or number typed by the player, a game {@link Variable}, or a local variable of the
 * announcement or function (its parameters are local variables too).
 */
public record ValueRef(Kind kind, String text) {
	public enum Kind { LITERAL, VARIABLE, LOCAL }

	public static final ValueRef EMPTY = new ValueRef(Kind.LITERAL, "");

	public static ValueRef literal(String text) {
		return new ValueRef(Kind.LITERAL, text);
	}

	public static ValueRef variable(Variable variable) {
		return new ValueRef(Kind.VARIABLE, variable.key);
	}

	public static ValueRef local(String name) {
		return new ValueRef(Kind.LOCAL, name);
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
		String text = tag.getString("Text");
		return new ValueRef(kind, kind == Kind.LOCAL ? RulesLimits.name(text) : RulesLimits.text(text));
	}
}
