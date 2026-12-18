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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SharedTrackPoint;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import net.minecraft.nbt.CompoundTag;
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
	public static void build(ServerPlayer player, GantryClick first, GantryClick second, int height, int distance,
							 GantryStyle style) {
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
		List<GantryStyle.Need> needs = style.needs(shape.cost());
		List<ItemStack> paid = List.of();
		if (!player.isCreative()) {
			if (!GantryPayment.canPay(player, needs)) {
				tell(player, "railways_unlimited.signal_gantry.missing");
				return;
			}
			paid = GantryPayment.take(player, needs);
		}
		// a sign standing in the way is taken down, to stand on the gantry over its track
		List<Moved> moved = new ArrayList<>();
		for (BlockPos pos : signs) {
			Moved one = takeAway(level, pos);
			if (one != null)
				moved.add(one);
		}
		List<BlockPos> list = new ArrayList<>(parts);
		BlockState part = RUBlocks.SIGNAL_GANTRY.get().defaultBlockState();
		BlockPos controller = list.get(0);
		for (BlockPos pos : list)
			level.setBlock(pos, part, Block.UPDATE_ALL);
		if (level.getBlockEntity(controller) instanceof GantryBlockEntity be)
			be.makeController(shape, style, paid, list);
		for (BlockPos pos : list)
			if (!pos.equals(controller) && level.getBlockEntity(pos) instanceof GantryBlockEntity be)
				be.setController(controller);
		if (level.getBlockEntity(controller) instanceof GantryBlockEntity be)
			for (Moved one : moved)
				putOn(level, player, be, one);
		level.playSound(null, controller, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.8f);
		player.displayClientMessage(Component.translatable("railways_unlimited.signal_gantry.built")
			.withStyle(ChatFormatting.GREEN), true);
	}

	/** Takes down the whole gantry {@code pos} is a part of; what it was made of goes where {@code back} says. */
	public static void dismantle(Level level, BlockPos pos, Return backTo, @Nullable Player player) {
		if (dismantling || !(level.getBlockEntity(pos) instanceof GantryBlockEntity part))
			return;
		GantryBlockEntity controller = part.controller();
		List<BlockPos> parts = controller != null ? List.copyOf(controller.parts()) : List.of(pos);
		List<BlockPos> mounted = controller != null ? List.copyOf(controller.mounted()) : List.of();
		List<ItemStack> back = new ArrayList<>(controller != null
			? controller.paid().stream().map(ItemStack::copy).toList() : List.of());
		dismantling = true;
		try {
			// what stands on it comes down with it
			for (BlockPos at : mounted)
				takeDown(level, at, back, player, backTo);
			for (BlockPos at : parts)
				if (level.getBlockState(at).is(RUBlocks.SIGNAL_GANTRY.get()))
					level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		} finally {
			dismantling = false;
		}
		if (backTo == Return.NONE)
			return;
		for (ItemStack stack : back) {
			if (backTo == Return.INVENTORY && player != null)
				player.getInventory().placeItemBackInInventory(stack);
			else
				Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
		}
	}

	/** A light signal or speed sign standing on the gantry: its items join what is given back (not in creative). */
	private static void takeDown(Level level, BlockPos pos, List<ItemStack> back, @Nullable Player player,
								 Return backTo) {
		BlockState state = level.getBlockState(pos);
		if (!GantryMounts.isMounted(state))
			return;
		if (backTo != Return.NONE && level instanceof ServerLevel server) {
			back.addAll(Block.getDrops(state, server, pos, level.getBlockEntity(pos), player, ItemStack.EMPTY));
			if (level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)
				for (int i = sign.unmountAll(); i > 0; i--)
					back.add(new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get()));
		} else if (level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)
			sign.unmountAll();
		level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	/** Runs something that removes gantry parts without the gantry coming down. */
	static void quietly(Runnable action) {
		boolean was = dismantling;
		dismantling = true;
		try {
			action.run();
		} finally {
			dismantling = was;
		}
	}

	/** Whether a gantry is being taken down (or a part quietly removed) now. */
	static boolean busy() {
		return dismantling;
	}

	/** Whether the ground at a column comes up too close under the deck. */
	public static boolean groundTooHigh(GantryShape shape) {
		return shape.deckY() - Math.max(shape.groundA(), shape.groundB()) < MIN_COLUMN;
	}

	/** A speed sign or light signal taken out of a gantry's way: the items to put it back with, and its looks. */
	private record Moved(BlockPos from, ItemStack item, @Nullable CompoundTag looks, List<SignalHeads.Mounted> heads) {}

	/** Takes away the whole speed sign or light signal (its post too) that has a block at {@code pos}. */
	@Nullable
	private static Moved takeAway(Level level, BlockPos pos) {
		BlockPos base = pos;
		while (level.getBlockState(base).getBlock() instanceof SpeedSignPostBlock)
			base = base.below();
		BlockState state = level.getBlockState(base);
		Moved moved = null;
		if (level.getBlockEntity(base) instanceof SpeedSignBlockEntity sign && sign.edgePoint != null
			&& sign.edgePoint.getGlobalPosition() != null) {
			ItemStack item = new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get());
			SharedTrackPoint.pickWithItem(sign.edgePoint, item);
			CompoundTag looks = new CompoundTag();
			looks.put("SignRules", sign.getRules().write());
			looks.putBoolean("Lit", sign.isLit());
			if (sign.getColor() != null)
				looks.putString("Color", sign.getColor().getSerializedName());
			List<SignalHeads.Mounted> heads = List.copyOf(sign.getHeads());
			sign.unmountAll();
			moved = new Moved(base.immutable(), item, looks, heads);
		} else if (level.getBlockEntity(base) instanceof LightSignalBlockEntity head && head.getSignal() != null) {
			ItemStack item = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get());
			item.set(RUBlocks.LINKED_SIGNAL.get(), head.getSignal());
			moved = new Moved(base.immutable(), item, null, List.of());
		}
		if (moved == null) {
			// not linked to anything: dropped
			level.destroyBlock(pos, true);
			return null;
		}
		if (isSign(state))
			level.setBlock(base, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		return moved;
	}

	/** Stands a sign taken out of the way on the gantry over its track; dropped where it was if it cannot. */
	private static void putOn(Level level, ServerPlayer player, GantryBlockEntity gantry, Moved moved) {
		BlockPos at = GantryMounts.useOnGantry(level, player, gantry, moved.item().copy(), true);
		if (at == null)
			Block.popResource(level, moved.from(), moved.item());
		else if (moved.looks() != null && level.getBlockEntity(at) instanceof SpeedSignBlockEntity sign)
			sign.copyLooks(moved.looks());
		for (SignalHeads.Mounted mounted : moved.heads()) {
			ItemStack head = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get());
			head.set(RUBlocks.LINKED_SIGNAL.get(), mounted.signal());
			int before = level.getBlockEntity(at == null ? moved.from() : at) instanceof SpeedSignBlockEntity sign
				? sign.getHeads().size() : 0;
			BlockPos standing = at == null ? null : GantryMounts.useOnGantry(level, player, gantry, head.copy(),
				mounted.above());
			int after = at != null && level.getBlockEntity(at) instanceof SpeedSignBlockEntity sign
				? sign.getHeads().size() : 0;
			if (standing == null && after <= before)
				Block.popResource(level, moved.from(), head);
		}
	}

	static boolean isSign(BlockState state) {
		Block block = state.getBlock();
		return block instanceof SpeedSignBlock || block instanceof SpeedSignPostBlock || block instanceof LightSignalBlock;
	}

	private static void tell(Player player, String key) {
		player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
	}
}
