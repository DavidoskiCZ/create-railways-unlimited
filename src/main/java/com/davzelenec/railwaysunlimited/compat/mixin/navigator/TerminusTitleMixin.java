package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.entity.Train;

import de.mrjulsen.crn.core.schedule.JourneyParser;

/**
 * Navigator shows a schedule title ("Update schedule title") in place of the destination. For trains with our
 * terminus marks the terminus wins, as in announcements: their stops get no title.
 */
@Mixin(value = JourneyParser.class, remap = false)
public abstract class TerminusTitleMixin {
	@WrapOperation(method = "parse", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/core/schedule/JourneyParser;assignStops(Ljava/util/List;Ljava/util/List;Ljava/util/List;Z)V"))
	private static void railwaysUnlimited$noTitles(List<?> stops, List<?> sections, List<?> titles, boolean cyclic,
		Operation<Void> original, @Local(argsOnly = true) Train train) {
		original.call(stops, sections, NavigatorTerminus.marks(train) ? new ArrayList<>() : titles, cyclic);
	}
}
