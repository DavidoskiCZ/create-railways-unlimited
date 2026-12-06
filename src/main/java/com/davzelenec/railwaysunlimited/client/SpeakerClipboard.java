package com.davzelenec.railwaysunlimited.client;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Speaker settings copied with the screen's Copy button, until the game is closed. */
final class SpeakerClipboard {
	record Copy(ResourceLocation dimension, int range, List<BlockPos> stations, List<Integer> platforms,
		List<String> names, List<Rule> rules, Jingles jingles) {}

	@Nullable
	private static Copy copy;

	private SpeakerClipboard() {}

	@Nullable
	static Copy get() {
		return copy;
	}

	static void set(Copy newCopy) {
		copy = newCopy;
	}
}
