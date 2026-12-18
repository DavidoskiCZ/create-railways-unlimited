package com.davzelenec.railwaysunlimited.sign;

import java.util.EnumMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.client.SpeedSignScreen;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.davzelenec.railwaysunlimited.signal.LightSignalItem;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A speed sign (Czech "rychlostník"): yellow boards showing speeds in km/h, one for each of its rules. Placed on top
 * of a block it stands on a post {@link #HEIGHT} blocks tall (the blocks above are {@link SpeedSignPostBlock}s);
 * placed against the side of a block it hangs on it. {@link #FACING} is where the boards face.
 */
public class SpeedSignBlock extends Block implements IBE<SpeedSignBlockEntity>, IWrenchable {
	public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final BooleanProperty WALL = BooleanProperty.create("wall");
	/** Hanging on a signal gantry: drawn only by its block entity (no post of its own). */
	public static final BooleanProperty GANTRY = BooleanProperty.create("gantry");
	public static final int MAX_HEIGHT = 10;
	public static final IntegerProperty HEIGHT = IntegerProperty.create("height", 1, MAX_HEIGHT);

	public static final Map<Direction, VoxelShape> POST = new EnumMap<>(Direction.class);
	static final Map<Direction, VoxelShape> POST_WITH_BOARD = new EnumMap<>(Direction.class);
	private static final Map<Direction, VoxelShape> WALL_SHAPES = new EnumMap<>(Direction.class);

	static {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			// boxes for boards facing north, turned to the facing
			// the post in the middle, so boards can turn around it to any angle
			VoxelShape post = box(facing, 7, 0, 7, 9, 16, 9);
			POST.put(facing, post);
			POST_WITH_BOARD.put(facing, Shapes.or(post, box(facing, 2, 5, 6, 14, 16, 7)));
			WALL_SHAPES.put(facing, Shapes.or(box(facing, 2, 2, 14, 14, 15, 15), box(facing, 6, 6, 15, 10, 10, 16)));
		}
	}

	public SpeedSignBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WALL, false)
			.setValue(HEIGHT, 1).setValue(GANTRY, false));
	}

	/** A box given for a board facing north (towards -z), turned so the board faces {@code facing}. */
	static VoxelShape box(Direction facing, double x1, double y1, double z1, double x2, double y2, double z2) {
		return switch (facing) {
			case SOUTH -> Block.box(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
			case WEST -> Block.box(z1, y1, 16 - x2, z2, y2, 16 - x1);
			case EAST -> Block.box(16 - z2, y1, x1, 16 - z1, y2, x2);
			default -> Block.box(x1, y1, z1, x2, y2, z2);
		};
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, WALL, HEIGHT, GANTRY);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (face.getAxis().isHorizontal())
			return defaultBlockState().setValue(FACING, face).setValue(WALL, true);
		BlockState hanging = hangingAbove(context);
		if (hanging != null)
			return defaultBlockState().setValue(FACING, hanging.getValue(FACING)).setValue(WALL, true);
		// on a post, facing the player
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
			.setValue(WALL, false);
	}

	/**
	 * A speed sign or light signal hanging on a block whose bottom was clicked: what is placed hangs under it, the
	 * same way round; else null.
	 */
	@Nullable
	public static BlockState hangingAbove(BlockPlaceContext context) {
		if (context.getClickedFace() != Direction.DOWN)
			return null;
		BlockState above = context.getLevel().getBlockState(context.getClickedPos().above());
		return isMast(above) && above.getValue(WALL) ? above : null;
	}

	/** On a post: the player picks how tall it is. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
							ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		// on a post the boards face the trains at the exact angle of the track
		if (!level.isClientSide && !state.getValue(WALL) && level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign) {
			Float yaw = sign.trackYaw();
			if (yaw != null) {
				sign.setYaw(yaw);
				level.setBlock(pos, state.setValue(FACING, Direction.fromYRot(yaw)), Block.UPDATE_ALL);
			}
		}
		if (level.isClientSide && !state.getValue(WALL) && placer instanceof Player player && player.isLocalPlayer())
			SpeedSignScreen.pickHeight(pos);
	}

	@Override
	protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
		return state.getValue(GANTRY) ? net.minecraft.world.level.block.RenderShape.INVISIBLE
			: super.getRenderShape(state);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		com.davzelenec.railwaysunlimited.gantry.GantryMount mount =
			com.davzelenec.railwaysunlimited.gantry.GantryMount.of(level, pos);
		if (mount != null && level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)
			return mount.outline(pos, com.davzelenec.railwaysunlimited.gantry.GantryMount.stackPixels(sign));
		Direction facing = state.getValue(FACING);
		if (state.getValue(WALL))
			return WALL_SHAPES.get(facing);
		return partShape(level, pos, state, 0);
	}

	/**
	 * The block {@code index} above a sign on a post (0: the sign's own block): a mounted light signal head above
	 * the boards is in the top block (as on its own post) and the boards in the one under it; else the boards are in
	 * the top block and a head below them in the one under it.
	 */
	public static VoxelShape partShape(BlockGetter level, BlockPos base, BlockState sign, int index) {
		Direction facing = sign.getValue(FACING);
		int height = sign.getValue(HEIGHT);
		boolean upper = false, lower = false;
		if (level.getBlockEntity(base) instanceof SpeedSignBlockEntity be)
			for (SignalHeads.Mounted head : be.getHeads()) {
				upper |= head.above();
				lower |= !head.above();
			}
		int boards = upper ? height - 2 : height - 1;
		if (upper && index == height - 1 || lower && index == boards - 1)
			return LightSignalBlock.POST_WITH_HEAD.get(facing);
		return (index == boards ? POST_WITH_BOARD : POST).get(facing);
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, InteractionHand hand, BlockHitResult hit) {
		return dye(level, pos, player, stack);
	}

	/** Mounted light signal heads come off as items (not in creative). */
	static void dropHeads(Level level, BlockPos pos, int count, @Nullable Player player) {
		if (player != null && player.isCreative())
			return;
		for (int i = 0; i < count; i++)
			Block.popResource(level, pos, new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get()));
	}

	/**
	 * A dye on a lit sign colours its light dots, and is used up (not in creative). @return whether that happened;
	 * anything else goes on as without the item
	 */
	static ItemInteractionResult dye(Level level, BlockPos signPos, Player player, ItemStack stack) {
		// a light signal is mounted on the sign by the item
		if (stack.getItem() instanceof LightSignalItem)
			return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
		if (!(stack.getItem() instanceof DyeItem dye) || !(level.getBlockEntity(signPos) instanceof SpeedSignBlockEntity sign)
			|| !sign.isLit())
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		if (sign.getColor() == dye.getDyeColor())
			return ItemInteractionResult.CONSUME;
		if (!level.isClientSide) {
			if (player instanceof ServerPlayer serverPlayer && !SpeakerPermissions.canEdit(serverPlayer)) {
				player.displayClientMessage(Component.translatable("railways_unlimited.speed_sign.no_permission")
					.withStyle(ChatFormatting.RED), true);
				return ItemInteractionResult.CONSUME;
			}
			sign.setColor(dye.getDyeColor());
			level.playSound(null, signPos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
			stack.consume(1, player);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
											   BlockHitResult hit) {
		// sneaking: takes the mounted light signals off
		if (player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign
			&& !sign.getHeads().isEmpty()) {
			if (!level.isClientSide) {
				boolean upper = !state.getValue(WALL) && sign.getHeads().stream().anyMatch(SignalHeads.Mounted::above);
				dropHeads(level, pos, sign.unmountAll(), player);
				// the head above was in the top block: the boards stay where they are
				if (upper && state.getValue(HEIGHT) > 1)
					setHeight(level, pos, state.getValue(HEIGHT) - 1);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
		if (level.isClientSide)
			SpeedSignScreen.open(pos);
		return InteractionResult.sidedSuccess(level.isClientSide);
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

	/** Broken in creative: its mounted light signals go without dropping. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		forgetHeadsInCreative(level, pos, player);
		return super.playerWillDestroy(level, pos, state, player);
	}

	static void forgetHeadsInCreative(Level level, BlockPos pos, Player player) {
		if (player.isCreative() && !level.isClientSide && level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)
			sign.unmountAll();
	}

	/** Takes the sign off the track graph and its post with it. */
	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
		if (!state.is(newState.getBlock())) {
			if (!level.isClientSide && level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)
				dropHeads(level, pos, sign.getHeads().size(), null);
			removePost(level, pos, state.getValue(HEIGHT));
			com.davzelenec.railwaysunlimited.gantry.GantryMounts.removed(level, pos, newState);
			IBE.onRemove(state, level, pos, newState);
			return;
		}
		super.onRemove(state, level, pos, newState, isMoving);
	}

	/** The post blocks above a sign standing {@code height} blocks tall. */
	public static void removePost(Level level, BlockPos pos, int height) {
		for (int i = 1; i < height; i++) {
			BlockPos above = pos.above(i);
			if (level.getBlockState(above).getBlock() instanceof SpeedSignPostBlock)
				level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	/**
	 * A block standing on a post of {@link SpeedSignPostBlock}s or hanging on a block like a speed sign, with its
	 * {@link #FACING}, {@link #WALL} and {@link #HEIGHT}: a speed sign or a light signal.
	 */
	public static boolean isMast(BlockState state) {
		return state.getBlock() instanceof SpeedSignBlock || state.getBlock() instanceof LightSignalBlock;
	}

	/** Whether a sign on a post at {@code pos} can be {@code height} blocks tall: room above it. */
	public static boolean canBeTall(BlockGetter level, BlockPos pos, int height) {
		if (height < 1 || height > MAX_HEIGHT)
			return false;
		for (int i = 1; i < height; i++) {
			BlockState above = level.getBlockState(pos.above(i));
			if (!above.canBeReplaced() && !(above.getBlock() instanceof SpeedSignPostBlock))
				return false;
		}
		return true;
	}

	/** Makes the post of the sign at {@code pos} {@code height} blocks tall. @return whether it could */
	public static boolean setHeight(Level level, BlockPos pos, int height) {
		BlockState state = level.getBlockState(pos);
		if (!isMast(state) || state.getValue(WALL) || !canBeTall(level, pos, height))
			return false;
		int old = state.getValue(HEIGHT);
		if (old == height)
			return true;
		// the sign first: post parts above its new height then no longer belong to it, removing them is harmless
		Direction facing = state.getValue(FACING);
		level.setBlock(pos, state.setValue(HEIGHT, height), Block.UPDATE_ALL);
		for (int i = height; i < old; i++)
			if (level.getBlockState(pos.above(i)).getBlock() instanceof SpeedSignPostBlock)
				level.setBlock(pos.above(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		for (int i = 1; i < height; i++)
			level.setBlock(pos.above(i), RUBlocks.SPEED_SIGN_POST.get().defaultBlockState()
				.setValue(SpeedSignPostBlock.FACING, facing)
				.setValue(SpeedSignPostBlock.TOP, i == height - 1), Block.UPDATE_ALL);
		return true;
	}

	/** Turned with a wrench: the post parts above turn with it. */
	@Override
	public InteractionResult onWrenched(BlockState state, UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		// hanging on a gantry it faces the way the gantry sets
		if (com.davzelenec.railwaysunlimited.gantry.GantryMount.of(level, pos) != null)
			return InteractionResult.PASS;
		float before = level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign ? sign.boardYaw() : 0;
		InteractionResult result = IWrenchable.super.onWrenched(state, context);
		BlockState turned = level.getBlockState(pos);
		// boards at the track's angle turn by as much as the block did
		if (!level.isClientSide && turned.getBlock() instanceof SpeedSignBlock
			&& level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign && !turned.getValue(WALL))
			sign.setYaw(before + turned.getValue(FACING).toYRot() - state.getValue(FACING).toYRot());
		if (!level.isClientSide && turned.getBlock() instanceof SpeedSignBlock && !turned.getValue(WALL))
			for (int i = 1; i < turned.getValue(HEIGHT); i++) {
				BlockState part = level.getBlockState(pos.above(i));
				if (part.getBlock() instanceof SpeedSignPostBlock)
					level.setBlock(pos.above(i), part.setValue(SpeedSignPostBlock.FACING, turned.getValue(FACING)),
						Block.UPDATE_ALL);
			}
		return result;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	public Class<SpeedSignBlockEntity> getBlockEntityClass() {
		return SpeedSignBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends SpeedSignBlockEntity> getBlockEntityType() {
		return RUBlocks.SPEED_SIGN_BLOCK_ENTITY.get();
	}
}
