package com.davzelenec.railwaysunlimited.sign;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SharedTrackPoint;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.content.trains.track.TrackTargetingBlockItem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A speed sign, linked to the track like Create's signals. It can also take the point of a Create signal (click the
 * signal), go on the post of a light signal (click the light signal: above it on its upper half, else below it) or
 * hang under a light signal hanging on a block; with a light signal it is always for the point of that signal.
 */
public class SpeedSignItem extends TrackTargetingBlockItem {
	/** Where on the top block of a light signal's post the upper half of its head begins. */
	private static final double UPPER_HALF = 8.0 / 16;

	public SpeedSignItem(Block block, Properties properties) {
		super(block, properties, SpeedSignPoint.TYPE);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		Player player = context.getPlayer();
		ItemStack stack = context.getItemInHand();
		if (player == null || player.isShiftKeyDown())
			return super.useOn(context);

		// a Create signal: the sign is for its point
		if (level.getBlockEntity(pos) instanceof SignalBlockEntity signal) {
			if (!level.isClientSide) {
				SharedTrackPoint.pickWithItem(signal.edgePoint, stack);
				player.displayClientMessage(Component.translatable("railways_unlimited.speed_sign.signal_point")
					.withStyle(ChatFormatting.GREEN), true);
				AllSoundEvents.CONTROLLER_CLICK.play(level, null, pos, 1, 1);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}

		BlockState state = level.getBlockState(pos);
		BlockPos base = state.getBlock() instanceof LightSignalBlock ? pos
			: state.getBlock() instanceof SpeedSignPostBlock ? SpeedSignPostBlock.signBelow(level, pos) : null;
		if (base == null || !(level.getBlockEntity(base) instanceof LightSignalBlockEntity head))
			return super.useOn(context);
		TrackTargetingBehaviour<?> signal = SharedTrackPoint.ofSignal(level, head.getSignal());
		if (signal == null) {
			if (!level.isClientSide)
				player.displayClientMessage(Component.translatable("railways_unlimited.speed_sign.signal_unlinked")
					.withStyle(ChatFormatting.RED), true);
			return InteractionResult.FAIL;
		}
		BlockState headState = level.getBlockState(base);
		if (headState.getValue(SpeedSignBlock.WALL)) {
			// hanging on a block: the sign hangs under it, for the same point
			SharedTrackPoint.pickWithItem(signal, stack);
			BlockHitResult bottom = new BlockHitResult(context.getClickLocation(), Direction.DOWN, base, false);
			return super.useOn(new UseOnContext(level, player, context.getHand(), stack, bottom));
		}
		return onPost(context, base, head, headState, signal);
	}

	/**
	 * The sign goes on the post of the light signal at {@code base}: the light signal becomes a head mounted on the
	 * sign, above its boards when the sign goes below it (and the other way round).
	 */
	private InteractionResult onPost(UseOnContext context, BlockPos base, LightSignalBlockEntity head,
									 BlockState headState, TrackTargetingBehaviour<?> signal) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (player != null && !player.mayBuild())
			return InteractionResult.FAIL;
		int height = headState.getValue(SpeedSignBlock.HEIGHT);
		BlockPos top = base.above(height - 1);
		boolean signAbove = context.getClickedPos().equals(top) && (context.getClickedFace() == Direction.UP
			|| context.getClickLocation().y - top.getY() > UPPER_HALF);
		BlockPos signalPos = head.getSignal();
		Float yaw = LightSignalBlock.trackYaw(level, signal);

		CompoundTag data = SharedTrackPoint.linkData(signal, base);
		data.putFloat("Yaw", yaw != null ? yaw : head.headYaw());
		ListTag heads = new ListTag();
		heads.add(new SignalHeads.Mounted(signalPos, !signAbove).write(base));
		data.put("SignalHeads", heads);

		BlockState sign = RUBlocks.SPEED_SIGN.get().defaultBlockState()
			.setValue(SpeedSignBlock.FACING, yaw != null ? Direction.fromYRot(yaw) : headState.getValue(SpeedSignBlock.FACING))
			.setValue(SpeedSignBlock.WALL, false).setValue(SpeedSignBlock.HEIGHT, height);
		// the post stays: the sign takes it over
		level.setBlock(base, sign, Block.UPDATE_ALL);
		if (!(level.getBlockEntity(base) instanceof SpeedSignBlockEntity placed))
			return InteractionResult.FAIL;
		placed.loadWithComponents(data, level.registryAccess());
		placed.setChanged();
		placed.notifyUpdate();
		// the head stays where it was: a sign above it makes the post a block taller (at most as tall as can be,
		// then the head goes a block down), one below it goes under it
		if (signAbove && SpeedSignBlock.canBeTall(level, base, height + 1))
			SpeedSignBlock.setHeight(level, base, height + 1);

		level.playSound(null, base, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1, 1);
		if (player != null)
			player.displayClientMessage(Component.translatable(signAbove ? "railways_unlimited.speed_sign.above_signal"
				: "railways_unlimited.speed_sign.below_signal").withStyle(ChatFormatting.GREEN), true);
		context.getItemInHand().consume(1, player);
		return InteractionResult.CONSUME;
	}
}
