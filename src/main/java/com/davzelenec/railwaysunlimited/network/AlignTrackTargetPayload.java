package com.davzelenec.railwaysunlimited.network;

import java.util.Optional;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.davzelenec.railwaysunlimited.track.TrackAlignment;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;
import com.simibubi.create.content.trains.track.TrackTargetingBlockItem;
import com.simibubi.create.foundation.utility.CreateLang;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: a click on track with a speed sign or signal while the align key is held, see
 * {@link TrackAlignment}. The item picks the point level with the neighbour's; a speed sign lined up with a speed
 * sign is put up right away where that one stands, moved across to this track (the player then picks the height,
 * starting from the neighbour's).
 */
public record AlignTrackTargetPayload(BlockPos pos, Optional<BlockPos> curveKey, Vec3 aim, Vec3 look)
	implements CustomPacketPayload {
	public static final Type<AlignTrackTargetPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("align_track_target"));
	private static final StreamCodec<ByteBuf, Vec3> VEC3 = StreamCodec.composite(
		ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new);
	public static final StreamCodec<ByteBuf, AlignTrackTargetPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, AlignTrackTargetPayload::pos,
		ByteBufCodecs.optional(BlockPos.STREAM_CODEC), AlignTrackTargetPayload::curveKey,
		VEC3, AlignTrackTargetPayload::aim,
		VEC3, AlignTrackTargetPayload::look,
		AlignTrackTargetPayload::new);
	private static final double MAX_DISTANCE = 24;

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	/** The item lines up: a speed sign or a signal. */
	public static boolean lines(ItemStack stack) {
		if (!(stack.getItem() instanceof TrackTargetingBlockItem item))
			return false;
		EdgePointType<?> type = item.getType(stack);
		return type == SpeedSignPoint.TYPE || type == EdgePointType.SIGNAL;
	}

	public static void handle(AlignTrackTargetPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (context.player() instanceof ServerPlayer player)
				align(player, payload);
		});
	}

	/** Lines up the item in the player's main hand (and maybe puts the sign up). */
	public static void align(Player player, AlignTrackTargetPayload payload) {
		{
			ItemStack stack = player.getMainHandItem();
			Level level = player.level();
			BlockPos pos = payload.pos();
			if (!lines(stack) || !level.isLoaded(pos)
				|| player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE * MAX_DISTANCE
				|| payload.aim().distanceToSqr(Vec3.atCenterOf(pos)) > 64 * 64)
				return;
			TrackAlignment.Aligned aligned = TrackAlignment.find(level, pos, payload.curveKey().orElse(null),
				payload.aim(), payload.look());
			if (aligned == null) {
				deny(player, pos, Component.translatable("railways_unlimited.align.none"));
				return;
			}
			EdgePointType<?> type = ((TrackTargetingBlockItem) stack.getItem()).getType(stack);
			if (occupied(aligned, type)) {
				deny(player, pos, CreateLang.translateDirect("track_target.occupied"));
				return;
			}
			stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS, aligned.base());
			stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_DIRECTION, aligned.front());
			if (aligned.bezier() != null)
				stack.set(AllDataComponents.TRACK_TARGETING_ITEM_BEZIER, aligned.bezier());
			else
				stack.remove(AllDataComponents.TRACK_TARGETING_ITEM_BEZIER);
			AlignedTarget.setOnItem(stack, aligned.point());
			AllSoundEvents.CONTROLLER_CLICK.play(level, null, pos, 1, 1);
			boolean sign = aligned.reference().point() instanceof SpeedSignPoint;
			player.displayClientMessage(Component.translatable("railways_unlimited.align.set",
				Component.translatable(sign ? "railways_unlimited.align.sign" : "railways_unlimited.align.signal"))
				.withStyle(ChatFormatting.GREEN), true);
			if (sign && type == SpeedSignPoint.TYPE)
				putUpLikeNeighbour(player, stack, aligned, payload.look());
		}
	}

	private static void deny(Player player, BlockPos pos, Component message) {
		player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
		AllSoundEvents.DENY.play(player.level(), null, pos, .5f, 1);
	}

	/** Another point too close on the same track, as Create checks it for a block. */
	private static boolean occupied(TrackAlignment.Aligned aligned, EdgePointType<?> type) {
		for (TrackEdgePoint point : aligned.edge().getEdgeData().getPoints()) {
			double distance = Math.abs(point.getLocationOn(aligned.edge()) - aligned.position());
			if (distance > .75)
				continue;
			if (point.canCoexistWith(type, aligned.front()) && distance < .25)
				continue;
			return true;
		}
		return false;
	}

	/**
	 * Puts the speed sign where the neighbour's stands, moved across by the distance between the tracks: on a post
	 * as tall, or on the same kind of wall. Left to the player when that spot is taken.
	 */
	private static void putUpLikeNeighbour(Player player, ItemStack stack, TrackAlignment.Aligned aligned,
										   Vec3 look) {
		SpeedSignPoint reference = (SpeedSignPoint) aligned.reference().point();
		Vec3 way = aligned.reference().way();
		BlockPos front = reference.signPos(true), back = reference.signPos(false);
		// the neighbour's sign for trains going the way the player looks, else its other one
		BlockPos model = way.dot(look) >= 0 ? (front != null ? front : back) : (back != null ? back : front);
		Level level = player.level();
		if (model == null || !(level.getBlockEntity(model) instanceof SpeedSignBlockEntity))
			return;
		BlockState modelState = level.getBlockState(model);
		if (!(modelState.getBlock() instanceof SpeedSignBlock))
			return;
		Vec3 across = aligned.point().subtract(aligned.reference().at());
		Vec3 spot = Vec3.atCenterOf(model).add(across.x, 0, across.z);
		BlockPos target = BlockPos.containing(spot.x, model.getY() + Math.round(across.y), spot.z);
		if (!level.getBlockState(target).canBeReplaced())
			return;
		BlockHitResult hit;
		if (modelState.getValue(SpeedSignBlock.WALL)) {
			Direction facing = modelState.getValue(SpeedSignBlock.FACING);
			BlockPos wall = target.relative(facing.getOpposite());
			if (!level.getBlockState(wall).isFaceSturdy(level, wall, facing))
				return;
			hit = new BlockHitResult(Vec3.atCenterOf(wall).relative(facing, 0.5), facing, wall, false);
		} else {
			BlockPos ground = target.below();
			if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP))
				return;
			hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false);
		}
		InteractionResult result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
		if (!result.consumesAction() || !(level.getBlockState(target).getBlock() instanceof SpeedSignBlock))
			return;
		if (!modelState.getValue(SpeedSignBlock.WALL)) {
			int height = modelState.getValue(SpeedSignBlock.HEIGHT);
			if (height > 1 && SpeedSignBlock.canBeTall(level, target, height))
				SpeedSignBlock.setHeight(level, target, height);
			if (player instanceof ServerPlayer serverPlayer)
				PacketDistributor.sendToPlayer(serverPlayer, new SpeedSignPickHeightPayload(target));
		}
	}
}
