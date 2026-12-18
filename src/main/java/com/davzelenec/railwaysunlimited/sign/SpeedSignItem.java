package com.davzelenec.railwaysunlimited.sign;

import com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity;
import com.davzelenec.railwaysunlimited.gantry.GantryMount;
import com.davzelenec.railwaysunlimited.gantry.GantryMounts;
import com.simibubi.create.AllDataComponents;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;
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
		if (level.getBlockState(pos).is(RUBlocks.SIGNAL_GANTRY.get()))
			return onGantry(context);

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
		return onPost(context, base, head, headState, signal, null);
	}

	/**
	 * On a signal gantry: the sign hangs on its side over its track, on the side the trains come from (with a light
	 * signal hanging there: the sign goes on it, above the head when clicked on the walkway, below it when clicked on
	 * the girder).
	 */
	private InteractionResult onGantry(UseOnContext context) {
		ItemStack stack = context.getItemInHand();
		boolean picked = stack.has(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS);
		InteractionResult result = hangOnGantry(context);
		// a track picked just for this click is not kept when it did not work
		if (!picked && result == InteractionResult.FAIL) {
			stack.remove(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS);
			stack.remove(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_DIRECTION);
			stack.remove(AllDataComponents.TRACK_TARGETING_ITEM_BEZIER);
		}
		return result;
	}

	private InteractionResult hangOnGantry(UseOnContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		ItemStack stack = context.getItemInHand();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (player != null && !player.mayBuild())
			return InteractionResult.FAIL;
		GantryBlockEntity gantry = level.getBlockEntity(context.getClickedPos()) instanceof GantryBlockEntity part
			? part.controller() : null;
		if (gantry == null || gantry.shape() == null)
			return InteractionResult.FAIL;
		BlockPos track = stack.get(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS);
		GantryMounts.Crossing crossing;
		if (track == null) {
			// no track picked: the track crossing under the gantry nearest the click
			Vec3 click = context.getClickLocation();
			crossing = GantryMounts.nearest(level, gantry.shape(), gantry.shape().u(click.x, click.z));
			if (crossing == null || player == null
				|| !GantryMounts.pickTrack(level, player, crossing, stack, SpeedSignPoint.TYPE)) {
				tell(player, "railways_unlimited.signal_gantry.no_track");
				return InteractionResult.FAIL;
			}
		} else
			crossing = GantryMounts.ofTrackAt(level, gantry.shape(), Vec3.atCenterOf(track));
		Float yaw = crossing == null ? null : GantryMounts.pickedYaw(level, stack);
		if (crossing == null || yaw == null) {
			tell(player, "railways_unlimited.signal_gantry.no_track");
			return InteractionResult.FAIL;
		}
		GantryMounts.Spot spot = GantryMounts.spot(gantry.shape(), gantry.getBlockPos(), crossing, yaw);
		BlockPos base = spot.pos();
		// a light signal there: the sign goes on it
		if (level.getBlockEntity(base) instanceof LightSignalBlockEntity head && head.gantryMount() != null) {
			TrackTargetingBehaviour<?> signal = SharedTrackPoint.ofSignal(level, head.getSignal());
			if (signal == null) {
				tell(player, "railways_unlimited.speed_sign.signal_unlinked");
				return InteractionResult.FAIL;
			}
			return onPost(context, base, head, level.getBlockState(base), signal,
				GantryMounts.clickedHigh(gantry.shape(), context));
		}
		if (!GantryMounts.free(level, base)) {
			tell(player, "railways_unlimited.signal_gantry.taken");
			return InteractionResult.FAIL;
		}
		GantryMounts.clear(level, base);
		InteractionResult result = GantryMounts.placeOnWalkway(() -> super.useOn(new UseOnContext(level, player,
			context.getHand(), stack, GantryMounts.placingAt(base))));
		if (level.getBlockEntity(base) instanceof SpeedSignBlockEntity sign) {
			if (level.getBlockState(base).getValue(SpeedSignBlock.HEIGHT) != 1)
				SpeedSignBlock.setHeight(level, base, 1);
			sign.setGantryMount(spot.mount());
			gantry.mount(base);
			tell(player, "railways_unlimited.signal_gantry.mounted");
		} else {
			GantryMounts.restore(level, base, gantry);
			tell(player, "railways_unlimited.signal_gantry.taken");
		}
		return result;
	}

	private static void tell(@Nullable Player player, String key) {
		if (player != null)
			player.displayClientMessage(Component.translatable(key).withStyle(key.endsWith("mounted")
				? ChatFormatting.GREEN : ChatFormatting.RED), true);
	}

	/**
	 * The sign goes on the post of the light signal at {@code base}: the light signal becomes a head mounted on the
	 * sign, above its boards when the sign goes below it (and the other way round).
	 */
	private InteractionResult onPost(UseOnContext context, BlockPos base, LightSignalBlockEntity head,
									 BlockState headState, TrackTargetingBehaviour<?> signal,
									 @Nullable Boolean gantryAbove) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (player != null && !player.mayBuild())
			return InteractionResult.FAIL;
		int height = headState.getValue(SpeedSignBlock.HEIGHT);
		BlockPos top = base.above(height - 1);
		GantryMount mount = head.gantryMount();
		boolean signAbove = gantryAbove != null ? gantryAbove
			: mount != null ? GantryMounts.clickedUpperHalf(head, context.getClickLocation())
			: context.getClickedPos().equals(top) && (context.getClickedFace() == Direction.UP
				|| context.getClickLocation().y - top.getY() > UPPER_HALF);
		BlockPos signalPos = head.getSignal();
		Float yaw = mount != null ? Float.valueOf(mount.yaw()) : LightSignalBlock.trackYaw(level, signal);

		CompoundTag data = SharedTrackPoint.linkData(signal, base);
		data.putFloat("Yaw", yaw != null ? yaw : head.headYaw());
		ListTag heads = new ListTag();
		heads.add(new SignalHeads.Mounted(signalPos, !signAbove).write(base));
		data.put("SignalHeads", heads);
		GantryMount.write(data, mount, base);
		StackSize.write(data, head.size());

		BlockState sign = RUBlocks.SPEED_SIGN.get().defaultBlockState()
			.setValue(SpeedSignBlock.FACING, yaw != null ? Direction.fromYRot(yaw) : headState.getValue(SpeedSignBlock.FACING))
			.setValue(SpeedSignBlock.WALL, false).setValue(SpeedSignBlock.HEIGHT, height)
			.setValue(SpeedSignBlock.GANTRY, mount != null);
		// the post stays: the sign takes it over
		level.setBlock(base, sign, Block.UPDATE_ALL);
		if (!(level.getBlockEntity(base) instanceof SpeedSignBlockEntity placed))
			return InteractionResult.FAIL;
		placed.loadWithComponents(data, level.registryAccess());
		placed.setChanged();
		placed.notifyUpdate();
		// the head stays where it was: a sign above it makes the post a block taller (at most as tall as can be,
		// then the head goes a block down), one below it goes under it
		if (signAbove && mount == null && SpeedSignBlock.canBeTall(level, base, height + 1))
			SpeedSignBlock.setHeight(level, base, height + 1);

		level.playSound(null, base, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1, 1);
		if (player != null)
			player.displayClientMessage(Component.translatable(signAbove ? "railways_unlimited.speed_sign.above_signal"
				: "railways_unlimited.speed_sign.below_signal").withStyle(ChatFormatting.GREEN), true);
		context.getItemInHand().consume(1, player);
		return InteractionResult.CONSUME;
	}

	/** On a gantry's walkway a player standing there is not in the way (the post is thin; they get pushed aside). */
	@Override
	protected boolean canPlace(net.minecraft.world.item.context.BlockPlaceContext context,
							   net.minecraft.world.level.block.state.BlockState state) {
		if (GantryMounts.placing)
			return state.canSurvive(context.getLevel(), context.getClickedPos());
		return super.canPlace(context, state);
	}
}
