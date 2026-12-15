package com.davzelenec.railwaysunlimited.gametest;

import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerGroups;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.train.TrainSpeakers;
import com.simibubi.create.AllBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Server-side checks of the speakers: hearing range, triggers, groups, trains, permissions and announcements. */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpeakerGameTests {
	private static final String TEMPLATE = "empty_32";

	private SpeakerGameTests() {}

	@GameTest(template = TEMPLATE)
	public static void volumeIsFlatThenFades(GameTestHelper helper) {
		int range = 20;
		helper.assertTrue(Emitter.gain(0, range) == 1, "full volume at the speaker");
		helper.assertTrue(Emitter.gain(range * Emitter.FULL_SHARE, range) == 1, "full volume up to 60 % of the range");
		helper.assertTrue(Emitter.gain(range, range) == 0, "silent at the range");
		helper.assertTrue(Emitter.gain(range + 5, range) == 0, "silent beyond the range");
		float last = 1;
		for (double d = range * Emitter.FULL_SHARE; d <= range; d += 0.5) {
			float gain = Emitter.gain(d, range);
			helper.assertTrue(gain <= last, "volume must only go down with distance (at " + d + ")");
			last = gain;
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void triggerAmountsKeepTheirMinimum(GameTestHelper helper) {
		for (Trigger.Type type : Trigger.Type.values()) {
			Trigger t = new Trigger();
			t.type = type;
			t.amount = 0;
			t.unit = Trigger.Unit.BLOCKS;
			Trigger read = Trigger.read(t.write());
			int expected = type == Trigger.Type.TRAIN_DEPARTED || type == Trigger.Type.STATION_TRAIN_PASSING
				|| type == Trigger.Type.TRAIN_PASSING_STATION ? 0 : 1;
			helper.assertTrue(read.amount == expected, type + " must read amount 0 as " + expected);
			helper.assertTrue(read.unit == (type.distance ? Trigger.Unit.BLOCKS : Trigger.Unit.SECONDS),
				type + " must keep blocks only when it can count in blocks");
		}
		Trigger huge = new Trigger();
		huge.amount = 99999;
		helper.assertTrue(Trigger.read(huge.write()).amount == 3600, "amounts are capped at 3600");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void savedDataKeepsItsVersion(GameTestHelper helper) {
		SpeakerBlockEntity speaker = speaker(helper, new BlockPos(5, 2, 5));
		var registries = helper.getLevel().registryAccess();
		speaker.applySettings(10, java.util.Map.of());
		CompoundTag saved = speaker.saveWithoutMetadata(registries);
		helper.assertTrue(saved.getInt(DataVersion.KEY) == DataVersion.CURRENT, "a speaker saves the data version");

		// data from before the version was saved, and from a newer version of the mod, still load
		CompoundTag old = saved.copy();
		old.remove(DataVersion.KEY);
		speaker.loadWithComponents(old, registries);
		helper.assertTrue(speaker.range() == 10, "data without a version loads");
		CompoundTag newer = saved.copy();
		newer.putInt(DataVersion.KEY, DataVersion.CURRENT + 1);
		newer.putInt("SomethingNew", 1);
		speaker.loadWithComponents(newer, registries);
		helper.assertTrue(speaker.range() == 10, "data from a newer version loads as well as possible");

		CompoundTag functions = FunctionLibrary.get(helper.getLevel().getServer()).save(new CompoundTag(), registries);
		helper.assertTrue(functions.getInt(DataVersion.KEY) == DataVersion.CURRENT, "functions save the version");
		CompoundTag groups = SpeakerGroups.get(helper.getLevel().getServer()).save(new CompoundTag(), registries);
		helper.assertTrue(groups.getInt(DataVersion.KEY) == DataVersion.CURRENT, "speaker groups save the version");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void rulesSurviveSaving(GameTestHelper helper) {
		Rule rule = sampleRule();
		rule.enabled = false;
		List<Rule> read = Rule.readAll(Rule.writeAll(List.of(rule)));
		helper.assertTrue(read.size() == 1, "one rule saved, one read");
		Rule back = read.getFirst();
		helper.assertTrue(!back.enabled, "disabled stays disabled");
		helper.assertTrue(back.trigger.type == Trigger.Type.TRAIN_PASSING_STATION && back.trigger.amount == 0,
			"trigger kept");
		helper.assertTrue(back.steps.size() == 3, "steps kept");
		helper.assertTrue(back.write().equals(rule.write()), "saving again gives the same data");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void announcementUsesValues(GameTestHelper helper) {
		Set<String> files = Set.of("gong.ogg", "stations/Main Station.ogg");
		Announcer announcer = new Announcer(Map.of(Variable.STATION_NAME, "Main Station"), List.of(), files,
			new Announcer.PausePresets(150, 400, 1000));
		List<Announcer.Item> items = announcer.announce(sampleRule());
		helper.assertTrue(items.size() == 3, "gong, pause, station: got " + items);
		helper.assertTrue("gong.ogg".equals(items.get(0).path()), "first the gong");
		helper.assertTrue(items.get(1).path() == null && items.get(1).pauseMillis() == 400, "then a medium pause");
		helper.assertTrue("stations/Main Station.ogg".equals(items.get(2).path()), "then the station's file");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void negativeCustomPauseIsAnOverlap(GameTestHelper helper) {
		Set<String> files = Set.of("gong.ogg", "stations/Main Station.ogg");
		Announcer announcer = new Announcer(Map.of(Variable.STATION_NAME, "Main Station"), List.of(), files,
			new Announcer.PausePresets(150, 400, 1000));
		Rule rule = sampleRule();
		Step.Pause pause = (Step.Pause) rule.steps.get(1);
		pause.preset = Step.Pause.Preset.CUSTOM;
		pause.millis = -250;
		List<Announcer.Item> items = announcer.traced().announce(rule);
		helper.assertTrue(items.get(1).path() == null && items.get(1).pauseMillis() == -250,
			"the overlap goes out as a negative pause: " + items);
		helper.assertTrue(announcer.trace().stream().anyMatch(l -> l.key().equals("overlap")),
			"the trace calls it an overlap: " + announcer.trace());
		pause.millis = -50_000;
		helper.assertTrue(announcer.announce(rule).get(1).pauseMillis() == RulesLimits.MIN_PAUSE_MS,
			"an overlap is kept in range");
		Rule back = Rule.readAll(Rule.writeAll(List.of(rule))).getFirst();
		helper.assertTrue(((Step.Pause) back.steps.get(1)).millis == RulesLimits.MIN_PAUSE_MS,
			"saved and read back");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void permissionsFollowTheServerSetting(GameTestHelper helper) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		RUServerConfig.Editing before = RUServerConfig.SPEAKER_EDITING.get();
		try {
			RUServerConfig.SPEAKER_EDITING.set(RUServerConfig.Editing.ANYONE);
			helper.assertTrue(SpeakerPermissions.check(player, false), "anyone may by default");
			RUServerConfig.SPEAKER_EDITING.set(RUServerConfig.Editing.ADMINS);
			helper.assertFalse(SpeakerPermissions.check(player, false), "only admins: a normal player may not");
			helper.assertTrue(SpeakerPermissions.check(player, true), "the single player owner always may");
		} finally {
			RUServerConfig.SPEAKER_EDITING.set(before);
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void periodicTriggersPlayForEverySpeaker(GameTestHelper helper) {
		for (Trigger.Type type : Trigger.Type.values()) {
			boolean periodic = type == Trigger.Type.STATION_PERIODIC || type == Trigger.Type.TRAIN_PERIODIC;
			helper.assertTrue(type.periodic() == periodic, type + ": periodic or not");
			helper.assertTrue(type.playsFor(true) == (periodic || type.station),
				type + ": plays for a speaker at stations only when periodic or a station trigger");
			helper.assertTrue(type.playsFor(false) == (periodic || !type.station),
				type + ": plays for a speaker on a train or alone only when periodic or a train trigger");
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 120)
	public static void speakerWithoutStationsPlaysPeriodicAnnouncements(GameTestHelper helper) {
		// the editor offers a speaker without stations the train list: its "every N seconds" must still play
		SpeakerBlockEntity trainList = speaker(helper, new BlockPos(5, 2, 5));
		SpeakerBlockEntity stationList = speaker(helper, new BlockPos(15, 2, 5));
		SpeakerBlockEntity notPeriodic = speaker(helper, new BlockPos(25, 2, 5));
		var server = helper.getLevel().getServer();
		SpeakerGroups.save(server, trainList, List.of(periodic(Trigger.Type.TRAIN_PERIODIC)), new Jingles());
		SpeakerGroups.save(server, stationList, List.of(periodic(Trigger.Type.STATION_PERIODIC)), new Jingles());
		Rule approaching = sampleRule();
		approaching.trigger.type = Trigger.Type.TRAIN_APPROACHING_STATION;
		SpeakerGroups.save(server, notPeriodic, List.of(approaching), new Jingles());
		helper.assertTrue(trainList.groupKey() == null && stationList.groupKey() == null, "linked to no station");
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(trainList.triggers().cameDue() >= 2,
				"every second from the train list: " + trainList.triggers().cameDue());
			helper.assertTrue(stationList.triggers().cameDue() >= 2,
				"every second from the station list: " + stationList.triggers().cameDue());
			helper.assertTrue(notPeriodic.triggers().cameDue() == 0, "no train, no station: nothing else comes due");
			helper.succeed();
		});
	}

	private static Rule periodic(Trigger.Type type) {
		Rule rule = sampleRule();
		rule.trigger.type = type;
		rule.trigger.unit = Trigger.Unit.SECONDS;
		rule.trigger.amount = 1;
		return rule;
	}

	@GameTest(template = TEMPLATE)
	public static void speakersOfOneStationShareRules(GameTestHelper helper) {
		BlockPos station = new BlockPos(10, 2, 10);
		helper.setBlock(station.below(), Blocks.STONE);
		helper.setBlock(station, AllBlocks.TRACK_STATION.getDefaultState());
		SpeakerBlockEntity a = speaker(helper, new BlockPos(5, 2, 5));
		SpeakerBlockEntity b = speaker(helper, new BlockPos(15, 2, 5));
		BlockPos absolute = helper.absolutePos(station);
		helper.assertTrue(a.linkStations(List.of(absolute)) == 0 && b.linkStations(List.of(absolute)) == 0,
			"both speakers link the station");
		helper.assertTrue(SpeakerGroups.channel(a).equals(SpeakerGroups.channel(b)), "same group, same channel");
		helper.assertTrue(SpeakerGroups.members(a).getFirst() == SpeakerGroups.members(b).getFirst(),
			"both agree on which speaker sends (so it is heard once)");
		helper.assertTrue(SpeakerGroups.sources(a).size() == 2, "the group is heard from both speakers");

		SpeakerGroups.save(helper.getLevel().getServer(), a, List.of(sampleRule()), sampleJingles());
		helper.assertTrue(b.rules().size() == 1 && b.rules().getFirst().content().equals(sampleRule().content()),
			"rules saved on one speaker reach the other");
		helper.assertTrue(b.jingles().write().equals(sampleJingles().write()), "and so do the jingles");
		helper.assertTrue(a.rulesRevision() == b.rulesRevision(), "both have the same revision");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 200)
	public static void speakerKeepsRulesWhenItsStationIsBroken(GameTestHelper helper) {
		BlockPos station = new BlockPos(10, 2, 10);
		helper.setBlock(station.below(), Blocks.STONE);
		helper.setBlock(station, AllBlocks.TRACK_STATION.getDefaultState());
		SpeakerBlockEntity speaker = speaker(helper, new BlockPos(5, 2, 5));
		speaker.linkStations(List.of(helper.absolutePos(station)));
		SpeakerGroups.save(helper.getLevel().getServer(), speaker, List.of(sampleRule()), new Jingles());
		helper.setBlock(station, Blocks.AIR);
		helper.succeedWhen(() -> {
			helper.assertTrue(speaker.links().isEmpty(), "the broken station is unlinked");
			helper.assertTrue(speaker.rules().size() == 1, "the rules stay, now on the speaker alone");
			helper.assertTrue(speaker.groupKey() == null, "no group without stations");
		});
	}

	@GameTest(template = TEMPLATE)
	public static void speakerRangeIsClamped(GameTestHelper helper) {
		SpeakerBlockEntity speaker = speaker(helper, new BlockPos(5, 2, 5));
		speaker.paste(100000, null, null);
		helper.assertTrue(speaker.range() == RUServerConfig.maxRange(), "range capped at the server's maximum");
		speaker.applySettings(0, Map.of());
		helper.assertTrue(speaker.range() == RUServerConfig.MIN_RANGE, "range at least the minimum");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void rulesKeepTheirIds(GameTestHelper helper) {
		Rule rule = sampleRule();
		helper.assertTrue(Rule.read(rule.write()).id == rule.id, "the id survives saving");
		CompoundTag legacy = rule.write();
		legacy.remove("Id");
		helper.assertTrue(Rule.read(legacy).id == Rule.read(legacy.copy()).id,
			"a rule saved without an id gets the same one wherever it is read");
		net.minecraft.nbt.ListTag twice = new net.minecraft.nbt.ListTag();
		twice.add(legacy.copy());
		twice.add(legacy.copy());
		List<Rule> read = Rule.readAll(twice);
		helper.assertTrue(read.get(0).id != read.get(1).id, "two equal old rules are still told apart");
		helper.assertTrue(Rule.readAll(twice).get(1).id == read.get(1).id, "the same way every time");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void newestRulesWinOnATrain(GameTestHelper helper) {
		CompoundTag old = speakerData(List.of(), 3);
		CompoundTag newest = speakerData(List.of(sampleRule()), 7);
		CompoundTag older = speakerData(List.of(new Rule(), new Rule()), 5);
		TrainSpeakers.unify(List.of(new TrainSpeakers.Speaker(null, BlockPos.ZERO, old),
			new TrainSpeakers.Speaker(null, BlockPos.ZERO, newest),
			new TrainSpeakers.Speaker(null, BlockPos.ZERO, older)));
		for (CompoundTag data : List.of(old, newest, older)) {
			helper.assertTrue(data.getLong("RulesRevision") == 7, "every speaker takes the newest revision");
			List<Rule> rules = Rule.readAll(data.getList("Rules", Tag.TAG_COMPOUND));
			helper.assertTrue(rules.size() == 1 && rules.getFirst().content().equals(sampleRule().content()),
				"every speaker takes the newest announcements");
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void jinglesSurviveSavingAndPlay(GameTestHelper helper) {
		Jingles jingles = sampleJingles();
		Jingles read = Jingles.read(jingles.write());
		helper.assertTrue(read.write().equals(jingles.write()), "jingles saved and read back");
		helper.assertTrue(read.separator.isEmpty(), "an empty part stays empty (it is skipped)");
		Announcer announcer = new Announcer(Map.of(), List.of(), Set.of("intro.ogg", "outro.ogg", "gong.ogg"),
			new Announcer.PausePresets(150, 400, 1000));
		var announcement = com.davzelenec.railwaysunlimited.speaker.Broadcast.Announcement.of(announcer,
			sampleRule(), announcer, jingles);
		helper.assertTrue(announcement.intro().size() == 1 && "intro.ogg".equals(announcement.intro().getFirst().path()),
			"intro worked out");
		helper.assertTrue(announcement.separator().isEmpty(), "no separator");
		helper.assertTrue(announcement.outro().size() == 1 && "outro.ogg".equals(announcement.outro().getFirst().path()),
			"outro worked out");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void delayIsToldInSteps(GameTestHelper helper) {
		helper.assertTrue(com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.stepped(170, 60) == 120,
			"170 s in steps of 60 s is 120 s");
		Map<Variable, String> values = new java.util.EnumMap<>(Variable.class);
		com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.putValues(values, 150);
		helper.assertTrue("2".equals(values.get(Variable.DELAY_MINUTES)) && "30".equals(values.get(Variable.DELAY_SECONDS)),
			"150 s is told as 2 min 30 s, got " + values);
		com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.putValues(values, 45);
		helper.assertTrue("0".equals(values.get(Variable.DELAY_MINUTES)) && "45".equals(values.get(Variable.DELAY_SECONDS)),
			"45 s is 0 min 45 s, got " + values);
		com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.putValues(values, 120);
		helper.assertTrue("2".equals(values.get(Variable.DELAY_MINUTES)) && "0".equals(values.get(Variable.DELAY_SECONDS)),
			"120 s is 2 min 0 s, got " + values);
		com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.putValues(values, 0);
		helper.assertTrue("0".equals(values.get(Variable.DELAY_MINUTES)) && "0".equals(values.get(Variable.DELAY_SECONDS)),
			"on time is 0 min 0 s");
		// steps of 60 s: told at 120 s; made up to 0 and late again at 120 s: not told twice, only when bigger
		Map<String, Long> told = new java.util.HashMap<>();
		String key = com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.stationKey("Praha", "g", 7);
		helper.assertTrue(!com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 0),
			"on time is not told");
		helper.assertTrue(com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 120),
			"2 min is told");
		helper.assertTrue(!com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 120),
			"the same 2 min is not told again");
		helper.assertTrue(!com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 60)
			&& !com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 0)
			&& !com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 120),
			"made up and late again by as much: not told");
		helper.assertTrue(com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 180),
			"later than ever on this part: told");
		helper.assertTrue(com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.forgetStation(told, "Praha")
			&& com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.tell(told, key, 60),
			"after arriving at Praha its next delay is told afresh");
		helper.assertTrue(!com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.forgetStation(told, "Prah"),
			"another station's name does not touch it");
		// schedule: 0 A, 1 B, 2 terminus mark, 3 C (cyclic)
		java.util.function.IntPredicate mark = i -> i == 2;
		helper.assertTrue(com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.crosses(4, true, 1, 3, mark)
			&& com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.crosses(4, true, 1, 2, mark),
			"leaving the terminus goes past its mark");
		helper.assertTrue(!com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.crosses(4, true, 3, 1, mark)
			&& !com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.crosses(4, true, 0, 1, mark),
			"other legs, round the end too, do not");
		helper.assertTrue(com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.crosses(4, true, 3, 3 - 1, mark)
			&& !com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays.crosses(4, false, 3, 2, mark),
			"round the end of a cyclic schedule it does; a schedule started over does not");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void realClockTakesOverNavigatorsTime(GameTestHelper helper) {
		if (!net.neoforged.fml.ModList.get().isLoaded("dragonlib")) {
			helper.succeed();
			return;
		}
		var level = helper.getLevel().getServer().overworld();
		long dayTime = level.getDayTime();
		// as after sleeping a few nights: day time days ahead of game time
		level.setDayTime(level.getGameTime() + 3 * 24000 + 5000);
		long before = de.mrjulsen.mcdragonlib.DragonLib.getCurrentWorldTime();
		helper.assertTrue(before == level.getDayTime(), "off: DragonLib's time is the day time");
		com.davzelenec.railwaysunlimited.compat.RealClock.set(true, 1234);
		try {
			helper.assertTrue(de.mrjulsen.mcdragonlib.DragonLib.getCurrentWorldTime() == level.getGameTime(),
				"on: DragonLib's time is the game time (sleeping does not move it)");
			helper.assertTrue(de.mrjulsen.mcdragonlib.time.v1.GameTime.of(level).ticks() == level.getGameTime(),
				"on: DragonLib's newer GameTime uses the game time too");
			var system = de.mrjulsen.mcdragonlib.util.time.DLTime.defaultTimeSystem();
			double phone = new de.mrjulsen.mcdragonlib.util.time.DLTime(level, system).toTicks(system);
			helper.assertTrue(Math.abs(phone - level.getGameTime()) < 1,
				"on: \"now\" made from a level (Navigator's phone) uses the game time, got " + phone);
			var now = new de.mrjulsen.mcdragonlib.util.time.DLTime(level, system);
			String shown = de.mrjulsen.mcdragonlib.util.time.format.TimeFormat24Hours.INSTANCE.format(now,
				de.mrjulsen.mcdragonlib.util.time.TimeContext.INGAME, system);
			long second = com.davzelenec.railwaysunlimited.compat.RealClock.secondOfDay(
				now.toTicks(system) + system.getDaytimeOffset());
			helper.assertTrue(shown.equals(String.format("%02d:%02d", second / 3600, second / 60 % 60)),
				"seconds are counted like DragonLib's clock: " + shown + " vs second " + second);
			long day = (long) new de.mrjulsen.mcdragonlib.util.time.DLTime(level, system).toGameDays(system);
			helper.assertTrue(day == level.getDayTime() / 24000,
				"on: the day of now is the vanilla day (" + level.getDayTime() / 24000 + "), got " + day);
			helper.assertTrue(system.getTicksPerDay() == 24L * 60 * 60 * 20 && system.getDaytimeOffset() == 1234,
				"on: a real-length day with our offset, got " + system.getTicksPerDay() + " / " + system.getDaytimeOffset());
		} finally {
			com.davzelenec.railwaysunlimited.compat.RealClock.reset();
			level.setDayTime(dayTime);
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void navigatorTextGetsBothTimes(GameTestHelper helper) {
		if (!net.neoforged.fml.ModList.get().isLoaded("createrailwaysnavigator")) {
			helper.succeed();
			return;
		}
		java.util.function.LongFunction<String> f = t -> "T" + t;
		var times = new de.mrjulsen.crn.core.timing.StopTimes(100, 260, 260);
		com.davzelenec.railwaysunlimited.compat.client.BothTimesText.read(times, 260);
		String text = com.davzelenec.railwaysunlimited.compat.client.BothTimesText.format(260, f);
		helper.assertTrue(text.equals("T100 – T260"), "the time just read becomes arrival – departure, got " + text);
		text = com.davzelenec.railwaysunlimited.compat.client.BothTimesText.format(260, f);
		helper.assertTrue(text.equals("T260"), "only once, got " + text);
		com.davzelenec.railwaysunlimited.compat.client.BothTimesText.read(times, 100);
		text = com.davzelenec.railwaysunlimited.compat.client.BothTimesText.format(5000, f);
		helper.assertTrue(text.equals("T5000"), "another time (the clock) stays single, got " + text);
		helper.succeed();
	}

	private static Jingles sampleJingles() {
		Jingles jingles = new Jingles();
		Step.PlayFile intro = new Step.PlayFile();
		intro.path = "intro.ogg";
		Step.PlayFile outro = new Step.PlayFile();
		outro.path = "outro.ogg";
		jingles.intro.add(intro);
		jingles.outro.add(outro);
		return jingles;
	}

	private static CompoundTag speakerData(List<Rule> rules, long revision) {
		CompoundTag tag = new CompoundTag();
		ListTag list = Rule.writeAll(rules);
		tag.put("Rules", list);
		tag.putLong("RulesRevision", revision);
		return tag;
	}

	@GameTest(template = TEMPLATE)
	public static void loadedAnnouncementsAreKeptWhileTheWorldStarts(GameTestHelper helper) {
		java.util.Set<String> restored = java.util.Set.of("0|train|station|a");
		long[] until = { -1 };
		java.util.Set<String> seen = new java.util.HashSet<>();
		// first look, the station not ready yet: nothing seen, the loaded one is kept
		restored = com.davzelenec.railwaysunlimited.speaker.trigger.StationTriggers.keepRestored(seen, restored, 1000,
			until);
		helper.assertTrue(seen.contains("0|train|station|a"), "kept at first: " + seen);
		seen = new java.util.HashSet<>();
		restored = com.davzelenec.railwaysunlimited.speaker.trigger.StationTriggers.keepRestored(seen, restored, 1099,
			until);
		helper.assertTrue(seen.contains("0|train|station|a"), "still kept within 100 ticks: " + seen);
		seen = new java.util.HashSet<>();
		restored = com.davzelenec.railwaysunlimited.speaker.trigger.StationTriggers.keepRestored(seen, restored, 1100,
			until);
		helper.assertTrue(seen.isEmpty() && restored.isEmpty(), "then only what is seen going on: " + seen);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void announcedTrainsAreSavedWithTheSpeaker(GameTestHelper helper) {
		SpeakerBlockEntity speaker = speaker(helper, new BlockPos(1, 2, 1));
		var registries = helper.getLevel().registryAccess();
		CompoundTag tag = speaker.saveWithoutMetadata(registries);
		helper.assertTrue(!tag.contains("Announced"), "nothing announced yet: " + tag);
		ListTag announced = new ListTag();
		announced.add(net.minecraft.nbt.StringTag.valueOf("0|train|station|a"));
		tag.put("Announced", announced);
		speaker.loadWithComponents(tag, registries);
		CompoundTag again = speaker.saveWithoutMetadata(registries);
		helper.assertTrue(announced.equals(again.get("Announced")), "kept through saving: " + again);
		helper.succeed();
	}

	private static SpeakerBlockEntity speaker(GameTestHelper helper, BlockPos pos) {
		helper.setBlock(pos.below(), Blocks.STONE);
		helper.setBlock(pos, RUBlocks.SPEAKER.get().defaultBlockState());
		if (!(helper.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker))
			throw new IllegalStateException("no speaker at " + pos);
		return speaker;
	}

	/** Passing trigger; plays a gong, a medium pause and the file named like the station. */
	private static Rule sampleRule() {
		Rule rule = new Rule();
		rule.trigger.type = Trigger.Type.TRAIN_PASSING_STATION;
		rule.trigger.amount = 0;
		Step.PlayFile gong = new Step.PlayFile();
		gong.path = "gong.ogg";
		Step.Pause pause = new Step.Pause();
		pause.preset = Step.Pause.Preset.MEDIUM;
		Step.PlayByValue station = new Step.PlayByValue();
		station.folder = "stations";
		station.value = ValueRef.variable(Variable.STATION_NAME);
		rule.steps.add(gong);
		rule.steps.add(pause);
		rule.steps.add(station);
		return rule;
	}
}
