package com.davzelenec.railwaysunlimited.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.Builtin;
import com.davzelenec.railwaysunlimited.speaker.rules.Condition;
import com.davzelenec.railwaysunlimited.speaker.rules.Conditions;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.Value;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The announcement language: variables, blocks, loops, functions, built-in functions and limits. */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AnnouncerGameTests {
	private static final String TEMPLATE = "empty_32";
	private static final Announcer.PausePresets PAUSES = new Announcer.PausePresets(150, 400, 1000);

	private AnnouncerGameTests() {}

	@GameTest(template = TEMPLATE)
	public static void lineIsSplitAndPlayedFromTwoFolders(GameTestHelper helper) {
		Rule rule = new Rule();
		rule.steps.add(set("parts", builtin(Builtin.SPLIT_LETTERS_DIGITS, ValueRef.variable(Variable.LINE))));
		rule.steps.add(set("letter", builtin(Builtin.ITEM, local("parts"), lit("1"))));
		rule.steps.add(set("number", builtin(Builtin.ITEM, local("parts"), lit("2"))));
		rule.steps.add(play("lines", local("letter")));
		rule.steps.add(play("numbers", local("number")));
		List<String> files = paths(announcer(Map.of(Variable.LINE, "S12"), List.of(),
			Set.of("lines/S.ogg", "numbers/12.ogg")).announce(rule));
		helper.assertTrue(files.equals(List.of("lines/S.ogg", "numbers/12.ogg")), "S12 → lines/S, numbers/12: " + files);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void foldersWithLeadingSlashFindTheirFiles(GameTestHelper helper) {
		Rule rule = new Rule();
		rule.steps.add(play("/cisla/jednotky/", lit("1")));
		rule.steps.add(play("\\cisla\\jednotky", lit("2")));
		List<String> files = paths(announcer(Map.of(), List.of(), Set.of("cisla/jednotky/1.mp3",
			"cisla/jednotky/2.mp3")).announce(rule));
		helper.assertTrue(files.equals(List.of("cisla/jednotky/1.mp3", "cisla/jednotky/2.mp3")),
			"leading and back slashes do not matter: " + files);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void listsPlayEveryItemAndLoopsCount(GameTestHelper helper) {
		Rule rule = new Rule();
		rule.steps.add(set("digits", builtin(Builtin.DIGITS, lit("125"))));
		rule.steps.add(play("n", local("digits")));
		Step.ForEach each = new Step.ForEach();
		each.list = local("digits");
		each.item = "d";
		each.index = "i";
		each.body.add(play("n", local("i")));
		rule.steps.add(each);
		Step.Repeat repeat = new Step.Repeat();
		repeat.count = lit("5");
		repeat.index = "r";
		Step.If stop = new Step.If();
		stop.branches.getFirst().conditions = Conditions.of(condition(local("r"), Condition.Op.GREATER, lit("2")));
		stop.branches.getFirst().steps.add(new Step.Break());
		repeat.body.add(stop);
		repeat.body.add(play("n", local("r")));
		rule.steps.add(repeat);
		Set<String> files = Set.of("n/1.ogg", "n/2.ogg", "n/3.ogg", "n/5.ogg");
		List<String> played = paths(announcer(Map.of(), List.of(), files).announce(rule));
		helper.assertTrue(played.equals(List.of("n/1.ogg", "n/2.ogg", "n/5.ogg", "n/1.ogg", "n/2.ogg", "n/3.ogg",
			"n/1.ogg", "n/2.ogg")), "digits, positions, two rounds before the break: " + played);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void functionsReturnValuesAndKeepTheirOwnVariables(GameTestHelper helper) {
		AnnouncementFunction twice = new AnnouncementFunction();
		twice.name = "twice";
		twice.params.add(new AnnouncementFunction.Param("x", AnnouncementFunction.ParamType.NUMBER));
		twice.body.add(set("y", builtin(Builtin.MULTIPLY, local("x"), lit("2"))));
		twice.body.add(play("n", local("y")));
		Step.Return ret = new Step.Return();
		ret.value = local("y");
		twice.body.add(ret);
		twice.body.add(play("n", lit("99"))); // after return: never
		Rule rule = new Rule();
		rule.steps.add(set("y", lit("7")));
		Step.Call call = new Step.Call();
		call.function = "twice";
		call.args.add(lit("3"));
		call.argParams.add(twice.params.getFirst().id());
		Step.Set result = new Step.Set();
		result.name = "r";
		result.fromCall = true;
		result.call = call;
		rule.steps.add(result);
		rule.steps.add(play("n", local("r")));
		rule.steps.add(play("n", local("y")));
		rule.steps.add(new Step.Return()); // ends the announcement
		rule.steps.add(play("n", lit("99")));
		List<String> played = paths(announcer(Map.of(), List.of(twice),
			Set.of("n/6.ogg", "n/7.ogg", "n/99.ogg")).announce(rule));
		helper.assertTrue(played.equals(List.of("n/6.ogg", "n/6.ogg", "n/7.ogg")),
			"function plays 6 and returns it, the caller's y stays 7, stop ends: " + played);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void callsSurviveRenamesAndParameterChanges(GameTestHelper helper) {
		AnnouncementFunction f = new AnnouncementFunction();
		f.name = "old";
		AnnouncementFunction.Param a = new AnnouncementFunction.Param("a", AnnouncementFunction.ParamType.TEXT);
		AnnouncementFunction.Param b = new AnnouncementFunction.Param("b", AnnouncementFunction.ParamType.TEXT);
		f.params.addAll(List.of(a, b));
		Step.Call call = new Step.Call();
		call.function = "old";
		call.args.addAll(List.of(lit("1"), lit("2")));
		call.argParams.addAll(List.of(a.id(), b.id()));
		AnnouncementFunction.link(List.of(call), List.of(f));
		helper.assertTrue(call.functionId == f.id, "linking points the call at the function's id");
		// renamed, parameters swapped, a new one with a default
		f.name = "renamed";
		AnnouncementFunction.Param c = new AnnouncementFunction.Param("c", AnnouncementFunction.ParamType.TEXT)
			.withFallback("9");
		f.params.clear();
		f.params.addAll(List.of(b, a, c));
		f.body.add(play("n", local("a")));
		f.body.add(play("n", local("b")));
		f.body.add(play("n", local("c")));
		Rule rule = new Rule();
		rule.steps.add(Step.readSteps(Step.writeSteps(List.of(call)), 0).getFirst());
		Set<String> files = Set.of("n/1.ogg", "n/2.ogg", "n/8.ogg", "n/9.ogg");
		List<String> played = paths(announcer(Map.of(), List.of(f), files).announce(rule));
		helper.assertTrue(played.equals(List.of("n/1.ogg", "n/2.ogg", "n/9.ogg")),
			"found by id after renaming, values by parameter, the new one gets its default: " + played);
		helper.assertTrue(f.requiredAfterOptional() == null, "only the last one has a default");
		AnnouncementFunction wrong = new AnnouncementFunction();
		wrong.params.addAll(List.of(c, a));
		helper.assertTrue(wrong.requiredAfterOptional() == a, "a required parameter after an optional one is found");
		// a parameter removed: its value is left over, and noted
		f.params.remove(0);
		helper.assertTrue(f.leftOver(call).size() == 1, "the value for b is left over");
		Announcer traced = announcer(Map.of(), List.of(f), files).traced();
		played = paths(traced.announce(rule));
		helper.assertTrue(played.equals(List.of("n/1.ogg", "n/9.ogg")), "b gone: " + played);
		helper.assertTrue(traced.trace().stream().anyMatch(l -> l.key().equals("warn.removed_param")),
			"left over values are warned about");
		// saved before ids: functions by name, values by position; old parameters get 1, 2, ... as ids
		net.minecraft.nbt.CompoundTag oldCall = new net.minecraft.nbt.CompoundTag();
		oldCall.putString("Type", "CALL");
		oldCall.putString("Function", "legacy");
		net.minecraft.nbt.ListTag oldArgs = new net.minecraft.nbt.ListTag();
		oldArgs.add(lit("1").write());
		oldArgs.add(lit("2").write());
		oldCall.put("Args", oldArgs);
		AnnouncementFunction legacy = new AnnouncementFunction();
		legacy.name = "legacy";
		legacy.params.addAll(List.of(a, b));
		legacy.body.add(play("n", local("b")));
		net.minecraft.nbt.CompoundTag oldFunction = legacy.write();
		oldFunction.remove("Id");
		for (net.minecraft.nbt.Tag t : oldFunction.getList("Params", net.minecraft.nbt.Tag.TAG_COMPOUND))
			((net.minecraft.nbt.CompoundTag) t).remove("Id");
		Rule old = new Rule();
		old.steps = Step.readSteps(new net.minecraft.nbt.ListTag() {
			{
				add(oldCall);
			}
		}, 0);
		played = paths(announcer(Map.of(), List.of(AnnouncementFunction.read(oldFunction)), files).announce(old));
		helper.assertTrue(played.equals(List.of("n/2.ogg")), "old data: second value to the second parameter: "
			+ played);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void savedKeysFindTheirValues(GameTestHelper helper) {
		java.util.Set<String> keys = new java.util.HashSet<>();
		for (Builtin b : Builtin.values()) {
			helper.assertTrue(keys.add(b.key), "built-in key used twice: " + b.key);
			helper.assertTrue(Builtin.byKey(b.key) == b, "key finds its function: " + b.key);
			helper.assertTrue(!b.deprecated() || b.replacement() != b, "a function is not its own replacement");
		}
		keys.clear();
		for (Variable v : Variable.values()) {
			helper.assertTrue(keys.add(v.key), "game value key used twice: " + v.key);
			helper.assertTrue(Variable.byKey(v.key) == v, "key finds its value: " + v.key);
		}
		helper.assertTrue(Variable.byKey("current_station") == Variable.STATION_NAME, "renamed keys still work");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void elseIfAndAnyConditions(GameTestHelper helper) {
		Step.If s = new Step.If();
		s.branches.getFirst().conditions = Conditions.of(condition(ValueRef.variable(Variable.TRAIN_NAME),
			Condition.Op.STARTS_WITH, lit("R")));
		s.branches.getFirst().steps.add(play("", lit("regional")));
		Step.If.Branch other = new Step.If.Branch();
		other.conditions = Conditions.of(condition(ValueRef.variable(Variable.TRAIN_NAME), Condition.Op.EQUALS,
			lit("IC 1")), condition(ValueRef.variable(Variable.TRAIN_NAME), Condition.Op.ENDS_WITH, lit("x")));
		other.conditions.any = true;
		other.steps.add(play("", lit("fast")));
		s.branches.add(other);
		s.hasElse = true;
		s.otherwise.add(play("", lit("other")));
		Rule rule = new Rule();
		rule.steps.add(s);
		Set<String> files = Set.of("regional.ogg", "fast.ogg", "other.ogg");
		for (String[] c : new String[][] { { "R 12", "regional.ogg" }, { "IC 1", "fast.ogg" }, { "Ex", "fast.ogg" },
			{ "Os 5", "other.ogg" } }) {
			List<String> played = paths(announcer(Map.of(Variable.TRAIN_NAME, c[0]), List.of(), files).announce(rule));
			helper.assertTrue(played.equals(List.of(c[1])), c[0] + " plays " + c[1] + ", got " + played);
		}
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void builtinsWorkWithoutLanguage(GameTestHelper helper) {
		check(helper, Builtin.SPLIT_LETTERS_DIGITS, "[IC, 512]", "IC 512");
		check(helper, Builtin.SPLIT_LETTERS_DIGITS, "[R, 10, a]", "R10a");
		check(helper, Builtin.SPLIT, "[S, 1, 2]", "S 12", "");
		check(helper, Builtin.SPLIT, "[Praha, hl., n.]", " Praha  hl. n.", " ");
		check(helper, Builtin.LENGTH, "„3“", "S12");
		check(helper, Builtin.SUBSTRING, "„Praha“", "Praha hl.n.", "1", "5");
		check(helper, Builtin.SUBSTRING, "„hl.n.“", "Praha hl.n.", "7", "");
		check(helper, Builtin.PLACE_VALUES, "[100, 20, 5]", "125");
		check(helper, Builtin.PLACE_VALUES, "[1000, 5]", "1005");
		check(helper, Builtin.DIVIDE, "„3.5“", "7", "2");
		check(helper, Builtin.DIVIDE, "„“", "7", "0");
		check(helper, Builtin.ADD, "„5“", "2,5", "2.5");
		check(helper, Builtin.SECONDS_TO_TIME, "[1, 2, 5]", "3725");
		check(helper, Builtin.TIME_PARTS, "[8, 5]", "08:05");
		check(helper, Builtin.SPLIT, "[16, 38]", "16:38", ":");
		check(helper, Builtin.ITEM, "„“", "a", "2");
		check(helper, Builtin.JOIN, "„S“", "S", "-");
		helper.assertTrue("2".equals(Value.format(2.0)) && "0.1".equals(Value.format(0.1)), "numbers print plainly");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void runawayAnnouncementsStop(GameTestHelper helper) {
		AnnouncementFunction loop = new AnnouncementFunction();
		loop.name = "loop";
		Step.Call self = new Step.Call();
		self.function = "loop";
		Step.Repeat repeat = new Step.Repeat();
		repeat.count = lit("1000");
		repeat.body.add(self);
		loop.body.add(repeat);
		Rule rule = new Rule();
		rule.steps.add(self.copy());
		Announcer announcer = announcer(Map.of(), List.of(loop), Set.of()).traced();
		announcer.announce(rule);
		helper.assertTrue(announcer.trace().stream().anyMatch(l -> l.key().startsWith("warn.")),
			"calls nested too deep or too many steps are warned about");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void everyStepSurvivesSaving(GameTestHelper helper) {
		Rule rule = new Rule();
		rule.conditions = Conditions.of(condition(ValueRef.variable(Variable.LINE), Condition.Op.NOT_EMPTY, lit("")));
		rule.conditions.any = true;
		for (Step.Type type : Step.Type.values())
			rule.steps.add(Step.create(type));
		Step.If s = (Step.If) rule.steps.get(Step.Type.IF.ordinal());
		s.hasElse = true;
		s.otherwise.add(new Step.Break());
		s.branches.add(new Step.If.Branch());
		((Step.ForEach) rule.steps.get(Step.Type.FOR_EACH.ordinal())).body.add(play("x", local("item")));
		Rule back = Rule.read(rule.write());
		helper.assertTrue(back.write().equals(rule.write()), "saving again gives the same data");
		helper.assertTrue(back.steps.size() == Step.Type.values().length, "all steps kept");
		helper.assertTrue(RulesLimits.validName("rozděl_1") && !RulesLimits.validName("a b")
			&& !RulesLimits.validName(""), "names without spaces");
		helper.succeed();
	}

	private static void check(GameTestHelper helper, Builtin builtin, String expected, String... args) {
		List<Value> values = new ArrayList<>();
		for (String a : args)
			values.add(Value.text(a));
		Value result = builtin.apply(values, (key, warnArgs) -> {});
		helper.assertTrue(result.describe().equals(expected), builtin.key + " " + List.of(args) + " → " + expected
			+ ", got " + result.describe());
	}

	private static Announcer announcer(Map<Variable, String> values, List<AnnouncementFunction> functions,
		Set<String> files) {
		return new Announcer(values, functions, files, PAUSES);
	}

	private static List<String> paths(List<Announcer.Item> items) {
		List<String> paths = new ArrayList<>();
		for (Announcer.Item item : items)
			if (item.path() != null)
				paths.add(item.path());
		return paths;
	}

	private static ValueRef lit(String text) {
		return ValueRef.literal(text);
	}

	private static ValueRef local(String name) {
		return ValueRef.local(name);
	}

	private static Condition condition(ValueRef left, Condition.Op op, ValueRef right) {
		Condition c = new Condition();
		c.left = left;
		c.op = op;
		c.right = right;
		return c;
	}

	private static Step.Set set(String name, Step.Call call) {
		Step.Set s = new Step.Set();
		s.name = name;
		s.fromCall = true;
		s.call = call;
		return s;
	}

	private static Step.Set set(String name, ValueRef value) {
		Step.Set s = new Step.Set();
		s.name = name;
		s.value = value;
		return s;
	}

	private static Step.Call builtin(Builtin builtin, ValueRef... args) {
		Step.Call call = new Step.Call();
		call.builtin = true;
		call.function = builtin.key;
		call.args.addAll(List.of(args));
		return call;
	}

	private static Step.PlayByValue play(String folder, ValueRef value) {
		Step.PlayByValue s = new Step.PlayByValue();
		s.folder = folder;
		s.value = value;
		return s;
	}
}
