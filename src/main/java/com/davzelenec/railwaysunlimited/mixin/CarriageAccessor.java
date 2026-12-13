package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.simibubi.create.content.trains.entity.Carriage;

import net.minecraft.nbt.CompoundTag;

/** A carriage saved while its entity is not loaded, to tell what it carries. */
@Mixin(value = Carriage.class, remap = false)
public interface CarriageAccessor {
	@Accessor("serialisedEntity")
	CompoundTag railwaysUnlimited$serialisedEntity();
}
