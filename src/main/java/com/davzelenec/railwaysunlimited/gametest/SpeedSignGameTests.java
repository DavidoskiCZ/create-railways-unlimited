package com.davzelenec.railwaysunlimited.gametest;

import java.util.List;
import java.util.UUID;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.LitSpeedSigns;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.TrainSpeedLimits;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Speed signs: what they say, and the limit trains are under as they pass them. */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpeedSignGameTests {
	private static final String TEMPLATE = "empty_32";
	private static final int NONE = TrainSpeedLimits.NONE;

	private SpeedSignGameTests() {}

	/** A lower limit holds once the front reaches its sign; a higher one and "cancel" only once the rear passes. */
	@GameTest(template = TEMPLATE)
	public static void limitsStartAtFrontEndAtRear(GameTestHelper helper) {
		TrainSpeedLimits limits = TrainSpeedLimits.fresh();
		UUID train = UUID.randomUUID();
		UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
		check(helper, limits.limit(train) == NONE, "no limit at first");

		limits.frontPassed(train, a, 80);
		check(helper, limits.limit(train) == 80, "80 at the front of the first sign");
		limits.rearPassed(train, a, 80);
		check(helper, limits.limit(train) == 80, "80 after the whole train passed it");

		limits.frontPassed(train, b, 40);
		check(helper, limits.limit(train) == 40, "a lower limit holds at once");
		limits.rearPassed(train, b, 40);

		limits.frontPassed(train, c, 100);
		check(helper, limits.limit(train) == 40, "a higher limit waits for the rear");
		limits.rearPassed(train, c, 100);
		check(helper, limits.limit(train) == 100, "the higher limit once the rear passed");

		limits.frontPassed(train, a, NONE);
		check(helper, limits.limit(train) == 100, "cancel waits for the rear");
		limits.rearPassed(train, a, NONE);
		check(helper, limits.limit(train) == NONE, "no limit once the rear passed the cancel sign");
		helper.succeed();
	}

	/** Stopping at a station ends all limits, also of signs the rear has not passed yet. */
	@GameTest(template = TEMPLATE)
	public static void stationEndsLimits(GameTestHelper helper) {
		TrainSpeedLimits limits = TrainSpeedLimits.fresh();
		UUID train = UUID.randomUUID();
		UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
		limits.frontPassed(train, a, 60);
		limits.rearPassed(train, a, 60);
		limits.frontPassed(train, b, 40);
		check(helper, limits.limit(train) == 40, "40 before the station");
		limits.stationReached(train);
		check(helper, limits.limit(train) == NONE, "no limit after stopping at the station");
		limits.rearPassed(train, b, 40);
		check(helper, limits.limit(train) == NONE, "the rear passing a sign from before the stop changes nothing");
		limits.frontPassed(train, c, 80);
		check(helper, limits.limit(train) == 80, "the next sign holds again");
		limits.stationReached(UUID.randomUUID());
		helper.succeed();
	}

	/** A short train passing several signs while its rear is still before them: the lowest of them all holds. */
	@GameTest(template = TEMPLATE)
	public static void severalSignsUnderOneTrain(GameTestHelper helper) {
		TrainSpeedLimits limits = TrainSpeedLimits.fresh();
		UUID train = UUID.randomUUID();
		UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
		limits.frontPassed(train, a, 60);
		limits.frontPassed(train, b, 30);
		limits.frontPassed(train, c, NONE);
		check(helper, limits.limit(train) == 30, "lowest of the stretches the train is in");
		limits.rearPassed(train, a, 60);
		check(helper, limits.limit(train) == 30, "still in the 30 stretch");
		limits.rearPassed(train, b, 30);
		check(helper, limits.limit(train) == 30, "rear in the 30 stretch");
		limits.rearPassed(train, c, NONE);
		check(helper, limits.limit(train) == NONE, "all passed");

		// the rear skipping a sign (missed pass): everything before the sign it passes is behind the train too
		limits.frontPassed(train, a, 50);
		limits.frontPassed(train, b, 70);
		limits.rearPassed(train, b, 70);
		check(helper, limits.limit(train) == 70, "the missed sign was dropped");
		helper.succeed();
	}

	/** A train put down past a sign: its rear passing tells it what the sign says now. */
	@GameTest(template = TEMPLATE)
	public static void rearOnlyUsesWhatTheSignSaysNow(GameTestHelper helper) {
		TrainSpeedLimits limits = TrainSpeedLimits.fresh();
		UUID train = UUID.randomUUID();
		limits.rearPassed(train, UUID.randomUUID(), 50);
		check(helper, limits.limit(train) == 50, "50 from the sign the rear passed");
		check(helper, limits.limit(UUID.randomUUID()) == NONE, "other trains are not limited");
		helper.succeed();
	}

	/** Limits survive saving the world; damaged speeds are made sane. */
	@GameTest(template = TEMPLATE)
	public static void limitsAreSaved(GameTestHelper helper) {
		TrainSpeedLimits limits = TrainSpeedLimits.fresh();
		UUID train = UUID.randomUUID();
		limits.frontPassed(train, UUID.randomUUID(), 60);
		limits.frontPassed(train, UUID.randomUUID(), 120);
		CompoundTag tag = limits.save(new CompoundTag(), helper.getLevel().registryAccess());
		TrainSpeedLimits loaded = TrainSpeedLimits.load(tag, helper.getLevel().registryAccess());
		check(helper, loaded.limit(train) == 60, "60 after loading, got " + loaded.limit(train));

		CompoundTag bad = tag.copy();
		bad.getList("Trains", 10).getCompound(0).putInt("Rear", 12345);
		check(helper, TrainSpeedLimits.load(bad, helper.getLevel().registryAccess()).limit(train) == 60,
			"a damaged speed is clamped and the lowest still holds");
		helper.succeed();
	}

	/** A sign saying nothing changes no limit, also when its rules apply once the rear passes it. */
	@GameTest(template = TEMPLATE)
	public static void silentSignChangesNothing(GameTestHelper helper) {
		TrainSpeedLimits limits = TrainSpeedLimits.fresh();
		UUID train = UUID.randomUUID();
		UUID a = UUID.randomUUID(), quiet = UUID.randomUUID();
		limits.frontPassed(train, a, 60);
		limits.rearPassed(train, a, 60);
		limits.frontPassed(train, quiet, TrainSpeedLimits.SILENT);
		check(helper, limits.limit(train) == 60, "still 60 past a silent sign");
		// it started raining meanwhile: what the sign said at the front still holds
		limits.rearPassed(train, quiet, 30);
		check(helper, limits.limit(train) == 60, "the rear does not read the sign again");
		limits.rearPassed(train, UUID.randomUUID(), TrainSpeedLimits.SILENT);
		check(helper, limits.limit(train) == 60, "an unknown silent sign changes nothing");
		helper.succeed();
	}

	/** The first rule that applies wins; when none does, the sign says nothing. */
	@GameTest(template = TEMPLATE)
	public static void rulesFollowTheWeather(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		SignRules rules = new SignRules(List.of(
			new SignRules.Rule(SignRules.Condition.THUNDER, SignRules.Action.limit(30)),
			new SignRules.Rule(SignRules.Condition.RAIN, SignRules.Action.limit(50))));
		// "always" first: a condition that holds still beats it
		SignRules withDefault = new SignRules(List.of(
			new SignRules.Rule(SignRules.Condition.ALWAYS, SignRules.Action.limit(80)),
			new SignRules.Rule(SignRules.Condition.RAIN, SignRules.Action.limit(50))));
		boolean wasRaining = level.isRaining(), wasThundering = level.isThundering();
		try {
			level.setWeatherParameters(6000, 0, false, false);
			level.setRainLevel(0);
			level.setThunderLevel(0);
			check(helper, rules.evaluate(level, null) == null, "clear: nothing");
			check(helper, withDefault.evaluate(level, null).speed() == 80, "clear: the rule for always");
			level.setWeatherParameters(0, 6000, true, false);
			level.setRainLevel(1);
			check(helper, rules.evaluate(level, null).speed() == 50, "rain");
			check(helper, withDefault.evaluate(level, null).speed() == 50, "rain beats always above it");
			level.setWeatherParameters(0, 6000, true, true);
			level.setThunderLevel(1);
			check(helper, rules.evaluate(level, null).speed() == 30, "thunder wins, it is higher up");
		} finally {
			level.setWeatherParameters(wasRaining ? 0 : 6000, wasRaining ? 6000 : 0, wasRaining, wasThundering);
			level.setRainLevel(wasRaining ? 1 : 0);
			level.setThunderLevel(wasThundering ? 1 : 0);
		}
		helper.succeed();
	}

	/** Conditions about the train: none of them hold for an unknown train. */
	@GameTest(template = TEMPLATE)
	public static void rulesForKindsOfTrains(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		SignRules rules = new SignRules(List.of(
			new SignRules.Rule(SignRules.Condition.DIVERGING, SignRules.Action.limit(40)),
			new SignRules.Rule(SignRules.Condition.FREIGHT, SignRules.Action.limit(60)),
			new SignRules.Rule(SignRules.Condition.PASSENGER, SignRules.Action.limit(100))));
		check(helper, rules.evaluate(level, null) == null, "unknown train");
		check(helper, rules.evaluate(level, new SignRules.TrainContext(true, false)).speed() == 100, "passenger");
		check(helper, rules.evaluate(level, new SignRules.TrainContext(false, false)).speed() == 60, "freight");
		check(helper, rules.evaluate(level, new SignRules.TrainContext(true, true)).speed() == 40, "to the branch");

		SignRules night = new SignRules(List.of(new SignRules.Rule(SignRules.Condition.NIGHT,
			SignRules.Action.limit(20))));
		long time = level.getDayTime();
		try {
			level.setDayTime(18000);
			check(helper, night.evaluate(level, null) != null, "midnight is night");
			level.setDayTime(24000 + 6000);
			check(helper, night.evaluate(level, null) == null, "noon of the next day is not");
		} finally {
			level.setDayTime(time);
		}
		helper.succeed();
	}

	/** Speeds are kept in steps of 10 km/h within the range, and the rules survive saving. */
	@GameTest(template = TEMPLATE)
	public static void rulesAreSavedAndClamped(GameTestHelper helper) {
		check(helper, SignRules.Action.limit(45).speed() == 45, "any whole km/h");
		check(helper, SignRules.Action.limit(3).speed() == SignRules.MIN_SPEED, "at least the minimum");
		check(helper, SignRules.Action.limit(9999).speed() == SignRules.MAX_SPEED, "at most the maximum");
		SignRules rules = new SignRules(List.of(
			new SignRules.Rule(SignRules.Condition.RAIN, SignRules.Action.CANCEL),
			new SignRules.Rule(SignRules.Condition.ALWAYS, SignRules.Action.limit(120))));
		check(helper, SignRules.read(rules.write()).equals(rules), "saved and loaded the same");
		CompoundTag bad = rules.write();
		bad.getList("Rules", 10).getCompound(0).putString("When", "FOG_FROM_THE_FUTURE");
		check(helper, SignRules.read(bad).rules().size() == 1, "unknown conditions are left out");
		check(helper, SignRules.read(new CompoundTag()).equals(SignRules.DEFAULT), "no data: cancel all limits");
		check(helper, SignRules.read(new SignRules(List.of()).write()).rules().isEmpty(), "no rules stay none");
		helper.succeed();
	}

	/** A lit sign shows the limit for the train, dashes for no limit, and blinks while the train is too fast. */
	@GameTest(template = TEMPLATE)
	public static void litSignShowsTheLimitForTheTrain(GameTestHelper helper) {
		double slow = SignRules.blocksPerTick(39), fast = SignRules.blocksPerTick(50);
		LitSpeedSigns.Shown shown = LitSpeedSigns.shown(SignRules.Action.limit(40), slow);
		check(helper, shown.value() == 40 && !shown.blinking(), "40 for a train slow enough: " + shown);
		shown = LitSpeedSigns.shown(SignRules.Action.limit(40), -fast);
		check(helper, shown.value() == 40 && shown.blinking(), "blinks for a train too fast, also backwards: " + shown);
		check(helper, !LitSpeedSigns.shown(SignRules.Action.limit(40), SignRules.blocksPerTick(40)).blinking(),
			"no blinking right at the limit");
		check(helper, LitSpeedSigns.shown(SignRules.Action.CANCEL, fast).equals(
			new LitSpeedSigns.Shown(LitSpeedSigns.DASHES, false)), "dashes for cancel");
		check(helper, LitSpeedSigns.shown(null, fast).value() == LitSpeedSigns.DASHES, "dashes when nothing applies");
		helper.succeed();
	}

	/** A dye colours a lit sign's light dots and is used up; a sign with boards leaves the dye alone. Both are saved. */
	@GameTest(template = TEMPLATE)
	public static void litSignIsDyedAndSaved(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
		level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
		level.setBlock(pos, RUBlocks.SPEED_SIGN.get().defaultBlockState(), 3);
		if (!(level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)) {
			helper.fail("no sign");
			return;
		}
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LIME_DYE, 3));
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
		BlockState state = level.getBlockState(pos);

		state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
		check(helper, player.getMainHandItem().getCount() == 3, "boards are not dyed");
		check(helper, sign.getColor() == SpeedSignBlockEntity.DEFAULT_COLOR, "still yellow");

		sign.setLit(true);
		state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
		check(helper, sign.getColor() == DyeColor.LIME, "dyed lime");
		check(helper, player.getMainHandItem().getCount() == 2, "one dye used up");
		state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
		check(helper, player.getMainHandItem().getCount() == 2, "no dye used for the colour it already has");

		CompoundTag saved = sign.saveWithoutMetadata(level.registryAccess());
		SpeedSignBlockEntity loaded = new SpeedSignBlockEntity(pos, state);
		loaded.loadWithComponents(saved, level.registryAccess());
		check(helper, loaded.isLit() && loaded.getColor() == DyeColor.LIME, "lit and lime after loading");
		check(helper, loaded.getShown().equals(LitSpeedSigns.Shown.OFF), "dark until a train comes");
		helper.succeed();
	}

	/** A sign on a post made taller and lower: post parts come and go, the sign stays; breaking the post takes it. */
	@GameTest(template = TEMPLATE)
	public static void postHeight(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos ground = helper.absolutePos(new BlockPos(4, 1, 4));
		level.setBlock(ground.below(), Blocks.STONE.defaultBlockState(), 3);
		level.setBlock(ground, RUBlocks.SPEED_SIGN.get().defaultBlockState(), 3);
		// the test space is 8 blocks tall under a ceiling of barriers
		check(helper, !SpeedSignBlock.setHeight(level, ground, SpeedSignBlock.MAX_HEIGHT), "no room under the ceiling");
		check(helper, SpeedSignBlock.setHeight(level, ground, 7), "7 tall fits");
		check(helper, level.getBlockState(ground.above(6)).getValue(SpeedSignPostBlock.TOP), "the top 7 blocks up");
		check(helper, SpeedSignBlock.setHeight(level, ground, 3), "3 tall");
		check(helper, level.getBlockState(ground.above()).is(RUBlocks.SPEED_SIGN_POST.get())
			&& level.getBlockState(ground.above(2)).getValue(SpeedSignPostBlock.TOP), "post parts up to the top");
		check(helper, SpeedSignBlock.setHeight(level, ground, 2), "lower");
		check(helper, level.getBlockState(ground).is(RUBlocks.SPEED_SIGN.get()), "the sign stays when lowered");
		check(helper, level.getBlockState(ground.above(2)).isAir(), "the part above is gone");
		check(helper, level.getBlockState(ground.above()).getValue(SpeedSignPostBlock.TOP), "the new top");

		level.setBlock(ground.above(3), Blocks.STONE.defaultBlockState(), 3);
		check(helper, !SpeedSignBlock.setHeight(level, ground, 4), "no room for 4");
		check(helper, level.getBlockState(ground.above(3)).is(Blocks.STONE), "the block above is kept");

		level.destroyBlock(ground.above(), false);
		check(helper, level.getBlockState(ground).isAir(), "breaking the post breaks the sign");
		helper.succeed();
	}

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition)
			helper.fail(message);
	}
}
