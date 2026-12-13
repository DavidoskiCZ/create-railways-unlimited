package com.davzelenec.railwaysunlimited.gametest;

import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.block.AngledTrackBlock;
import com.davzelenec.railwaysunlimited.placement.AngledTrackPlacement;
import com.davzelenec.railwaysunlimited.placement.ParallelTrack;
import com.davzelenec.railwaysunlimited.placement.PlacementPlan;
import com.davzelenec.railwaysunlimited.placement.TrackGeometry;
import com.davzelenec.railwaysunlimited.snap.SnapSettings;
import com.davzelenec.railwaysunlimited.snap.WorldSettings;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackShape;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Laying a track parallel to an existing one. */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ParallelTrackGameTests {
	private static final String TEMPLATE = "empty_32";
	/** Two standard tracks with the default gap: middles 4 blocks apart. */
	private static final double STANDARD_DISTANCE = 4;

	private ParallelTrackGameTests() {}

	/** Next to a run of Create's straight blocks: the same run, whole blocks away, on the aimed side. */
	@GameTest(template = TEMPLATE)
	public static void parallelToCreateBlocks(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		for (int x = 4; x <= 12; x++)
			helper.setBlock(new BlockPos(x, 1, 10), straight(TrackShape.XO));
		Player player = player(helper);
		BlockPos aimed = helper.absolutePos(new BlockPos(8, 1, 10));
		Vec3 aimRight = Vec3.atBottomCenterOf(aimed).add(0, 0.1, 0.3);

		PlacementPlan plan = ParallelTrack.plan(level, player, new ParallelTrack.Source(aimed, null), aimRight,
			track());
		helper.assertTrue(plan.valid, "parallel run should be valid: " + text(plan));
		helper.assertTrue(plan.requiredTracks == 9, "expected 9 blocks, got " + plan.requiredTracks);
		AngledTrackPlacement.execute(level, plan);
		for (int x = 4; x <= 12; x++)
			helper.assertBlockPresent(AllBlocks.TRACK.get(), new BlockPos(x, 1, 14));
		helper.assertBlockNotPresent(AllBlocks.TRACK.get(), new BlockPos(3, 1, 14));
		helper.assertBlockNotPresent(AllBlocks.TRACK.get(), new BlockPos(13, 1, 14));

		// aiming left of the middle lays it on the other side; laying it again finds it there
		Vec3 aimLeft = Vec3.atBottomCenterOf(aimed).add(0, 0.1, -0.3);
		PlacementPlan other = ParallelTrack.plan(level, player, new ParallelTrack.Source(aimed, null), aimLeft,
			track());
		helper.assertTrue(other.valid, "left side should be valid: " + text(other));
		helper.assertTrue(other.startPos.getZ() == aimed.getZ() - 4, "left copy should be 4 blocks to -z");
		PlacementPlan again = ParallelTrack.plan(level, player, new ParallelTrack.Source(aimed, null), aimRight,
			track());
		helper.assertTrue(!again.valid && again.neutralMessage, "the right copy is already there");
		helper.succeed();
	}

	/** The gap setting is between the edges: a larger gap moves the copy further. */
	@GameTest(template = TEMPLATE)
	public static void gapSettingMovesParallelTrack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		for (int z = 4; z <= 8; z++)
			helper.setBlock(new BlockPos(10, 1, z), straight(TrackShape.ZO));
		Player player = player(helper);
		WorldSettings settings = WorldSettings.get(level.getServer());
		settings.set(player.getUUID(), settings.get(player.getUUID()).withParallelGap(3.25));
		helper.assertTrue(SnapSettings.getParallelGap(player) == 3.25, "gap setting not stored");
		BlockPos aimed = helper.absolutePos(new BlockPos(10, 1, 6));
		// heading +z: right is -x
		PlacementPlan plan = ParallelTrack.plan(level, player, new ParallelTrack.Source(aimed, null),
			Vec3.atBottomCenterOf(aimed).add(-0.3, 0.1, 0), track());
		helper.assertTrue(plan.valid, "should be valid: " + text(plan));
		helper.assertTrue(plan.startPos.getX() == aimed.getX() - 6, "gap 3.25 should put the copy 6 blocks away, was "
			+ (aimed.getX() - plan.startPos.getX()));
		settings.set(player.getUUID(), settings.get(player.getUUID()).withParallelGap(99));
		helper.assertTrue(SnapSettings.getParallelGap(player) == 16, "the gap is capped at 16");
		helper.succeed();
	}

	/**
	 * Next to an angled line: the copy keeps the exact distance and heading, and copies laid one after another share
	 * their joint, so they form one track.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 100)
	public static void parallelAngledPiecesJoin(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		Player player = lookingAt(helper, 15);
		PlacementPlan starter = AngledTrackPlacement.planStarter(level, player,
			helper.absolutePos(new BlockPos(4, 1, 6)), track(), 15);
		AngledTrackPlacement.execute(level, starter);
		ItemStack from = new ItemStack(AllBlocks.TRACK.get());
		TrackBlockItem.select(level, starter.endPos, player.getLookAngle(), from);
		Vec3 end = AngledTrackBlock.getAnchorPoint(level, starter.endPos);
		PlacementPlan line = AngledTrackPlacement.planStraight(level, player,
			end.add(TrackGeometry.fromYaw(15).scale(12)), null, from);
		helper.assertTrue(line.valid, "line should be valid: " + text(line));
		AngledTrackPlacement.execute(level, line);

		BezierConnection first = starter.curves.getFirst();
		BezierConnection second = line.curves.getFirst();
		// heading 15 degrees: right is towards +z
		Vec3 right = new Vec3(-TrackGeometry.fromYaw(15).z, 0, TrackGeometry.fromYaw(15).x);
		PlacementPlan copyFirst = parallelTo(helper, player, first, right);
		PlacementPlan copySecond = parallelTo(helper, player, second, right);
		helper.assertTrue(copyFirst.valid && copySecond.valid, "both copies should be valid: " + text(copyFirst)
			+ " / " + text(copySecond));
		AngledTrackPlacement.execute(level, copyFirst);
		PlacementPlan joined = parallelTo(helper, player, second, right);
		helper.assertTrue(joined.valid, "second copy after the first: " + text(joined));
		helper.assertTrue(joined.anchorPoints.size() == 1, "the second copy should reuse the first copy's end "
			+ "anchor and add only one, added " + joined.anchorPoints.size());
		AngledTrackPlacement.execute(level, joined);

		BezierConnection a = copyFirst.curves.getFirst();
		BezierConnection b = joined.curves.getFirst();
		double distance = TrackGeometry.horizontal(a.starts.getFirst().subtract(first.starts.getFirst())).length();
		helper.assertTrue(Math.abs(distance - STANDARD_DISTANCE) < 1e-6, "distance should be exact, was " + distance);
		helper.assertTrue(TrackGeometry.isStraight(b), "copy of a straight should be straight");
		helper.assertTrue(TrackGeometry.horizontalDir(b.axes.getFirst()).dot(TrackGeometry.fromYaw(15)) > 0.99999,
			"copy should keep the heading");
		helper.runAfterDelay(5, () -> {
			TrackGraph start = graphAt(level, a.starts.getFirst());
			TrackGraph far = graphAt(level, b.starts.getSecond());
			helper.assertTrue(start != null && start == far, "the two copies must form one track");
			helper.assertTrue(AngledTrackBlock.connections(level, joined.startPos).size() == 2,
				"the shared joint should hold both copies");
			helper.succeed();
		});
	}

	/** Inside the tightest turn there is no room for a parallel one; outside there is. */
	@GameTest(template = TEMPLATE)
	public static void parallelInsideTightTurnRefused(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ground(helper);
		Player along = lookingAt(helper, 10);
		PlacementPlan starter = AngledTrackPlacement.planStarter(level, along,
			helper.absolutePos(new BlockPos(4, 1, 4)), track(), 5);
		AngledTrackPlacement.execute(level, starter);
		ItemStack from = new ItemStack(AllBlocks.TRACK.get());
		TrackBlockItem.select(level, starter.endPos, along.getLookAngle(), from);
		// the smallest turn from 10 to 100 degrees (towards +z)
		Player turning = lookingAt(helper, 100);
		PlacementPlan turn = AngledTrackPlacement.plan(level, turning, helper.absolutePos(new BlockPos(14, 1, 26)),
			null, from, false, 5);
		helper.assertTrue(turn.valid, "turn should be valid: " + text(turn) + " [" + turn.debug + "]");
		AngledTrackPlacement.execute(level, turn);
		BezierConnection curve = turn.curves.stream().filter(bc -> !TrackGeometry.isStraight(bc)).findFirst()
			.orElseThrow();

		Vec3 middle = curve.getPosition(0.5);
		Vec3 toInside = TrackGeometry.horizontalDir(curve.getPosition(0.5).subtract(
			curve.starts.getFirst().add(curve.starts.getSecond()).scale(0.5))).scale(-1);
		PlacementPlan inside = ParallelTrack.plan(level, turning, source(curve), middle.add(toInside.scale(0.4)),
			track());
		helper.assertTrue(!inside.valid, "inside the tightest turn must be refused");
		PlacementPlan outside = ParallelTrack.plan(level, turning, source(curve), middle.subtract(toInside.scale(0.4)),
			track());
		helper.assertTrue(outside.valid, "outside should be valid: " + text(outside) + " [" + outside.debug + "]");
		helper.succeed();
	}

	private static PlacementPlan parallelTo(GameTestHelper helper, Player player, BezierConnection bc, Vec3 side) {
		Vec3 aim = bc.getPosition(0.5).add(side.scale(0.3));
		return ParallelTrack.plan(helper.getLevel(), player, source(bc), aim, track());
	}

	private static ParallelTrack.Source source(BezierConnection bc) {
		return new ParallelTrack.Source(bc.bePositions.getFirst(), bc.bePositions.getSecond());
	}

	private static void ground(GameTestHelper helper) {
		for (int x = 0; x < 32; x++)
			for (int z = 0; z < 32; z++)
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
	}

	private static net.minecraft.world.level.block.state.BlockState straight(TrackShape shape) {
		return AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, shape);
	}

	private static ItemStack track() {
		return new ItemStack(AllBlocks.TRACK.get());
	}

	private static Player player(GameTestHelper helper) {
		return helper.makeMockPlayer(GameType.CREATIVE);
	}

	private static Player lookingAt(GameTestHelper helper, double yaw) {
		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.setYRot((float) (yaw - 90));
		player.setXRot(30);
		return player;
	}

	private static String text(PlacementPlan plan) {
		return plan.message == null ? "-" : plan.message.getString();
	}

	private static TrackGraph graphAt(ServerLevel level, Vec3 point) {
		List<TrackGraph> graphs = Create.RAILWAYS.getGraphs(level, new TrackNodeLocation(point).in(level));
		return graphs.isEmpty() ? null : graphs.getFirst();
	}
}
