package com.davzelenec.railwaysunlimited.gametest;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SharedTrackPoint;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.content.trains.signal.SignalBlockEntity.SignalState;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Light signals: linking to a Create signal, their lamps, posts, and mounting them on speed signs. */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LightSignalGameTests {
	private static final String TEMPLATE = "empty_32";

	private LightSignalGameTests() {}

	/** The lamp for each state of the signal: an invalid one blinks red, none is dark. */
	@GameTest(template = TEMPLATE)
	public static void lampForEachState(GameTestHelper helper) {
		check(helper, SignalHeads.litLamp(SignalState.RED, 0) == SignalHeads.RED, "red");
		check(helper, SignalHeads.litLamp(SignalState.YELLOW, 0) == SignalHeads.YELLOW, "yellow");
		check(helper, SignalHeads.litLamp(SignalState.GREEN, 0) == SignalHeads.GREEN, "green");
		check(helper, SignalHeads.litLamp(null, 0) == SignalHeads.NONE, "dark without a signal");
		boolean red = false, dark = false;
		for (long time = 0; time < 40; time++) {
			int lamp = SignalHeads.litLamp(SignalState.INVALID, time);
			red |= lamp == SignalHeads.RED;
			dark |= lamp == SignalHeads.NONE;
			check(helper, lamp == SignalHeads.RED || lamp == SignalHeads.NONE, "invalid is red or dark");
		}
		check(helper, red && dark, "invalid blinks red");
		helper.succeed();
	}

	/** Right-click a signal to link, click its top again to put the head on it, linked; too far stays dark. */
	@GameTest(template = TEMPLATE)
	public static void linkAndPlaceOnTheSignal(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos signal = helper.absolutePos(new BlockPos(4, 1, 4));
		level.setBlock(signal.below(), Blocks.STONE.defaultBlockState(), 3);
		level.setBlock(signal, AllBlocks.TRACK_SIGNAL.getDefaultState(), 3);
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get(), 2));

		use(player, signal, Direction.NORTH);
		check(helper, signal.equals(player.getMainHandItem().get(RUBlocks.LINKED_SIGNAL.get())), "linked");
		use(player, signal, Direction.UP);
		BlockPos head = signal.above();
		check(helper, level.getBlockState(head).is(RUBlocks.LIGHT_SIGNAL.get()), "placed on the signal");
		check(helper, level.getBlockEntity(head) instanceof LightSignalBlockEntity be && signal.equals(be.getSignal()),
			"the placed head shows that signal");
		check(helper, level.getBlockState(head).getValue(SpeedSignBlock.HEIGHT) == 1
			&& !level.getBlockState(head).getValue(SpeedSignBlock.WALL), "on a post 1 block tall");

		player.setShiftKeyDown(true);
		use(player, signal.offset(2, -1, 0), Direction.UP);
		player.setShiftKeyDown(false);
		check(helper, !player.getMainHandItem().has(RUBlocks.LINKED_SIGNAL.get()), "sneak-clicking elsewhere forgets it");

		check(helper, SignalHeads.inRange(signal, signal.offset(20, 0, 20)), "20 + 20 blocks away is within 32");
		check(helper, !SignalHeads.inRange(signal, signal.offset(30, 0, 20)), "30 + 20 blocks away is too far");
		helper.succeed();
	}

	/** A light signal stands on a post like a speed sign; breaking the post takes it. Saved with its signal. */
	@GameTest(template = TEMPLATE)
	public static void postAndSaving(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
		level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
		level.setBlock(pos, RUBlocks.LIGHT_SIGNAL.get().defaultBlockState(), 3);
		check(helper, SpeedSignBlock.setHeight(level, pos, 4), "4 tall");
		check(helper, level.getBlockState(pos.above(3)).getValue(SpeedSignPostBlock.TOP), "post up to the top");
		check(helper, SpeedSignPostBlock.signBelow(level, pos.above(2)) != null, "the post belongs to the light signal");

		if (!(level.getBlockEntity(pos) instanceof LightSignalBlockEntity head)) {
			helper.fail("no block entity");
			return;
		}
		BlockPos signal = pos.offset(3, 0, -5);
		head.setSignal(signal);
		head.setYaw(37);
		CompoundTag saved = head.saveWithoutMetadata(level.registryAccess());
		LightSignalBlockEntity loaded = new LightSignalBlockEntity(pos, level.getBlockState(pos));
		loaded.loadWithComponents(saved, level.registryAccess());
		check(helper, signal.equals(loaded.getSignal()), "the signal after loading");
		check(helper, Math.abs(loaded.headYaw() - 37) < 0.01, "the yaw after loading");

		level.destroyBlock(pos.above(2), false);
		check(helper, level.getBlockState(pos).isAir(), "breaking the post breaks the light signal");
		check(helper, level.getBlockState(pos.above(3)).isAir(), "and the post above");
		helper.succeed();
	}

	/**
	 * A head mounted above and one below a speed sign's boards; a third does not fit. Saved with the sign; sneaking
	 * with an empty hand takes them off, and breaking the sign drops them.
	 */
	@GameTest(template = TEMPLATE)
	public static void mountOnSpeedSign(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos signal = helper.absolutePos(new BlockPos(8, 1, 4));
		level.setBlock(signal.below(), Blocks.STONE.defaultBlockState(), 3);
		level.setBlock(signal, AllBlocks.TRACK_SIGNAL.getDefaultState(), 3);
		BlockPos signPos = helper.absolutePos(new BlockPos(4, 1, 4));
		level.setBlock(signPos.below(), Blocks.STONE.defaultBlockState(), 3);
		level.setBlock(signPos, RUBlocks.SPEED_SIGN.get().defaultBlockState(), 3);
		check(helper, SpeedSignBlock.setHeight(level, signPos, 3), "3 tall");
		if (!(level.getBlockEntity(signPos) instanceof SpeedSignBlockEntity sign)) {
			helper.fail("no sign");
			return;
		}
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		ItemStack item = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get(), 3);
		player.setItemInHand(InteractionHand.MAIN_HAND, item);

		use(player, signPos.above(), Direction.NORTH);
		check(helper, sign.getHeads().isEmpty(), "not linked yet: nothing mounted");
		use(player, signal, Direction.NORTH);
		use(player, signPos.above(), Direction.NORTH);
		check(helper, sign.getHeads().size() == 1 && !sign.getHeads().getFirst().above(), "below, clicking the post");
		check(helper, player.getMainHandItem().getCount() == 2, "one used up");
		use(player, signPos.above(2), Direction.UP);
		check(helper, sign.getHeads().size() == 2 && sign.getHeads().get(1).above(), "above, clicking the top");
		use(player, signPos.above(), Direction.NORTH);
		check(helper, sign.getHeads().size() == 2 && player.getMainHandItem().getCount() == 1, "no third one");
		check(helper, signal.equals(sign.getHeads().getFirst().signal()), "linked to the signal");

		CompoundTag saved = sign.saveWithoutMetadata(level.registryAccess());
		SpeedSignBlockEntity loaded = new SpeedSignBlockEntity(signPos, level.getBlockState(signPos));
		loaded.loadWithComponents(saved, level.registryAccess());
		check(helper, loaded.getHeads().equals(sign.getHeads()), "the heads after loading");

		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.setShiftKeyDown(true);
		level.getBlockState(signPos.above()).useWithoutItem(level, player,
			new BlockHitResult(Vec3.atCenterOf(signPos.above()), Direction.NORTH, signPos.above(), false));
		player.setShiftKeyDown(false);
		check(helper, sign.getHeads().isEmpty(), "sneaking takes them off");
		check(helper, lightSignalsDropped(level, signPos) == 2, "both dropped");

		sign.mount(new SignalHeads.Mounted(signal, true));
		level.getEntitiesOfClass(ItemEntity.class, new AABB(signPos).inflate(4)).forEach(ItemEntity::discard);
		level.destroyBlock(signPos, true);
		check(helper, lightSignalsDropped(level, signPos) == 1, "breaking the sign drops its head");
		helper.succeed();
	}

	/** A speed sign or light signal placed under one hanging on a block hangs under it, the same way round. */
	@GameTest(template = TEMPLATE)
	public static void hangUnderEachOther(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos wall = helper.absolutePos(new BlockPos(4, 4, 5));
		level.setBlock(wall, Blocks.STONE.defaultBlockState(), 3);
		BlockPos head = wall.north();
		level.setBlock(head, RUBlocks.LIGHT_SIGNAL.get().defaultBlockState().setValue(SpeedSignBlock.WALL, true)
			.setValue(SpeedSignBlock.FACING, Direction.NORTH), 3);
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get()));
		use(player, head, Direction.DOWN);
		var below = level.getBlockState(head.below());
		check(helper, below.getBlock() instanceof LightSignalBlock && below.getValue(SpeedSignBlock.WALL)
			&& below.getValue(SpeedSignBlock.FACING) == Direction.NORTH, "hangs under the other one: " + below);
		helper.succeed();
	}

	/**
	 * A speed sign clicked on a light signal's post takes its place there (the post stays), with the light signal
	 * as a head above its boards, for the point of the light signal's Create signal; a speed sign item clicked on a
	 * Create signal picks that signal's point.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 100)
	public static void signOnLightSignalSharesItsPoint(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		trackAndSignal(helper);
		BlockPos signal = helper.absolutePos(new BlockPos(12, 1, 8));
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		helper.runAfterDelay(3, () -> {
			ItemStack item = new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get());
			player.setItemInHand(InteractionHand.MAIN_HAND, item);
			use(player, signal, Direction.NORTH);
			check(helper, helper.absolutePos(new BlockPos(12, 1, 10))
				.equals(player.getMainHandItem().get(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS)),
				"clicking the Create signal picks its track");

			BlockPos head = helper.absolutePos(new BlockPos(16, 1, 8));
			level.setBlock(head, RUBlocks.LIGHT_SIGNAL.get().defaultBlockState(), 3);
			check(helper, SpeedSignBlock.setHeight(level, head, 3), "3 tall");
			if (level.getBlockEntity(head) instanceof LightSignalBlockEntity be)
				be.setSignal(signal);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get()));
			use(player, head.above(), Direction.NORTH);
			check(helper, level.getBlockState(head).getBlock() instanceof SpeedSignBlock
				&& level.getBlockState(head).getValue(SpeedSignBlock.HEIGHT) == 3, "a sign 3 tall in its place");
			check(helper, level.getBlockState(head.above(2)).getBlock() instanceof SpeedSignPostBlock,
				"the post stays");
			if (!(level.getBlockEntity(head) instanceof SpeedSignBlockEntity sign)) {
				helper.fail("no sign");
				return;
			}
			check(helper, sign.getHeads().size() == 1 && sign.getHeads().getFirst().above()
				&& signal.equals(sign.getHeads().getFirst().signal()), "the head above the boards: " + sign.getHeads());
			check(helper, samePoint(level, sign, signal), "the sign is for the signal's point");
			helper.runAfterDelay(3, () -> {
				check(helper, sign.edgePoint.getEdgePoint() != null, "the sign's point is on the track graph");
				check(helper, level.getBlockEntity(signal) instanceof SignalBlockEntity be
					&& be.edgePoint.getEdgePoint() != null, "and the signal's too");
				helper.succeed();
			});
		});
	}

	/** A light signal mounted on a speed sign moves the sign to its Create signal's point. */
	@GameTest(template = TEMPLATE, timeoutTicks = 100)
	public static void mountingMovesTheSignToTheSignal(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		trackAndSignal(helper);
		BlockPos signal = helper.absolutePos(new BlockPos(12, 1, 8));
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		BlockPos signPos = helper.absolutePos(new BlockPos(6, 1, 8));
		placeOnTrack(player, RUBlocks.SPEED_SIGN_ITEM.get().getDefaultInstance(),
			helper.absolutePos(new BlockPos(6, 1, 10)), signPos);
		helper.runAfterDelay(3, () -> {
			if (!(level.getBlockEntity(signPos) instanceof SpeedSignBlockEntity sign)) {
				helper.fail("no sign");
				return;
			}
			check(helper, !samePoint(level, sign, signal), "elsewhere at first");
			ItemStack item = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get());
			item.set(RUBlocks.LINKED_SIGNAL.get(), signal);
			player.setItemInHand(InteractionHand.MAIN_HAND, item);
			use(player, signPos, Direction.NORTH);
			check(helper, sign.getHeads().size() == 1, "mounted");
			check(helper, samePoint(level, sign, signal), "the sign moved to the signal's point");
			helper.runAfterDelay(3, () -> {
				check(helper, sign.edgePoint.getEdgePoint() != null, "its new point is on the track graph");
				helper.succeed();
			});
		});
	}

	/** Straight track along x at z 10 on stone, and a Create signal at (12, 1, 8) for it. */
	private static void trackAndSignal(GameTestHelper helper) {
		for (int x = 0; x < 32; x++)
			for (int z = 0; z < 32; z++)
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
		for (int x = 2; x <= 24; x++)
			helper.setBlock(new BlockPos(x, 1, 10), AllBlocks.TRACK.getDefaultState()
				.setValue(TrackBlock.SHAPE, TrackShape.XO));
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		helper.runAfterDelay(1, () -> placeOnTrack(player, AllBlocks.TRACK_SIGNAL.asStack(),
			helper.absolutePos(new BlockPos(12, 1, 10)), helper.absolutePos(new BlockPos(12, 1, 8))));
	}

	/** Puts a track-linked block at {@code at} (on the ground), linked to {@code track} for the +x way. */
	private static void placeOnTrack(Player player, ItemStack stack, BlockPos track, BlockPos at) {
		stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS, track);
		stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_DIRECTION, true);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		BlockPos ground = at.below();
		stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
	}

	private static boolean samePoint(ServerLevel level, SpeedSignBlockEntity sign, BlockPos signal) {
		return level.getBlockEntity(signal) instanceof SignalBlockEntity be
			&& SharedTrackPoint.samePoint(sign.edgePoint, be.edgePoint);
	}

	private static void use(Player player, BlockPos pos, Direction face) {
		Vec3 hit = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
		ItemStack stack = player.getMainHandItem();
		stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false)));
	}

	private static int lightSignalsDropped(ServerLevel level, BlockPos near) {
		return level.getEntitiesOfClass(ItemEntity.class, new AABB(near).inflate(4)).stream()
			.filter(item -> item.getItem().is(RUBlocks.LIGHT_SIGNAL_ITEM.get()))
			.mapToInt(item -> item.getItem().getCount()).sum();
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition)
			helper.fail(message);
	}
}
