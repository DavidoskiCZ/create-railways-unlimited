package com.davzelenec.railwaysunlimited.gantry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Builds a signal gantry on the server, and takes it down. */
public final class GantryBuilder {
	/** Where what a gantry was made of goes when it comes down. */
	public enum Return { DROP, INVENTORY, NONE }

	/** The ground at a column must stay this far under the deck. */
	private static final double MIN_COLUMN = 2;

	private static boolean dismantling;

	private GantryBuilder() {}

	/** Plans the gantry again from the clicks, checks it, charges for it (not in creative) and builds it. */
	public static void build(ServerPlayer player, GantryClick first, GantryClick second, int height, int distance) {
		Level level = player.level();
		GantryLayout.Planned planned = GantryLayout.plan(level, first, second, height, distance);
		GantryLayout layout = planned.layout();
		if (layout == null) {
			tell(player, planned.problem().key);
			return;
		}
		GantryShape shape = GantryShape.of(level, layout);
		if (groundTooHigh(shape)) {
			tell(player, "railways_unlimited.signal_gantry.ground_high");
			return;
		}
		Set<BlockPos> parts = shape.parts();
		List<BlockPos> signs = new ArrayList<>();
		for (BlockPos pos : parts) {
			BlockState state = level.getBlockState(pos);
			if (!level.isLoaded(pos) || !level.mayInteract(player, pos) || level.isOutsideBuildHeight(pos)) {
				tell(player, "railways_unlimited.signal_gantry.blocked");
				return;
			}
			if (isSign(state))
				signs.add(pos);
			else if (!state.canBeReplaced()) {
				tell(player, "railways_unlimited.signal_gantry.blocked");
				return;
			}
		}
		GantryLayout.Cost cost = shape.cost();
		if (!player.isCreative()) {
			if (count(player, girder()) < cost.girders() || count(player, sheet()) < cost.sheets()) {
				tell(player, "railways_unlimited.signal_gantry.missing");
				return;
			}
			take(player, girder(), cost.girders());
			take(player, sheet(), cost.sheets());
		}
		// a sign standing in the way is taken down and dropped
		for (BlockPos pos : signs)
			if (isSign(level.getBlockState(pos)))
				level.destroyBlock(pos, true, player);
		List<BlockPos> list = new ArrayList<>(parts);
		BlockState part = RUBlocks.SIGNAL_GANTRY.get().defaultBlockState();
		BlockPos controller = list.get(0);
		for (BlockPos pos : list)
			level.setBlock(pos, part, Block.UPDATE_ALL);
		if (level.getBlockEntity(controller) instanceof GantryBlockEntity be)
			be.makeController(shape, player.isCreative() ? new GantryLayout.Cost(0, 0) : cost, list);
		for (BlockPos pos : list)
			if (!pos.equals(controller) && level.getBlockEntity(pos) instanceof GantryBlockEntity be)
				be.setController(controller);
		level.playSound(null, controller, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.8f);
		player.displayClientMessage(Component.translatable("railways_unlimited.signal_gantry.built")
			.withStyle(ChatFormatting.GREEN), true);
	}

	/** Takes down the whole gantry {@code pos} is a part of; what it was made of goes where {@code back} says. */
	public static void dismantle(Level level, BlockPos pos, Return back, @Nullable Player player) {
		if (dismantling || !(level.getBlockEntity(pos) instanceof GantryBlockEntity part))
			return;
		GantryBlockEntity controller = part.controller();
		List<BlockPos> parts = controller != null ? List.copyOf(controller.parts()) : List.of(pos);
		GantryLayout.Cost cost = controller != null ? controller.cost() : new GantryLayout.Cost(0, 0);
		dismantling = true;
		try {
			for (BlockPos at : parts)
				if (level.getBlockState(at).is(RUBlocks.SIGNAL_GANTRY.get()))
					level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		} finally {
			dismantling = false;
		}
		if (back == Return.NONE)
			return;
		List<ItemStack> stacks = new ArrayList<>();
		split(stacks, girder(), cost.girders());
		split(stacks, sheet(), cost.sheets());
		for (ItemStack stack : stacks) {
			if (back == Return.INVENTORY && player != null)
				player.getInventory().placeItemBackInInventory(stack);
			else
				Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
		}
	}

	/** Whether the ground at a column comes up too close under the deck. */
	public static boolean groundTooHigh(GantryShape shape) {
		return shape.deckY() - Math.max(shape.groundA(), shape.groundB()) < MIN_COLUMN;
	}

	static boolean isSign(BlockState state) {
		Block block = state.getBlock();
		return block instanceof SpeedSignBlock || block instanceof SpeedSignPostBlock || block instanceof LightSignalBlock;
	}

	private static Item girder() {
		return AllBlocks.METAL_GIRDER.get().asItem();
	}

	private static Item sheet() {
		return AllItems.IRON_SHEET.get();
	}

	private static int count(Player player, Item item) {
		return player.getInventory().countItem(item);
	}

	private static void take(Player player, Item item, int amount) {
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize() && amount > 0; i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.is(item)) {
				int taken = Math.min(amount, stack.getCount());
				stack.shrink(taken);
				amount -= taken;
			}
		}
	}

	private static void split(List<ItemStack> stacks, Item item, int amount) {
		while (amount > 0) {
			int count = Math.min(amount, item.getDefaultMaxStackSize());
			stacks.add(new ItemStack(item, count));
			amount -= count;
		}
	}

	private static void tell(Player player, String key) {
		player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
	}
}
