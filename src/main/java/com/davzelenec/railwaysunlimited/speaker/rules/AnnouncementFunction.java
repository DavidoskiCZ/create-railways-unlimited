package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** A named, reusable piece of an announcement with parameters, e.g. {@code announce(station)}. */
public final class AnnouncementFunction {
	public enum ParamType { TEXT, NUMBER, LIST }

	/**
	 * A parameter. Calls hand their values over by {@code id}, so renaming, reordering or adding parameters keeps the
	 * calls working; {@code fallback} is what a call that hands nothing (or an empty value) over gives it.
	 */
	public record Param(long id, String name, ParamType type, String fallback) {
		public Param(String name, ParamType type) {
			this(Rule.newId(), name, type, "");
		}

		public Param withName(String name) {
			return new Param(id, name, type, fallback);
		}

		public Param withType(ParamType type) {
			return new Param(id, name, type, fallback);
		}

		public Param withFallback(String fallback) {
			return new Param(id, name, type, fallback);
		}
	}

	/** Stays the same through edits and renames, so one function can be saved alone. */
	public long id = Rule.newId();
	public String name = "";
	/** What the function is for, shown when picking it. Plain text, never interpreted. */
	public String description = "";
	public List<Param> params = new ArrayList<>();
	public List<Step> body = new ArrayList<>();

	public AnnouncementFunction copy() {
		AnnouncementFunction f = new AnnouncementFunction();
		f.id = id;
		f.name = name;
		f.description = description;
		f.params = new ArrayList<>(params);
		f.body = Step.copySteps(body);
		return f;
	}

	public CompoundTag write() {
		CompoundTag tag = content();
		tag.putLong("Id", id);
		tag.putInt("Format", RulesLimits.FORMAT);
		return tag;
	}

	/** Everything but the id: to tell whether two versions differ. */
	public CompoundTag content() {
		CompoundTag tag = new CompoundTag();
		tag.putString("Name", name);
		if (!description.isEmpty())
			tag.putString("Description", description);
		ListTag list = new ListTag();
		for (Param p : params) {
			CompoundTag pt = new CompoundTag();
			pt.putLong("Id", p.id());
			pt.putString("Name", p.name());
			pt.putString("Type", p.type().name());
			if (!p.fallback().isEmpty())
				pt.putString("Default", p.fallback());
			list.add(pt);
		}
		tag.put("Params", list);
		tag.put("Body", Step.writeSteps(body));
		return tag;
	}

	public static AnnouncementFunction read(CompoundTag tag) {
		AnnouncementFunction f = new AnnouncementFunction();
		f.id = tag.contains("Id") ? tag.getLong("Id") : tag.getString("Name").hashCode();
		f.name = RulesLimits.name(tag.getString("Name"));
		f.description = RulesLimits.text(tag.getString("Description"));
		ListTag list = tag.getList("Params", Tag.TAG_COMPOUND);
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_PARAMS); i++) {
			CompoundTag pt = list.getCompound(i);
			ParamType type;
			try {
				type = ParamType.valueOf(pt.getString("Type"));
			} catch (IllegalArgumentException e) {
				type = ParamType.TEXT;
			}
			// before ids, calls handed values over by position; ids 1, 2, ... stand for those places
			long id = pt.contains("Id") ? pt.getLong("Id") : i + 1;
			for (Param other : f.params)
				if (other.id() == id)
					id = Rule.newId();
			f.params.add(new Param(id, RulesLimits.name(pt.getString("Name")), type,
				RulesLimits.text(pt.getString("Default"))));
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
		for (int i = 0; i < Math.min(list.size(), RulesLimits.MAX_FUNCTIONS); i++) {
			AnnouncementFunction f = read(list.getCompound(i));
			while (indexOf(functions, f.id) >= 0)
				f.id = f.id * 31 + i + 1;
			functions.add(f);
		}
		return functions;
	}

	/**
	 * A parameter without a default after one with a default, or null. Not allowed: calls leave out the optional
	 * parameters at the end, so the required ones come first.
	 */
	@Nullable
	public Param requiredAfterOptional() {
		boolean optional = false;
		for (Param p : params) {
			if (!p.fallback().isEmpty())
				optional = true;
			else if (optional)
				return p;
		}
		return null;
	}

	/** "name" or "name = default", as signatures show a parameter. */
	public static String paramText(Param p) {
		return p.fallback().isEmpty() ? p.name() : p.name() + " = " + Value.quote(p.fallback());
	}

	/** The function a call runs: by its id, else (calls saved before ids, a function made anew) by name. */
	@Nullable
	public static AnnouncementFunction find(List<AnnouncementFunction> functions, Step.Call call) {
		if (call.builtin)
			return null;
		if (call.functionId != 0)
			for (AnnouncementFunction f : functions)
				if (f.id == call.functionId)
					return f;
		for (AnnouncementFunction f : functions)
			if (f.name.equals(call.function))
				return f;
		return null;
	}

	/** Points the calls in these steps at the function they run by its id, so they keep working when it is renamed. */
	public static void link(List<Step> steps, List<AnnouncementFunction> functions) {
		Step.forEachDeep(steps, step -> {
			Step.Call call = step instanceof Step.Call c ? c : step instanceof Step.Set s && s.fromCall ? s.call : null;
			AnnouncementFunction f = call == null ? null : find(functions, call);
			if (f != null) {
				call.functionId = f.id;
				call.function = f.name;
			}
		});
	}

	/** What the call hands to parameter {@code p}: its value, or the parameter's default when it hands nothing. */
	public static ValueRef argFor(Step.Call call, Param p) {
		ValueRef arg = call.arg(p.id());
		boolean none = arg == null || arg.kind() == ValueRef.Kind.LITERAL && arg.text().isEmpty();
		return none ? ValueRef.literal(p.fallback()) : arg;
	}

	/** Values the call hands to parameters this function no longer has (they are not used). */
	public List<ValueRef> leftOver(Step.Call call) {
		List<ValueRef> left = new ArrayList<>();
		for (int i = 0; i < Math.min(call.args.size(), call.argParams.size()); i++) {
			long param = call.argParams.get(i);
			ValueRef arg = call.args.get(i);
			boolean empty = arg.kind() == ValueRef.Kind.LITERAL && arg.text().isEmpty();
			if (!empty && params.stream().noneMatch(p -> p.id() == param))
				left.add(arg);
		}
		return left;
	}

	/** The function with this id, or -1. */
	public static int indexOf(List<AnnouncementFunction> functions, long id) {
		for (int i = 0; i < functions.size(); i++)
			if (functions.get(i).id == id)
				return i;
		return -1;
	}
}
