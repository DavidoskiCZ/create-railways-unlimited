package com.davzelenec.railwaysunlimited.signal;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.client.SpeedSignScreen;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A light signal: a head of three lamps showing the state of a Create signal, on a post like a speed sign (the
 * blocks above are {@link SpeedSignPostBlock}s) or hanging on the side of a block.
 */
public class LightSignalBlock extends Block implements EntityBlock, IWrenchable {
	public static final Map<Direction, VoxelShape> POST_WITH_HEAD = new EnumMap<>(Direction.class);
	private static final Map<Direction, VoxelShape> WALL_SHAPES = new EnumMap<>(Direction.class);

	static {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			POST_WITH_HEAD.put(facing, Shapes.or(box(facing, 7, 0, 7, 9, 16, 9), box(facing, 5, 1, 2.4, 11, 16, 7)));
			WALL_SHAPES.put(facing, Shapes.or(box(facing, 5, 1, 11, 11, 16, 16)));
		}
	}

	public LightSignalBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(SpeedSignBlock.FACING, Direction.NORTH)
			.setValue(SpeedSignBlock.WALL, false).setValue(SpeedSignBlock.HEIGHT, 1)
			.setValue(SpeedSignBlock.GANTRY, false));
	}

	private static VoxelShape box(Direction facing, double x1, double y1, double z1, double x2, double y2, double z2) {
		return switch (facing) {
			case SOUTH -> Block.box(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
			case WEST -> Block.box(z1, y1, 16 - x2, z2, y2, 16 - x1);
			case EAST -> Block.box(16 - z2, y1, x1, 16 - z1, y2, x2);
			default -> Block.box(x1, y1, z1, x2, y2, z2);
		};
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SpeedSignBlock.FACING, SpeedSignBlock.WALL, SpeedSignBlock.HEIGHT, SpeedSignBlock.GANTRY);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (face.getAxis().isHorizontal())
			return defaultBlockState().setValue(SpeedSignBlock.FACING, face).setValue(SpeedSignBlock.WALL, true);
		BlockState hanging = SpeedSignBlock.hangingAbove(context);
		if (hanging != null)
			return defaultBlockState().setValue(SpeedSignBlock.FACING, hanging.getValue(SpeedSignBlock.FACING))
				.setValue(SpeedSignBlock.WALL, true);
		return defaultBlockState().setValue(SpeedSignBlock.FACING, context.getHorizontalDirection().getOpposite())
			.setValue(SpeedSignBlock.WALL, false);
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new LightSignalBlockEntity(pos, state);
	}

	/** The server works out what the head shows. */
	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
		BlockEntityType<T> type) {
		return level.isClientSide ? null : (l, p, s, be) -> {
			if (be instanceof LightSignalBlockEntity head)
				head.serverTick();
		};
	}

	/** On a post: faces its signal's trains at the exact angle of the track, and the player picks how tall it is. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
							ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!level.isClientSide && level.getBlockEntity(pos) instanceof LightSignalBlockEntity head) {
			BlockPos signal = head.getSignal();
			if (signal != null && !SignalHeads.inRange(pos, signal)) {
				head.setSignal(null);
				if (placer instanceof Player player)
					player.displayClientMessage(LightSignalItem.tooFar(), true);
			}
			// hanging under a speed sign: the sign is for the same point as the signal
			if (state.getValue(SpeedSignBlock.WALL) && head.getSignal() != null
				&& level.getBlockEntity(pos.above()) instanceof SpeedSignBlockEntity sign
				&& sign.getBlockState().getValue(SpeedSignBlock.WALL) && SharedTrackPoint.linkSign(sign, signal)
				&& placer instanceof Player player)
				player.displayClientMessage(Component.translatable("railways_unlimited.light_signal.sign_moved")
					.withStyle(ChatFormatting.GOLD), true);
			Float yaw = signal == null ? null : trackYaw(level, signal);
			if (yaw != null && !state.getValue(SpeedSignBlock.WALL)) {
				head.setYaw(yaw);
				level.setBlock(pos, state.setValue(SpeedSignBlock.FACING, Direction.fromYRot(yaw)), Block.UPDATE_ALL);
			}
		}
		if (level.isClientSide && !state.getValue(SpeedSignBlock.WALL) && placer instanceof Player player
			&& player.isLocalPlayer())
			SpeedSignScreen.pickHeight(pos);
	}

	/**
	 * The yaw facing the trains the signal at {@code signalPos} is for, at the exact angle of the track at its point,
	 * or null.
	 */
	@Nullable
	public static Float trackYaw(Level level, BlockPos signalPos) {
		if (!(level.getBlockEntity(signalPos) instanceof SignalBlockEntity signal))
			return null;
		return trackYaw(level, signal.edgePoint);
	}

	/** The yaw facing the trains a track link is for, at the exact angle of the track (also on curves), or null. */
	@Nullable
	public static Float trackYaw(Level level, TrackTargetingBehaviour<?> target) {
		return trackYaw(level, target.getGlobalPosition(), target.getTargetDirection(), target.getTargetBezier());
	}

	/**
	 * The yaw facing the trains a point of the track is for (as a track targeting item picks it: the track block, the
	 * direction and the curve), or null.
	 */
	@Nullable
	public static Float trackYaw(Level level, BlockPos trackPos, net.minecraft.core.Direction.AxisDirection direction,
								 @Nullable BezierTrackPointLocation bezier) {
		BlockState trackState = level.getBlockState(trackPos);
		if (!(trackState.getBlock() instanceof ITrackBlock track))
			return null;
		Vec3 travel;
		if (bezier != null) {
			if (!(level.getBlockEntity(trackPos) instanceof TrackBlockEntity trackBE))
				return null;
			BezierConnection curve = trackBE.getConnections().get(bezier.curveTarget());
			if (curve == null)
				return null;
			double length = Mth.floor(curve.getLength() * 2);
			int segment = bezier.segment() + 1;
			travel = curve.getPosition((segment + 1) / length).subtract(curve.getPosition((segment - 1) / length))
				.scale(direction.getStep());
		} else {
			List<Vec3> axes = track.getTrackAxes(level, trackPos, trackState);
			if (axes.isEmpty())
				return null;
			travel = axes.get(0).scale(direction.getStep());
		}
		double x = travel.x, z = travel.z;
		if (x * x + z * z < 1e-8)
			return null;
		return (float) Math.toDegrees(Math.atan2(-x, z));
	}

	@Override
	protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
		return state.getValue(SpeedSignBlock.GANTRY) ? net.minecraft.world.level.block.RenderShape.INVISIBLE
			: super.getRenderShape(state);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		com.davzelenec.railwaysunlimited.gantry.GantryMount mount =
			com.davzelenec.railwaysunlimited.gantry.GantryMount.of(level, pos);
		if (mount != null)
			return mount.outline(pos, com.davzelenec.railwaysunlimited.gantry.GantryMount.HEAD_ONLY);
		Direction facing = state.getValue(SpeedSignBlock.FACING);
		if (state.getValue(SpeedSignBlock.WALL))
			return WALL_SHAPES.get(facing);
		return (state.getValue(SpeedSignBlock.HEIGHT) == 1 ? POST_WITH_HEAD : SpeedSignBlock.POST).get(facing);
	}

	/** Hanging on a gantry: as solid as the gantry part it took the place of. */
	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		com.davzelenec.railwaysunlimited.gantry.GantryMount mount =
			com.davzelenec.railwaysunlimited.gantry.GantryMount.of(level, pos);
		if (mount != null)
			return mount.collision(level, pos);
		return super.getCollisionShape(state, level, pos, context);
	}

	/** Its post goes with it (not when a speed sign takes its place on it). */
	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
		if (!state.is(newState.getBlock()) && !SpeedSignBlock.isMast(newState)) {
			SpeedSignBlock.removePost(level, pos, state.getValue(SpeedSignBlock.HEIGHT));
			com.davzelenec.railwaysunlimited.gantry.GantryMounts.removed(level, pos, newState);
		}
		super.onRemove(state, level, pos, newState, isMoving);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
											   BlockHitResult hit) {
		return InteractionResult.PASS;
	}

	/** Turned with a wrench: the post parts above turn with it, and a head at the track's angle by as much. */
	@Override
	public InteractionResult onWrenched(BlockState state, UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		// hanging on a gantry it faces the way the gantry sets
		if (com.davzelenec.railwaysunlimited.gantry.GantryMount.of(level, pos) != null)
			return InteractionResult.PASS;
		float before = level.getBlockEntity(pos) instanceof LightSignalBlockEntity head ? head.headYaw() : 0;
		InteractionResult result = IWrenchable.super.onWrenched(state, context);
		BlockState turned = level.getBlockState(pos);
		if (level.isClientSide || !(turned.getBlock() instanceof LightSignalBlock) || turned.getValue(SpeedSignBlock.WALL))
			return result;
		Direction facing = turned.getValue(SpeedSignBlock.FACING);
		if (level.getBlockEntity(pos) instanceof LightSignalBlockEntity head)
			head.setYaw(before + facing.toYRot() - state.getValue(SpeedSignBlock.FACING).toYRot());
		for (int i = 1; i < turned.getValue(SpeedSignBlock.HEIGHT); i++) {
			BlockState part = level.getBlockState(pos.above(i));
			if (part.getBlock() instanceof SpeedSignPostBlock)
				level.setBlock(pos.above(i), part.setValue(SpeedSignPostBlock.FACING, facing), Block.UPDATE_ALL);
		}
		return result;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(SpeedSignBlock.FACING, rotation.rotate(state.getValue(SpeedSignBlock.FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(SpeedSignBlock.FACING)));
	}
}
