package com.davzelenec.railwaysunlimited.signal;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.signal.SignalBlockEntity.SignalState;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.BlockGetter;

/**
 * Light signal heads: three lamps (yellow, green, red from the top) showing the state of the Create signal they
 * are linked to. A head is a block of its own ({@link LightSignalBlock}) or mounted on a speed sign.
 */
public final class SignalHeads {
	/** How far a head may be from its signal, in blocks. */
	public static final int LINK_RANGE = 32;

	private SignalHeads() {}

	/** A head mounted on a speed sign: above or below its boards, linked to the signal at {@code signal}. */
	public record Mounted(BlockPos signal, boolean above) {
		/** Saved relative to {@code base}, the block it is on, so it moves along with it. */
		public CompoundTag write(BlockPos base) {
			CompoundTag tag = new CompoundTag();
			tag.put("Offset", NbtUtils.writeBlockPos(signal.subtract(base)));
			tag.putBoolean("Above", above);
			return tag;
		}

		@Nullable
		public static Mounted read(CompoundTag tag, BlockPos base) {
			return NbtUtils.readBlockPos(tag, "Offset").map(offset -> new Mounted(base.offset(offset),
				tag.getBoolean("Above"))).orElse(null);
		}
	}

	/** Whether {@code head} is close enough to the signal at {@code signal}. */
	public static boolean inRange(BlockPos head, BlockPos signal) {
		return head.distSqr(signal) <= (double) LINK_RANGE * LINK_RANGE;
	}

	/** Half a blink of an invalid signal, in ticks. */
	private static final int BLINK = 10;
	public static final int YELLOW = 0, GREEN = 1, RED = 2, NONE = -1;

	/**
	 * Which lamp is lit for the signal's state ({@link #YELLOW} at the top, {@link #GREEN}, {@link #RED}), or
	 * {@link #NONE}: an invalid signal blinks red, none is dark.
	 */
	public static int litLamp(@Nullable SignalState state, long gameTime) {
		if (state == null)
			return NONE;
		return switch (state) {
			case YELLOW -> YELLOW;
			case GREEN -> GREEN;
			case RED -> RED;
			case INVALID -> gameTime / BLINK % 2 == 0 ? RED : NONE;
		};
	}

	/** What the signal at {@code pos} shows now, or null when there is none (dark). */
	@Nullable
	public static SignalState state(@Nullable BlockGetter level, @Nullable BlockPos pos) {
		if (level == null || pos == null || !(level.getBlockEntity(pos) instanceof SignalBlockEntity signal))
			return null;
		return signal.getState();
	}
}
