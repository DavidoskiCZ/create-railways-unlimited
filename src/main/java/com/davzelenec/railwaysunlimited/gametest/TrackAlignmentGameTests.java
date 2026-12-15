package com.davzelenec.railwaysunlimited.gametest;

import java.util.Optional;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.block.AngledTrackBlock;
import com.davzelenec.railwaysunlimited.network.AlignTrackTargetPayload;
import com.davzelenec.railwaysunlimited.placement.AngledTrackPlacement;
import com.davzelenec.railwaysunlimited.placement.ParallelTrack;
import com.davzelenec.railwaysunlimited.placement.PlacementPlan;
import com.davzelenec.railwaysunlimited.placement.TrackGeometry;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.davzelenec.railwaysunlimited.track.TrackAlignment;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackShape;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Lining up speed signs and signals across tracks side by side (the align key). */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TrackAlignmentGameTests {
	private static final String TEMPLATE = "empty_32";

	private TrackAlignmentGameTests() {}

	/**
	 * Two Create straight tracks 4 blocks apart: a sign lined up with the one on the other track goes level with it,
	 * on the block across, and is put up as far from its track on a post as tall.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 100)
	public static void signLinesUpOnStraightTrack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		for (int x = 4; x <= 20; x++) {
			helper.setBlock(new BlockPos(x, 1, 10), straight());
			helper.setBlock(new BlockPos(x, 1, 14), straight());
		}
		Player player = player(helper, new BlockPos(10, 1, 12));
		helper.runAfterDelay(2, () -> {
			// the model: a sign for trains going +x on the track at z 10, on a post 3 tall beside it at z 8
			putSign(helper, player, helper.absolutePos(new BlockPos(12, 1, 10)), null, true,
				helper.absolutePos(new BlockPos(12, 1, 8)));
			helper.runAfterDelay(3, () -> {
				BlockPos model = helper.absolutePos(new BlockPos(12, 1, 8));
				helper.assertTrue(SpeedSignBlock.setHeight(level, model, 3), "the model's post should grow");
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get()));
				BlockPos clicked = helper.absolutePos(new BlockPos(9, 1, 14));
				AlignTrackTargetPayload.align(player, new AlignTrackTargetPayload(clicked, Optional.empty(),
					Vec3.atBottomCenterOf(clicked), new Vec3(1, -0.3, 0).normalize()));
				BlockPos placed = model.offset(0, 0, 4);
				helper.runAfterDelay(3, () -> {
					helper.assertTrue(level.getBlockState(placed).getBlock() instanceof SpeedSignBlock,
						"the lined up sign should stand at " + placed);
					helper.assertTrue(level.getBlockState(placed).getValue(SpeedSignBlock.HEIGHT) == 3,
						"its post should be as tall as the model's");
					assertLevel(helper, level, model, placed);
					CustomData copied = level.getBlockEntity(placed).components().get(DataComponents.CUSTOM_DATA);
					helper.assertTrue(copied == null || !copied.contains(AlignedTarget.KEY),
						"the lined up point should not be kept a second time as the item's custom data");
					helper.succeed();
				});
			});
		});
	}

	/**
	 * Two parallel tracks at 15 degrees: the lined up sign's point is level with the model's although no curve step
	 * of its track is.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 120)
	public static void signLinesUpOnAngledTrack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		Player player = player(helper, new BlockPos(12, 1, 14));
		player.setYRot(15 - 90);
		player.setXRot(30);
		PlacementPlan starter = AngledTrackPlacement.planStarter(level, player,
			helper.absolutePos(new BlockPos(3, 1, 6)), new ItemStack(AllBlocks.TRACK.get()), 15);
		AngledTrackPlacement.execute(level, starter);
		ItemStack from = new ItemStack(AllBlocks.TRACK.get());
		TrackBlockItem.select(level, starter.endPos, player.getLookAngle(), from);
		Vec3 end = AngledTrackBlock.getAnchorPoint(level, starter.endPos);
		PlacementPlan line = AngledTrackPlacement.planStraight(level, player,
			end.add(TrackGeometry.fromYaw(15).scale(16)), null, from);
		helper.assertTrue(line.valid, "line should be valid");
		AngledTrackPlacement.execute(level, line);
		BezierConnection model = line.curves.getFirst();
		Vec3 right = new Vec3(-TrackGeometry.fromYaw(15).z, 0, TrackGeometry.fromYaw(15).x);
		PlacementPlan copy = ParallelTrack.plan(level, player,
			new ParallelTrack.Source(model.bePositions.getFirst(), model.bePositions.getSecond()),
			model.getPosition(0.5).add(right.scale(0.3)), new ItemStack(AllBlocks.TRACK.get()));
		helper.assertTrue(copy.valid, "the parallel copy should be valid");
		AngledTrackPlacement.execute(level, copy);
		BezierConnection other = copy.curves.getFirst();

		helper.runAfterDelay(3, () -> {
			// the model sign on the first track, 9 steps (4.5 blocks) along, on the side away from the copy
			Vec3 at = model.getPosition(0.35);
			BlockPos post = BlockPos.containing(at.subtract(right.scale(2.5)));
			putSign(helper, player, model.bePositions.getFirst(),
				new BezierTrackPointLocation(model.bePositions.getSecond(), 9), true, post);
			helper.runAfterDelay(3, () -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get()));
				Vec3 aim = other.getPosition(0.3);
				AlignTrackTargetPayload.align(player, new AlignTrackTargetPayload(other.bePositions.getFirst(),
					Optional.of(other.bePositions.getSecond()), aim, TrackGeometry.fromYaw(15)));
				Vec3 aligned = AlignedTarget.ofItem(player.getMainHandItem());
				helper.runAfterDelay(3, () -> {
					BlockPos placed = findSign(level, post.offset(-6, 0, -6), post.offset(6, 0, 6), post);
					helper.assertTrue(placed != null, "the lined up sign should be put up near the copy (aligned "
						+ aligned + ")");
					assertLevel(helper, level, post, placed);
					helper.succeed();
				});
			});
		});
	}

	/** Without a sign or signal on a track alongside nothing is picked. */
	@GameTest(template = TEMPLATE, timeoutTicks = 40)
	public static void nothingToLineUpWith(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		for (int x = 4; x <= 20; x++) {
			helper.setBlock(new BlockPos(x, 1, 10), straight());
			helper.setBlock(new BlockPos(x, 1, 14), straight());
		}
		helper.runAfterDelay(2, () -> {
			BlockPos clicked = helper.absolutePos(new BlockPos(9, 1, 14));
			helper.assertTrue(TrackAlignment.find(level, clicked, null, Vec3.atBottomCenterOf(clicked),
				new Vec3(1, 0, 0)) == null, "nothing should be found");
			helper.succeed();
		});
	}

	/** The two signs' points are on one line across the tracks. */
	private static void assertLevel(GameTestHelper helper, ServerLevel level, BlockPos modelSign, BlockPos newSign) {
		TrackAlignment.Reference a = pointOf(level, modelSign);
		TrackAlignment.Reference b = pointOf(level, newSign);
		helper.assertTrue(a != null && b != null, "both signs should be on the track graph");
		Vec3 way = new Vec3(a.way().x, 0, a.way().z).normalize();
		Vec3 offset = b.at().subtract(a.at());
		double along = offset.x * way.x + offset.z * way.z;
		helper.assertTrue(Math.abs(along) < 0.02, "the points should be level, " + along + " apart along the track");
	}

	private static TrackAlignment.Reference pointOf(ServerLevel level, BlockPos sign) {
		if (!(level.getBlockEntity(sign) instanceof SpeedSignBlockEntity be) || be.edgePoint.getEdgePoint() == null)
			return null;
		SpeedSignPoint point = be.edgePoint.getEdgePoint();
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values())
			if (graph.getPoint(SpeedSignPoint.TYPE, point.getId()) != null)
				return TrackAlignment.locate(graph, point);
		return null;
	}

	private static BlockPos findSign(ServerLevel level, BlockPos from, BlockPos to, BlockPos except) {
		for (BlockPos pos : BlockPos.betweenClosed(from, to))
			if (!pos.equals(except) && level.getBlockState(pos).getBlock() instanceof SpeedSignBlock)
				return pos.immutable();
		return null;
	}

	/** As a player does: picks the track with the item, then puts the sign on a post at {@code post}. */
	private static void putSign(GameTestHelper helper, Player player, BlockPos track,
								BezierTrackPointLocation bezier, boolean front, BlockPos post) {
		ItemStack stack = new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get());
		stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS, track);
		stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_DIRECTION, front);
		if (bezier != null)
			stack.set(AllDataComponents.TRACK_TARGETING_ITEM_BEZIER, bezier);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		BlockPos ground = post.below();
		stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
		helper.assertTrue(helper.getLevel().getBlockState(post).getBlock() instanceof SpeedSignBlock,
			"the model sign should stand at " + post);
	}

	private static Player player(GameTestHelper helper, BlockPos at) {
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(at));
		player.moveTo(pos.x, pos.y, pos.z);
		return player;
	}

	private static void ground(GameTestHelper helper) {
		for (int x = 0; x < 32; x++)
			for (int z = 0; z < 32; z++)
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
	}

	private static net.minecraft.world.level.block.state.BlockState straight() {
		return AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO);
	}
}
