package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** A named, reusable piece of an announcement with parameters, e.g. {@code announce(station)}. */
public final class AnnouncementFunction {
	public enum ParamType { TEXT, NUMBER }

	public record Param(String name, ParamType type) {}

	public String name = "";
	/** What the function is for, shown when picking it. Plain text, never interpreted. */
	public String description = "";
	public List<Param> params = new ArrayList<>();
	public List<Step> body = new ArrayList<>();

	public AnnouncementFunction copy() {
		AnnouncementFunction f = new AnnouncementFunction();
		f.name = name;
		f.description = description;
		f.params = new ArrayList<>(params);
		f.body = Step.copySteps(body);
		return f;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Name", name);
		if (!description.isEmpty())
			tag.putString("Description", description);
		ListTag list = new ListTag();
		for (Param p : params) {
			CompoundTag pt = new CompoundTag();
			pt.putString("Name", p.name());
			pt.putString("Type", p.type().name());
			list.add(pt);
		}
		tag.put("Params", list);
		tag.put("Body", Step.writeSteps(body));
		return tag;
	}

	public static AnnouncementFunction read(CompoundTag tag) {
		AnnouncementFunction f = new AnnouncementFunction();
		f.name = RulesLimits.text(tag.getString("Name"));
		f.description = RulesLimits.text(tag.getString("Description"));
		ListTag list = tag.getList("Params", Tag.TAG_COMPOUND);
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_PARAMS); i++) {
			CompoundTag pt = list.getCompound(i);
			ParamType type = "NUMBER".equals(pt.getString("Type")) ? ParamType.NUMBER : ParamType.TEXT;
			f.params.add(new Param(RulesLimits.text(pt.getString("Name")), type));
		}
		f.body = Step.readSteps(tag.getList("Body", Tag.TAG_COMPOUND), 0);
		return f;
	}

	public static ListTag writeAll(List<AnnouncementFunction> functions) {
		ListTag list = new ListTag();
		for (AnnouncementFunction f : functions)
			list.add(f.write());
		return list;
	}

	public static List<AnnouncementFunction> readAll(ListTag list) {
		List<AnnouncementFunction> functions = new ArrayList<>();
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_FUNCTIONS); i++)
			functions.add(read(list.getCompound(i)));
		return functions;
	}
}
