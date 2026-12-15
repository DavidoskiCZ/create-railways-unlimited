package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The lined-up point rides on the item's custom data only until the block is placed (it then goes into the block
 * entity's own data, see TrackTargetingBlockItemAlignMixin). Placing copies the item's components onto the block
 * entity, so without this the point would be kept a second time there and come back on a picked block's item.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityAlignedDataMixin {
	@ModifyVariable(method = "applyComponents", at = @At("HEAD"), argsOnly = true)
	private DataComponentPatch railwaysUnlimited$withoutAlignedPoint(DataComponentPatch patch,
																	 @Local(argsOnly = true) DataComponentMap components) {
		var entry = patch.get(DataComponents.CUSTOM_DATA);
		if (entry == null || entry.isEmpty() || !entry.get().contains(AlignedTarget.KEY))
			return patch;
		CompoundTag tag = entry.get().copyTag();
		tag.remove(AlignedTarget.KEY);
		PatchedDataComponentMap map = PatchedDataComponentMap.fromPatch(components, patch);
		if (tag.isEmpty())
			map.remove(DataComponents.CUSTOM_DATA);
		else
			map.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return map.asPatch();
	}
}
