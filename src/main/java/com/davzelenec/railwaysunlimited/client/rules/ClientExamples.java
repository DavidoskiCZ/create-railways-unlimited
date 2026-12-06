package com.davzelenec.railwaysunlimited.client.rules;

import java.util.EnumMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.nbt.CompoundTag;

/** Example values for trying rules in the editor (what a train would tell), kept while the game runs. */
final class ClientExamples {
	private static final Map<Variable, String> values = new EnumMap<>(Variable.class);

	private ClientExamples() {}

	static String get(@Nullable Variable v) {
		return v == null ? "" : values.getOrDefault(v, "");
	}

	static void set(Variable v, String value) {
		values.put(v, value);
	}

	static Map<Variable, String> copy() {
		return new EnumMap<>(values);
	}

	static void setAll(Map<Variable, String> newValues) {
		values.clear();
		values.putAll(newValues);
	}

	static CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		values.forEach((v, value) -> {
			if (!value.isEmpty())
				tag.putString(v.key, value);
		});
		return tag;
	}
}
