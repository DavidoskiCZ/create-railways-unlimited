package com.davzelenec.railwaysunlimited.signal;

import com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity;
import com.davzelenec.railwaysunlimited.gantry.GantryMounts;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;
import java.util.List;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A light signal: right-click a Create signal to link it (sneak-click elsewhere to forget it; the link stays on the
 * stack for the next light signals), then place it within {@link SignalHeads#LINK_RANGE} blocks (on top of that
 * signal with a second click there), or click a speed sign to mount it on it. Like a speaker and its stations.
 */
public class LightSignalItem extends BlockItem {
	public LightSignalItem(Block block, Item.Properties properties) {
		super(block, properties);
	}

	static Component tooFar() {
		return Component.translatable("railways_unlimited.light_signal.too_far", SignalHeads.LINK_RANGE)
			.withStyle(ChatFormatting.RED);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		ItemStack stack = context.getItemInHand();
		Player player = context.getPlayer();
		BlockPos linked = stack.get(RUBlocks.LINKED_SIGNAL.get());

		if (level.getBlockState(pos).is(RUBlocks.SIGNAL_GANTRY.get()) && (player == null || !player.isShiftKeyDown()))
			return onGantry(context, linked);

		if (level.getBlockEntity(pos) instanceof SignalBlockEntity) {
			// a second click on the top of the linked signal puts the head on it
			if (pos.equals(linked) && context.getClickedFace() == Direction.UP)
				return super.useOn(context);
			if (!level.isClientSide) {
				if (player instanceof ServerPlayer serverPlayer && !SpeakerPermissions.canEdit(serverPlayer)) {
					player.displayClientMessage(Component.translatable("railways_unlimited.light_signal.no_permission")
						.withStyle(ChatFormatting.RED), true);
					return InteractionResult.SUCCESS;
				}
				stack.set(RUBlocks.LINKED_SIGNAL.get(), pos.immutable());
				if (player != null)
					player.displayClientMessage(Component.translatable("railways_unlimited.light_signal.linked",
						SignalHeads.LINK_RANGE).withStyle(ChatFormatting.GREEN), true);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}

		// sneak-clicking elsewhere forgets the signal, like a speaker forgets its stations
		if (player != null && player.isShiftKeyDown() && linked != null) {
			if (!level.isClientSide) {
				stack.remove(RUBlocks.LINKED_SIGNAL.get());
				player.displayClientMessage(Component.translatable("railways_unlimited.light_signal.link_cleared")
					.withStyle(ChatFormatting.GOLD), true);
			}
			return InteractionResult.SUCCESS;
		}

		BlockState state = level.getBlockState(pos);
		BlockPos signPos = state.getBlock() instanceof SpeedSignBlock ? pos
			: state.getBlock() instanceof SpeedSignPostBlock ? SpeedSignPostBlock.signBelow(level, pos) : null;
		if (signPos != null && level.getBlockEntity(signPos) instanceof SpeedSignBlockEntity sign)
			return mount(context, sign, linked, null);

		if (linked == null && player != null && !level.isClientSide)
			player.displayClientMessage(Component.translatable("railways_unlimited.light_signal.not_linked")
				.withStyle(ChatFormatting.GOLD), true);
		return super.useOn(context);
	}

	/** Where on the top block of a speed sign's post the upper half of its (first) board begins. */
	private static final double UPPER_HALF = 10.5 / 16;

	/**
	 * On a speed sign: above its boards when the upper half of the first one (or the top) is clicked, else below
	 * them (also under a sign hanging on a block).
	 */
	private InteractionResult mount(UseOnContext context, SpeedSignBlockEntity sign, BlockPos linked,
									@Nullable Boolean forceAbove) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (linked == null) {
			if (player != null)
				player.displayClientMessage(Component.translatable("railways_unlimited.light_signal.link_first")
					.withStyle(ChatFormatting.RED), true);
			return InteractionResult.FAIL;
		}
		if (!SignalHeads.inRange(sign.getBlockPos(), linked)) {
			if (player != null)
				player.displayClientMessage(tooFar(), true);
			return InteractionResult.FAIL;
		}
		if (player != null && !player.mayBuild())
			return InteractionResult.FAIL;
		BlockState state = sign.getBlockState();
		boolean above = false;
		if (forceAbove != null)
			above = forceAbove;
		else if (sign.gantryMount() != null)
			above = GantryMounts.clickedUpperHalf(sign, context.getClickLocation());
		else if (!state.getValue(SpeedSignBlock.WALL)) {
			// the top of the post carries the boards: their upper half (or the top) means above them
			BlockPos top = sign.getBlockPos().above(state.getValue(SpeedSignBlock.HEIGHT) - 1);
			above = context.getClickedPos().equals(top) && (context.getClickedFace() == Direction.UP
				|| context.getClickLocation().y - top.getY() > UPPER_HALF);
		}
		if (!sign.mount(new SignalHeads.Mounted(linked, above))) {
			if (player != null)
				player.displayClientMessage(Component.translatable(above ? "railways_unlimited.light_signal.taken_above"
					: "railways_unlimited.light_signal.taken_below").withStyle(ChatFormatting.RED), true);
			return InteractionResult.FAIL;
		}
		// a head above the boards takes the top block: the post grows a block, so the boards stay
		int height = state.getValue(SpeedSignBlock.HEIGHT);
		if (above && sign.gantryMount() == null && SpeedSignBlock.canBeTall(level, sign.getBlockPos(), height + 1))
			SpeedSignBlock.setHeight(level, sign.getBlockPos(), height + 1);
		level.playSound(null, sign.getBlockPos(), SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1, 1);
		// together they are for the same point: the sign moves to the signal's
		boolean moved = SharedTrackPoint.linkSign(sign, linked);
		if (player != null)
			player.displayClientMessage(Component.translatable(above ? "railways_unlimited.light_signal.mounted_above"
				: "railways_unlimited.light_signal.mounted_below").withStyle(ChatFormatting.GREEN)
				.append(moved ? Component.translatable("railways_unlimited.light_signal.sign_moved")
					.withStyle(ChatFormatting.GOLD) : Component.empty()), true);
		context.getItemInHand().consume(1, player);
		return InteractionResult.CONSUME;
	}

	/**
	 * On a signal gantry: the head hangs on its side over the track of its signal, on the side the trains come from
	 * (with a speed sign hanging there: on it, above or below its boards by where it was clicked).
	 */
	private InteractionResult onGantry(UseOnContext context, @Nullable BlockPos linked) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		if (level.isClientSide)
			return InteractionResult.SUCCESS;
		if (linked == null) {
			tell(player, "railways_unlimited.light_signal.link_first");
			return InteractionResult.FAIL;
		}
		if (player != null && !player.mayBuild())
			return InteractionResult.FAIL;
		GantryBlockEntity gantry = level.getBlockEntity(context.getClickedPos()) instanceof GantryBlockEntity part
			? part.controller() : null;
		TrackTargetingBehaviour<?> signal = SharedTrackPoint.ofSignal(level, linked);
		if (gantry == null || gantry.shape() == null || signal == null)
			return InteractionResult.FAIL;
		GantryMounts.Crossing crossing = GantryMounts.ofTrackAt(level, gantry.shape(),
			Vec3.atCenterOf(signal.getGlobalPosition()));
		Float yaw = LightSignalBlock.trackYaw(level, signal);
		if (crossing == null || yaw == null) {
			tell(player, "railways_unlimited.signal_gantry.no_track");
			return InteractionResult.FAIL;
		}
		GantryMounts.Spot spot = GantryMounts.spot(gantry.shape(), gantry.getBlockPos(), crossing, yaw);
		BlockPos base = spot.pos();
		if (!SignalHeads.inRange(base, linked)) {
			if (player != null)
				player.displayClientMessage(tooFar(), true);
			return InteractionResult.FAIL;
		}
		// a speed sign there: the head goes on it, above its boards from the walkway, below them from the girder
		if (level.getBlockEntity(base) instanceof SpeedSignBlockEntity sign && sign.gantryMount() != null)
			return mount(context, sign, linked, GantryMounts.clickedHigh(gantry.shape(), context));
		if (!GantryMounts.free(level, base)) {
			tell(player, "railways_unlimited.signal_gantry.taken");
			return InteractionResult.FAIL;
		}
		GantryMounts.clear(level, base);
		InteractionResult result = GantryMounts.placeOnWalkway(() -> super.useOn(new UseOnContext(level, player,
			context.getHand(), context.getItemInHand(), GantryMounts.placingAt(base))));
		if (level.getBlockEntity(base) instanceof LightSignalBlockEntity head) {
			head.setGantryMount(spot.mount());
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

	/** Forgets a linked signal that was broken meanwhile (only where the world is loaded). */
	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
		if (level.isClientSide || level.getGameTime() % 20 != slot % 20)
			return;
		BlockPos linked = stack.get(RUBlocks.LINKED_SIGNAL.get());
		if (linked != null && level.isLoaded(linked) && !(level.getBlockEntity(linked) instanceof SignalBlockEntity))
			stack.remove(RUBlocks.LINKED_SIGNAL.get());
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		BlockPos linked = stack.get(RUBlocks.LINKED_SIGNAL.get());
		tooltip.add(linked == null
			? Component.translatable("railways_unlimited.light_signal.tooltip.unlinked").withStyle(ChatFormatting.GRAY)
			: Component.translatable("railways_unlimited.light_signal.tooltip.linked", linked.getX(), linked.getY(),
				linked.getZ()).withStyle(ChatFormatting.GRAY));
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
