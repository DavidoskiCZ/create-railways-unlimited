package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackTargetingBlockItem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/**
 * The exact point a sign or signal was lined up to (see AlignedTarget) goes from the item to the placed block; a new
 * pick of the track (or clearing it) forgets it.
 */
@Mixin(TrackTargetingBlockItem.class)
public abstract class TrackTargetingBlockItemAlignMixin {
	@Inject(method = "useOn", at = @At("HEAD"))
	private void railwaysUnlimited$forgetAligned(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		ItemStack stack = context.getItemInHand();
		boolean clearing = context.getPlayer() != null && context.getPlayer().isShiftKeyDown()
			&& stack.has(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS);
		if (clearing || context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ITrackBlock)
			AlignedTarget.setOnItem(stack, null);
	}

	@WrapOperation(method = "useOn", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/item/component/CustomData;of(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/item/component/CustomData;"))
	private CustomData railwaysUnlimited$passAligned(CompoundTag blockEntityData, Operation<CustomData> original,
													 @Local(argsOnly = true) UseOnContext context) {
		Vec3 aligned = AlignedTarget.ofItem(context.getItemInHand());
		if (aligned != null)
			blockEntityData.put(AlignedTarget.KEY, AlignedTarget.write(aligned));
		return original.call(blockEntityData);
	}

	/** Placed: the item forgets the point with Create's own pick. */
	@Inject(method = "useOn", at = @At("RETURN"))
	private void railwaysUnlimited$placed(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		ItemStack stack = context.getItemInHand();
		if (!stack.has(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS))
			AlignedTarget.setOnItem(stack, null);
	}
}
