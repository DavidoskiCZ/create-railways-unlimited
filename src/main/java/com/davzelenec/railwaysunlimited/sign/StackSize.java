package com.davzelenec.railwaysunlimited.sign;

import javax.annotation.Nullable;

import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** How large a light signal or a speed sign (with what is on it) is drawn; a click with a wrench picks the next. */
public enum StackSize {
	SMALL(0.75f), NORMAL(1), LARGE(1.5f);

	public final float scale;

	StackSize(float scale) {
		this.scale = scale;
	}

	/** The size after this one on a wrench click: normal, large, small, normal again. */
	public StackSize next() {
		return switch (this) {
			case NORMAL -> LARGE;
			case LARGE -> SMALL;
			case SMALL -> NORMAL;
		};
	}

	/** A block entity that has a size. */
	public interface Holder {
		StackSize size();

		void setSize(StackSize size);
	}

	public static float scale(@Nullable Object be) {
		return be instanceof Holder holder ? holder.size().scale : 1;
	}

	public static StackSize read(CompoundTag tag) {
		int i = tag.getByte("Size");
		return i > 0 && i < values().length ? values()[i] : i == 0 && tag.contains("Size") ? SMALL : NORMAL;
	}

	/** Saves {@code size} into {@code tag} (as "Size"), unless it is the normal one. */
	public static void write(CompoundTag tag, StackSize size) {
		if (size != NORMAL)
			tag.putByte("Size", (byte) size.ordinal());
	}

	/** The wrench click on the block at {@code pos}: the next size, said in the action bar. */
	public static InteractionResult cycle(Level level, @Nullable BlockPos pos, @Nullable Player player) {
		if (pos == null || !(level.getBlockEntity(pos) instanceof Holder holder))
			return InteractionResult.PASS;
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (player != null && !player.mayBuild())
			return InteractionResult.FAIL;
		StackSize next = holder.size().next();
		holder.setSize(next);
		IWrenchable.playRotateSound(level, pos);
		if (player != null)
			player.displayClientMessage(Component.translatable("railways_unlimited.stack_size."
				+ next.name().toLowerCase(java.util.Locale.ROOT)), true);
		return InteractionResult.SUCCESS;
	}
}
