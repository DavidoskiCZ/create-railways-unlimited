package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** One announcement of a speaker group: when it plays, under which conditions, and what it says. */
public final class Rule {
	public boolean enabled = true;
	public Trigger trigger = new Trigger();
	public List<Condition> conditions = new ArrayList<>();
	public List<Step> steps = new ArrayList<>();

	public Rule copy() {
		Rule r = new Rule();
		r.enabled = enabled;
		r.trigger = trigger.copy();
		r.conditions = Step.copyConditions(conditions);
		r.steps = Step.copySteps(steps);
		return r;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("Enabled", enabled);
		tag.put("Trigger", trigger.write());
		tag.put("Conditions", Step.writeConditions(conditions));
		tag.put("Steps", Step.writeSteps(steps));
		return tag;
	}

	public static Rule read(CompoundTag tag) {
		Rule r = new Rule();
		r.enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
		r.trigger = Trigger.read(tag.getCompound("Trigger"));
		r.conditions = Step.readConditions(tag.getList("Conditions", Tag.TAG_COMPOUND));
		r.steps = Step.readSteps(tag.getList("Steps", Tag.TAG_COMPOUND), 0);
		return r;
	}

	public static ListTag writeAll(List<Rule> rules) {
		ListTag list = new ListTag();
		for (Rule rule : rules)
			list.add(rule.write());
		return list;
	}

	public static List<Rule> readAll(ListTag list) {
		List<Rule> rules = new ArrayList<>();
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_RULES); i++)
			rules.add(read(list.getCompound(i)));
		return rules;
	}

	public static List<Rule> copyAll(List<Rule> rules) {
		List<Rule> copy = new ArrayList<>();
		for (Rule rule : rules)
			copy.add(rule.copy());
		return copy;
	}
}
