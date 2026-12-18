package com.davzelenec.railwaysunlimited.sign;

import com.davzelenec.railwaysunlimited.RUBlocks;

import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The upper part of a tall speed sign's post; {@link #TOP} carries the boards. It belongs to the
 * {@link SpeedSignBlock} below it: breaking it breaks the sign.
 */
public class SpeedSignPostBlock extends Block implements com.simibubi.create.content.equipment.wrench.IWrenchable {
	public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final BooleanProperty TOP = BooleanProperty.create("top");

	public SpeedSignPostBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TOP, true));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, TOP);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		BlockPos base = signBelow(level, pos);
		BlockState sign = base == null ? null : level.getBlockState(base);
		// a speed sign's boards and the light signal heads mounted on it, each in its block
		if (sign != null && sign.getBlock() instanceof SpeedSignBlock && !sign.getValue(SpeedSignBlock.WALL))
			return SpeedSignBlock.partShape(level, base, sign, pos.getY() - base.getY());
		if (!state.getValue(TOP))
			return SpeedSignBlock.POST.get(state.getValue(FACING));
		// the top of a light signal's post carries its head, in front of the post
		boolean head = sign != null && sign.getBlock() instanceof LightSignalBlock;
		return (head ? LightSignalBlock.POST_WITH_HEAD : SpeedSignBlock.POST_WITH_BOARD).get(state.getValue(FACING));
	}

	/** The sign this post part belongs to, or null. */
	public static BlockPos signBelow(BlockGetter level, BlockPos pos) {
		for (int i = 1; i < SpeedSignBlock.MAX_HEIGHT; i++) {
			BlockState below = level.getBlockState(pos.below(i));
			if (SpeedSignBlock.isMast(below))
				return below.getValue(SpeedSignBlock.HEIGHT) > i ? pos.below(i) : null;
			if (!(below.getBlock() instanceof SpeedSignPostBlock))
				return null;
		}
		return null;
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, InteractionHand hand, BlockHitResult hit) {
		BlockPos sign = signBelow(level, pos);
		return sign == null ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
			: SpeedSignBlock.dye(level, sign, player, stack);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
											   BlockHitResult hit) {
		BlockPos sign = signBelow(level, pos);
		if (sign == null)
			return InteractionResult.PASS;
		// as if the sign itself was clicked
		return level.getBlockState(sign).useWithoutItem(level, player, hit.withPosition(sign));
	}

	/** A wrench on the post sizes the sign it belongs to. */
	@Override
	public InteractionResult onWrenched(BlockState state, net.minecraft.world.item.context.UseOnContext context) {
		return StackSize.cycle(context.getLevel(), signBelow(context.getLevel(), context.getClickedPos()),
			context.getPlayer());
	}

	/** Not taken apart on its own: it is part of its sign. */
	@Override
	public InteractionResult onSneakWrenched(BlockState state, net.minecraft.world.item.context.UseOnContext context) {
		return InteractionResult.PASS;
	}

	/** Breaking the post in creative takes the sign without dropping it. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		BlockPos sign = signBelow(level, pos);
		if (sign != null && player.isCreative() && !level.isClientSide) {
			SpeedSignBlock.forgetHeadsInCreative(level, sign, player);
			level.setBlock(sign, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
		if (!state.is(newState.getBlock()) && !level.isClientSide) {
			BlockPos sign = signBelow(level, pos);
			if (sign != null)
				level.destroyBlock(sign, true);
		}
		super.onRemove(state, level, pos, newState, isMoving);
	}

	/** Left without its sign (moved or broken some other way), it goes too. */
	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return signBelow(level, pos) != null;
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
									 net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
		return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get());
	}
}
