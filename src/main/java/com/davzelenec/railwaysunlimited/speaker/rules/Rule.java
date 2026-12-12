package com.davzelenec.railwaysunlimited.speaker.rules;

import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** One announcement of a speaker group: when it plays, under which conditions, and what it says. */
public final class Rule {
	/** Stays the same through edits, so a change made by one player can be applied to just this rule. */
	public long id = newId();
	public boolean enabled = true;
	public Trigger trigger = new Trigger();
	public Conditions conditions = new Conditions();
	public List<Step> steps = new ArrayList<>();

	public Rule copy() {
		Rule r = new Rule();
		r.id = id;
		r.enabled = enabled;
		r.trigger = trigger.copy();
		r.conditions = conditions.copy();
		r.steps = Step.copySteps(steps);
		return r;
	}

	public CompoundTag write() {
		CompoundTag tag = content();
		tag.putLong("Id", id);
		tag.putBoolean("Enabled", enabled);
		tag.putInt("Format", RulesLimits.FORMAT);
		return tag;
	}

	/** What its editor changes (not the id, not whether it is enabled): to tell whether two versions differ. */
	public CompoundTag content() {
		CompoundTag tag = new CompoundTag();
		tag.put("Trigger", trigger.write());
		tag.put("Conditions", conditions.write());
		tag.put("Steps", Step.writeSteps(steps));
		return tag;
	}

	public static Rule read(CompoundTag tag) {
		DataVersion.readFormat(tag, "announcements");
		Rule r = new Rule();
		// rules saved before ids: one made from the content, the same wherever it is read
		r.id = tag.contains("Id") ? tag.getLong("Id") : tag.hashCode();
		r.enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
		r.trigger = Trigger.read(tag.getCompound("Trigger"));
		r.conditions = Conditions.read(tag.getCompound("Conditions"));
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
		Set<Long> ids = new HashSet<>();
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_RULES); i++) {
			Rule rule = read(list.getCompound(i));
			while (!ids.add(rule.id))
				rule.id = rule.id * 31 + i + 1; // two equal old rules: still told apart, the same way everywhere
			rules.add(rule);
		}
		return rules;
	}

	/** The rule with this id, or -1. */
	public static int indexOf(List<Rule> rules, long id) {
		for (int i = 0; i < rules.size(); i++)
			if (rules.get(i).id == id)
				return i;
		return -1;
	}

	public static long newId() {
		long id;
		do
			id = ThreadLocalRandom.current().nextLong();
		while (id == 0);
		return id;
	}

	public static List<Rule> copyAll(List<Rule> rules) {
		List<Rule> copy = new ArrayList<>();
		for (Rule rule : rules)
			copy.add(rule.copy());
		return copy;
	}
}
