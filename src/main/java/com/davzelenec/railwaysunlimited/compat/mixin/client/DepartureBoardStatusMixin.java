package com.davzelenec.railwaysunlimited.compat.mixin.client;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.client.BoardStatusLine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.block.blockentity.AdvancedDisplayBlockEntity;
import de.mrjulsen.crn.client.ber.variants.BERDepartureBoardTable;
import net.minecraft.network.chat.Component;

/**
 * Departure board: "train terminates here" stays in the train's row and is not repeated across the whole
 * board in the info line at the bottom (see {@link DelayTextMixin}). Boards too narrow for the row's info column
 * keep it in the info line.
 */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERDepartureBoardTable", remap = false)
public abstract class DepartureBoardStatusMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/ber/variants/BERDepartureBoardTable;getStatusInfo(Lde/mrjulsen/crn/block/blockentity/AdvancedDisplayBlockEntity;Lde/mrjulsen/crn/api/core/snapshot/BoardEntry;Z)Ljava/util/Optional;"))
	private Optional<Component> railwaysUnlimited$statusLine(
		BERDepartureBoardTable self, AdvancedDisplayBlockEntity board, BoardEntry entry,
		boolean singleTrain, Operation<Optional<Component>> original) {
		// Navigator gives a row its info column from a board 11 blocks wide
		boolean rowsHaveInfo = board.getXSizeScaled() - 4 >= 7;
		BoardStatusLine.building(rowsHaveInfo && !singleTrain);
		try {
			return original.call(self, board, entry, singleTrain);
		} finally {
			BoardStatusLine.building(false);
		}
	}
}
