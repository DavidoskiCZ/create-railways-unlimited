package com.davzelenec.railwaysunlimited.gantry;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.simibubi.create.content.equipment.wrench.IWrenchable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A part of a signal gantry: invisible (the controller draws the whole gantry), solid where the gantry is. Breaking
 * any part takes the whole gantry down; sneaking with a wrench puts what it was made of into the inventory.
 */
public class GantryBlock extends Block implements EntityBlock, IWrenchable {
	public GantryBlock(Properties properties) {
		super(properties);
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new GantryBlockEntity(pos, state);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return level.getBlockEntity(pos) instanceof GantryBlockEntity be ? be.blockShape() : Shapes.empty();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
		return true;
	}

	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return 1;
	}

	@Override
	public boolean isLadder(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
		return level.getBlockEntity(pos) instanceof GantryBlockEntity be && be.ladder();
	}

	@Override
	public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos,
									   Player player) {
		return new ItemStack(RUBlocks.SIGNAL_GANTRY_ITEM.get());
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide)
			GantryBuilder.dismantle(level, pos, player.isCreative() ? GantryBuilder.Return.NONE
				: GantryBuilder.Return.DROP, player);
		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Taken away some other way (an explosion, a command): the rest comes down too, its material dropped. */
	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
		if (!level.isClientSide && !state.is(newState.getBlock()))
			GantryBuilder.dismantle(level, pos, GantryBuilder.Return.DROP, null);
		super.onRemove(state, level, pos, newState, isMoving);
	}

	@Override
	public InteractionResult onWrenched(BlockState state, UseOnContext context) {
		return InteractionResult.PASS;
	}

	@Override
	public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
		Level level = context.getLevel();
		if (!level.isClientSide)
			GantryBuilder.dismantle(level, context.getClickedPos(), context.getPlayer() != null
				&& !context.getPlayer().isCreative() ? GantryBuilder.Return.INVENTORY : GantryBuilder.Return.NONE,
				context.getPlayer());
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
