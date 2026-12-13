package com.davzelenec.railwaysunlimited.gametest;

import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.davzelenec.railwaysunlimited.DataVersion;
import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.snap.WorldSettings;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerGroups;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.Conditions;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Damaged or hand-edited data must never crash the game or leave values out of their limits: random NBT (with the
 * keys the mod uses, holding wrong types and extreme values) and a few deliberately broken cases go through every
 * reader of saved data, and what comes out is used (saved again, announced).
 */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CorruptDataGameTests {
	private static final String TEMPLATE = "empty_32";
	private static final int ROUNDS = 400;
	/** Keys the mod saves, so random data hits the real fields with wrong contents. */
	private static final String[] KEYS = {"Amount", "Any", "Args", "Body", "Branches", "Builtin", "Call", "Conditions",
		"Count", "Default", "Depth", "Description", "Else", "Enabled", "Folder", "Format", "FromCall", "Function",
		"FunctionId", "Functions", "HasElse", "Id", "Index", "Item", "Jingles", "Key", "Kind", "Left", "List", "Millis",
		"Name", "Op", "Params", "Path", "Preset", "Right", "Steps", "Text", "Trigger", "Type", "Unit", "Value", "Rules",
		"Range", "Stations", "Offset", "Platform", "RulesRevision", "Intro", "Separator", "Outro", "Groups", "Revision",
		"LastRevision", "Best", "Trains", "Players", "SnapSteps", DataVersion.KEY};
	private static final String[] WORDS = {"", "PLAY_FILE", "IF", "CALL", "REPEAT", "FOR_EACH", "SET", "PAUSE",
		"RETURN", "BREAK", "PLAY_BY_VALUE", "LITERAL", "VARIABLE", "LOCAL", "EQUALS", "GREATER", "SECONDS", "BLOCKS",
		"MEDIUM", "next_station", "delay_minutes", "digits", "split", "../../etc/passwd", "a/b/../../c.ogg",
		"00000000-0000-0000-0000-000000000000", "x".repeat(5000), "§c", "\u0000", "NaN", "-1"};

	private CorruptDataGameTests() {}

	@GameTest(template = TEMPLATE)
	public static void rulesSurviveGarbage(GameTestHelper helper) {
		Random random = new Random(1);
		for (int round = 0; round < ROUNDS; round++) {
			int seed = round;
			check(helper, seed, () -> {
				ListTag rules = new ListTag();
				for (int i = 0; i < 1 + random.nextInt(4); i++)
					rules.add(random.nextBoolean() ? garbage(random, 0) : brokenRule(random));
				List<Rule> read = Rule.readAll(rules);
				ListTag functionTags = new ListTag();
				for (int i = 0; i < random.nextInt(3); i++)
					functionTags.add(garbage(random, 0));
				List<AnnouncementFunction> functions = AnnouncementFunction.readAll(functionTags);
				Jingles jingles = Jingles.read(garbage(random, 0));
				Conditions.read(garbage(random, 0));
				Trigger.read(garbage(random, 0));

				helper.assertTrue(read.size() <= RulesLimits.MAX_RULES, "too many rules read: " + read.size());
				for (Rule rule : read) {
					checkSteps(helper, rule.steps, 0);
					// what was read is usable: saved again the same, and it can be announced
					helper.assertTrue(Rule.read(rule.write()).write().equals(rule.write()),
						"a read rule saves the same again");
					announcer(functions).announce(rule);
				}
				for (AnnouncementFunction f : functions) {
					helper.assertTrue(f.params.size() <= RulesLimits.MAX_PARAMS, "too many parameters");
					checkSteps(helper, f.body, 0);
				}
				Jingles.read(jingles.write());
			});
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void rulesStayWithinLimits(GameTestHelper helper) {
		// far deeper than allowed
		CompoundTag inner = playFile("deep.ogg");
		for (int i = 0; i < 200; i++)
			inner = ifAround(inner);
		Rule deep = Rule.read(ruleWith(inner));
		checkSteps(helper, deep.steps, 0);

		// far longer than allowed
		ListTag many = new ListTag();
		for (int i = 0; i < 10_000; i++)
			many.add(playFile(i + ".ogg"));
		CompoundTag rule = new CompoundTag();
		rule.put("Steps", many);
		Rule read = Rule.read(rule);
		helper.assertTrue(read.steps.size() <= RulesLimits.MAX_STEPS, "steps cut to the limit: " + read.steps.size());

		ListTag rules = new ListTag();
		for (int i = 0; i < 1000; i++)
			rules.add(new CompoundTag());
		helper.assertTrue(Rule.readAll(rules).size() <= RulesLimits.MAX_RULES, "rules cut to the limit");

		// a newer format, extreme numbers and nonsense names
		CompoundTag odd = ruleWith(playFile("x.ogg"));
		odd.putInt("Format", Integer.MAX_VALUE);
		CompoundTag trigger = new CompoundTag();
		trigger.putString("Type", "NO_SUCH_TRIGGER");
		trigger.putInt("Amount", Integer.MIN_VALUE);
		trigger.putString("Unit", "LIGHTYEARS");
		odd.put("Trigger", trigger);
		Rule oddRule = Rule.read(odd);
		helper.assertTrue(oddRule.trigger.amount >= 0 && oddRule.trigger.amount <= 3600,
			"trigger amount kept in range: " + oddRule.trigger.amount);
		helper.assertTrue(oddRule.trigger.type != null && oddRule.trigger.unit != null, "trigger known");

		CompoundTag pause = new CompoundTag();
		pause.putString("Type", "PAUSE");
		pause.putString("Preset", "CUSTOM");
		pause.putInt("Millis", Integer.MAX_VALUE);
		for (Step step : Rule.read(ruleWith(pause)).steps)
			if (step instanceof Step.Pause p)
				helper.assertTrue(p.millis == RulesLimits.MAX_PAUSE_MS, "pause kept in range: " + p.millis);
		pause.putInt("Millis", Integer.MIN_VALUE);
		for (Step step : Rule.read(ruleWith(pause)).steps)
			if (step instanceof Step.Pause p)
				helper.assertTrue(p.millis == RulesLimits.MIN_PAUSE_MS, "overlap kept in range: " + p.millis);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void speakerSurvivesGarbage(GameTestHelper helper) {
		BlockPos pos = new BlockPos(5, 2, 5);
		helper.setBlock(pos.below(), Blocks.STONE);
		helper.setBlock(pos, RUBlocks.SPEAKER.get().defaultBlockState());
		if (!(helper.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker))
			throw new IllegalStateException("no speaker");
		HolderLookup.Provider registries = helper.getLevel().registryAccess();
		Random random = new Random(2);
		for (int round = 0; round < ROUNDS; round++) {
			check(helper, round, () -> {
				CompoundTag tag = garbage(random, 0);
				if (random.nextBoolean())
					tag.putInt("Range", random.nextBoolean() ? random.nextInt() : -random.nextInt(100));
				speaker.loadWithComponents(tag, registries);
				helper.assertTrue(speaker.range() >= RUServerConfig.MIN_RANGE && speaker.range() <= RUServerConfig.ABSOLUTE_MAX_RANGE,
					"range kept in range: " + speaker.range());
				helper.assertTrue(speaker.rules().size() <= RulesLimits.MAX_RULES, "rules kept in limits");
				speaker.saveWithoutMetadata(registries);
			});
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void worldDataSurvivesGarbage(GameTestHelper helper) {
		HolderLookup.Provider registries = helper.getLevel().registryAccess();
		Random random = new Random(3);
		List<Class<?>> stores = List.of(SpeakerGroups.class, FunctionLibrary.class, TrainDelays.class,
			WorldSettings.class);
		for (Class<?> store : stores) {
			Method load;
			Method save;
			try {
				load = store.getDeclaredMethod("load", CompoundTag.class, HolderLookup.Provider.class);
				load.setAccessible(true);
				save = store.getMethod("save", CompoundTag.class, HolderLookup.Provider.class);
			} catch (NoSuchMethodException e) {
				throw new IllegalStateException(store.getSimpleName() + " has no load/save", e);
			}
			for (int round = 0; round < ROUNDS / 4; round++) {
				int seed = round;
				check(helper, seed, () -> {
					CompoundTag tag = garbage(random, 0);
					// keys holding a map of ids, as these stores save them
					for (String key : List.of("Groups", "Trains", "Best", "Players", "SnapSteps"))
						if (random.nextBoolean()) {
							CompoundTag map = new CompoundTag();
							map.put(random.nextBoolean() ? "00000000-0000-0000-0000-000000000001"
								: WORDS[random.nextInt(WORDS.length)], garbage(random, 1));
							tag.put(key, map);
						}
					try {
						Object loaded = load.invoke(null, tag, registries);
						save.invoke(loaded, new CompoundTag(), registries);
					} catch (ReflectiveOperationException e) {
						throw new RuntimeException(store.getSimpleName() + ": " + e.getCause(), e.getCause());
					}
				});
			}
		}
		helper.succeed();
	}

	// ---- helpers ----

	private static void check(GameTestHelper helper, int seed, Runnable run) {
		try {
			run.run();
		} catch (RuntimeException e) {
			RailwaysUnlimited.LOGGER.error("Corrupt data test failed in round {}", seed, e);
			helper.fail("round " + seed + ": " + e);
		}
	}

	private static Announcer announcer(List<AnnouncementFunction> functions) {
		Map<Variable, String> values = new EnumMap<>(Variable.class);
		for (Variable v : Variable.values())
			values.put(v, v.number ? "3" : "Hillside");
		return new Announcer(values, functions, Set.of("gong.ogg"), new Announcer.PausePresets(150, 400, 1000));
	}

	private static void checkSteps(GameTestHelper helper, List<Step> steps, int depth) {
		// a block at the deepest level keeps an empty list
		helper.assertTrue(steps.isEmpty() || depth <= RulesLimits.MAX_DEPTH,
			"steps nested deeper than allowed: " + depth);
		helper.assertTrue(steps.size() <= RulesLimits.MAX_STEPS, "too many steps: " + steps.size());
		for (Step step : steps)
			switch (step) {
				case Step.If s -> {
					helper.assertTrue(s.branches.size() <= RulesLimits.MAX_BRANCHES, "too many branches");
					for (Step.If.Branch b : s.branches) {
						helper.assertTrue(b.conditions.list.size() <= RulesLimits.MAX_CONDITIONS,
							"too many conditions");
						checkSteps(helper, b.steps, depth + 1);
					}
					checkSteps(helper, s.otherwise, depth + 1);
				}
				case Step.ForEach s -> checkSteps(helper, s.body, depth + 1);
				case Step.Repeat s -> checkSteps(helper, s.body, depth + 1);
				case Step.Pause s -> helper.assertTrue(s.millis >= RulesLimits.MIN_PAUSE_MS
					&& s.millis <= RulesLimits.MAX_PAUSE_MS,
					"pause out of range: " + s.millis);
				case Step.Call s -> helper.assertTrue(s.args.size() <= RulesLimits.MAX_PARAMS, "too many arguments");
				default -> {}
			}
	}

	private static CompoundTag playFile(String path) {
		CompoundTag tag = new CompoundTag();
		tag.putString("Type", "PLAY_FILE");
		tag.putString("Path", path);
		return tag;
	}

	private static CompoundTag ifAround(CompoundTag inner) {
		CompoundTag branch = new CompoundTag();
		ListTag steps = new ListTag();
		steps.add(inner);
		branch.put("Steps", steps);
		ListTag branches = new ListTag();
		branches.add(branch);
		CompoundTag tag = new CompoundTag();
		tag.putString("Type", "IF");
		tag.put("Branches", branches);
		return tag;
	}

	private static CompoundTag ruleWith(CompoundTag step) {
		ListTag steps = new ListTag();
		steps.add(step);
		CompoundTag rule = new CompoundTag();
		rule.put("Steps", steps);
		return rule;
	}

	/** A rule-shaped tag with random steps: closer to real data than pure noise, so it gets further in. */
	private static CompoundTag brokenRule(Random random) {
		ListTag steps = new ListTag();
		for (int i = 0; i < random.nextInt(6); i++) {
			CompoundTag step = garbage(random, 2);
			step.putString("Type", WORDS[random.nextInt(12)]);
			steps.add(step);
		}
		CompoundTag rule = garbage(random, 2);
		rule.put("Steps", steps);
		return rule;
	}

	/** A random compound: the mod's keys holding values of any type, extreme numbers, odd strings, nesting. */
	private static CompoundTag garbage(Random random, int depth) {
		CompoundTag tag = new CompoundTag();
		int count = random.nextInt(depth > 3 ? 3 : 8);
		for (int i = 0; i < count; i++)
			tag.put(KEYS[random.nextInt(KEYS.length)], value(random, depth));
		return tag;
	}

	private static Tag value(Random random, int depth) {
		int[] extremes = {0, -1, 1, Integer.MAX_VALUE, Integer.MIN_VALUE, 63, 64, 65, 10_000};
		return switch (random.nextInt(depth > 4 ? 6 : 9)) {
			case 0 -> IntTag.valueOf(extremes[random.nextInt(extremes.length)]);
			case 1 -> IntTag.valueOf(random.nextInt());
			case 2 -> LongTag.valueOf(random.nextBoolean() ? Long.MIN_VALUE : random.nextLong());
			case 3 -> StringTag.valueOf(WORDS[random.nextInt(WORDS.length)]);
			case 4 -> ByteTag.valueOf((byte) random.nextInt());
			case 5 -> random.nextBoolean() ? DoubleTag.valueOf(Double.NaN)
				: new IntArrayTag(new int[random.nextInt(6)]);
			case 6 -> garbage(random, depth + 1);
			default -> {
				ListTag list = new ListTag();
				boolean compounds = random.nextInt(4) != 0;
				for (int i = 0; i < random.nextInt(5); i++)
					list.add(compounds ? garbage(random, depth + 1) : StringTag.valueOf(WORDS[random.nextInt(
						WORDS.length)]));
				yield list;
			}
		};
	}
}
