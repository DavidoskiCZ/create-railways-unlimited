package com.davzelenec.railwaysunlimited.speaker.rules;

import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Steps played around a run of announcements of one group or train: the intro before the first, the separator
 * between two queued ones, the outro after the last. An empty part is simply skipped.
 */
public final class Jingles {
	public enum Part {
		INTRO("Intro"), SEPARATOR("Separator"), OUTRO("Outro");

		public final String tag;

		Part(String tag) {
			this.tag = tag;
		}

		public String translationKey() {
			return "railways_unlimited.rules.jingle." + name().toLowerCase();
		}
	}

	public List<Step> intro = new ArrayList<>();
	public List<Step> separator = new ArrayList<>();
	public List<Step> outro = new ArrayList<>();

	public List<Step> get(Part part) {
		return switch (part) {
			case INTRO -> intro;
			case SEPARATOR -> separator;
			case OUTRO -> outro;
		};
	}

	public void set(Part part, List<Step> steps) {
		switch (part) {
			case INTRO -> intro = steps;
			case SEPARATOR -> separator = steps;
			case OUTRO -> outro = steps;
		}
	}

	public boolean isEmpty() {
		return intro.isEmpty() && separator.isEmpty() && outro.isEmpty();
	}

	public Jingles copy() {
		Jingles j = new Jingles();
		for (Part part : Part.values())
			j.set(part, Step.copySteps(get(part)));
		return j;
	}

	/** The part as a rule of its own, to be played by an {@link Announcer}. */
	public Rule asRule(Part part) {
		Rule rule = new Rule();
		rule.steps = get(part);
		return rule;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		for (Part part : Part.values())
			tag.put(part.tag, Step.writeSteps(get(part)));
		tag.putInt("Format", RulesLimits.FORMAT);
		return tag;
	}

	public static Jingles read(CompoundTag tag) {
		DataVersion.readFormat(tag, "jingles");
		Jingles j = new Jingles();
		for (Part part : Part.values())
			j.set(part, Step.readSteps(tag.getList(part.tag, Tag.TAG_COMPOUND), 0));
		return j;
	}

	/** Read from a tag holding rules ("Rules") and jingles ("Jingles"), as speakers, groups and packets keep them. */
	public static Jingles readFrom(CompoundTag holder) {
		return read(holder.getCompound("Jingles"));
	}
}
