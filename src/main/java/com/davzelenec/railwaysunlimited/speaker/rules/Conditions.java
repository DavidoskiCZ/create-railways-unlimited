package com.davzelenec.railwaysunlimited.speaker.rules;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Conditions that must all hold, or (with {@link #any}) of which at least one must hold. None always holds. */
public final class Conditions {
	public boolean any;
	public List<Condition> list = new ArrayList<>();

	public static Conditions of(Condition... conditions) {
		Conditions c = new Conditions();
		c.list.addAll(List.of(conditions));
		return c;
	}

	public boolean isEmpty() {
		return list.isEmpty();
	}

	public Conditions copy() {
		Conditions c = new Conditions();
		c.any = any;
		for (Condition condition : list)
			c.list.add(condition.copy());
		return c;
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		if (any)
			tag.putBoolean("Any", true);
		ListTag items = new ListTag();
		for (Condition condition : list)
			items.add(condition.write());
		tag.put("List", items);
		return tag;
	}

	public static Conditions read(CompoundTag tag) {
		Conditions c = new Conditions();
		c.any = tag.getBoolean("Any");
		ListTag items = tag.getList("List", Tag.TAG_COMPOUND);
		for (int i = 0; i < Math.min(items.size(), RulesLimits.MAX_CONDITIONS); i++)
			c.list.add(Condition.read(items.getCompound(i)));
		return c;
	}
}
