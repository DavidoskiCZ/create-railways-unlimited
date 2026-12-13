package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Condition;
import com.davzelenec.railwaysunlimited.speaker.rules.Conditions;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;
import com.davzelenec.railwaysunlimited.speaker.rules.Value;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The code-like lines shown for rules, steps, conditions and values in the editor. */
final class RuleText {
	static final int PLAY = 0xFFFFFF;
	static final int PAUSE = 0xAAAAAA;
	static final int FLOW = 0xF7CB6C;
	static final int SET = 0x9FE59F;
	static final int MUTED = 0x777777;
	/** A call of a function that is gone, or with more values than it has parameters. */
	static final int PROBLEM = 0xFF6B6B;
	/** Uses a deprecated built-in function or game value: works, but has a replacement. */
	static final int DEPRECATED = 0xFFA040;

	private RuleText() {}

	static Component value(ValueRef ref) {
		return switch (ref.kind()) {
			case LITERAL -> Component.literal(Value.quote(ref.text()));
			case VARIABLE -> {
				Variable v = Variable.byKey(ref.text());
				yield Component.literal("[" + (v != null && v.deprecated() ? "⚠ " : "")).append(v == null
					? Component.literal("?") : Component.translatable(v.translationKey())).append("]");
			}
			case LOCAL -> Component.literal("{" + ref.text() + "}");
		};
	}

	static Component condition(Condition c) {
		MutableComponent text = Component.empty().append(value(c.left)).append(" ")
			.append(Component.translatable(c.op.translationKey()));
		return c.op.unary ? text : text.append(" ").append(value(c.right));
	}

	static Component conditions(Conditions conditions) {
		if (conditions.isEmpty())
			return Component.translatable("railways_unlimited.rules.always");
		MutableComponent text = Component.empty();
		for (int i = 0; i < conditions.list.size(); i++) {
			if (i > 0)
				text.append(Component.translatable(conditions.any ? "railways_unlimited.rules.or"
					: "railways_unlimited.rules.and"));
			text.append(condition(conditions.list.get(i)));
		}
		return text;
	}

	static Component trigger(Trigger t) {
		MutableComponent text = Component.translatable(t.type.translationKey());
		if (t.type.hasAmount())
			text.append(" (").append(Component.translatable(t.unit == Trigger.Unit.BLOCKS
				? "railways_unlimited.rules.blocks" : "railways_unlimited.rules.seconds", t.amount)).append(")");
		return text;
	}

	static Component rule(Rule rule, int index) {
		MutableComponent text = Component.literal((index + 1) + ". ").append(trigger(rule.trigger));
		if (!rule.conditions.isEmpty())
			text.append(Component.translatable("railways_unlimited.rules.if_short")).append(conditions(rule.conditions));
		return text;
	}

	static Component call(Step.Call call) {
		boolean warn = FunctionView.problem(call) != null || FunctionView.deprecation(call) != null;
		MutableComponent text = Component.literal((warn ? "⚠ " : "") + "ƒ "
			+ FunctionView.callName(call) + "(");
		AnnouncementFunction f = AnnouncementFunction.find(ClientFunctions.functions(), call);
		// a shared function: its parameters in their order now, with what the call hands them
		List<ValueRef> args = new java.util.ArrayList<>();
		int extra = 0; // values beyond the function's parameters: shown, in red, as the call really passes them
		if (f != null) {
			int last = call.args.size();
			while (last > f.params.size() && isEmpty(call.args.get(last - 1)))
				last--;
			if (last <= f.params.size()) {
				// optional parameters at the end the call passes nothing to are left out, like in code
				last = f.params.size();
				while (last > 0 && passesNothing(call, f, last - 1))
					last--;
			}
			for (int i = 0; i < Math.min(last, f.params.size()); i++)
				args.add(f.argFor(call, i));
			for (int i = f.params.size(); i < last; i++)
				args.add(call.args.get(i));
			extra = Math.max(0, last - f.params.size());
		} else
			args.addAll(call.args);
		for (int i = 0; i < args.size(); i++) {
			if (i > 0)
				text.append(", ");
			Component arg = value(args.get(i));
			text.append(i >= args.size() - extra ? arg.copy().withStyle(s -> s.withColor(PROBLEM).withStrikethrough(true))
				: arg);
		}
		return text.append(")");
	}

	private static boolean isEmpty(ValueRef arg) {
		return arg.kind() == ValueRef.Kind.LITERAL && arg.text().isEmpty();
	}

	private static boolean passesNothing(Step.Call call, AnnouncementFunction f, int index) {
		ValueRef arg = index < call.args.size() ? call.args.get(index) : null;
		return !f.params.get(index).fallback().isEmpty()
			&& (arg == null || arg.kind() == ValueRef.Kind.LITERAL && arg.text().isEmpty());
	}

	/** The call inside a step, if it has one. */
	@org.jetbrains.annotations.Nullable
	static Step.Call callOf(Step step) {
		return step instanceof Step.Call c ? c : step instanceof Step.Set s && s.fromCall ? s.call : null;
	}

	/** The line of a step; for a block its first line ("if ...:"). */
	static Component step(Step step) {
		return switch (step) {
			case Step.PlayFile s -> Component.literal("▶ ").append(s.path.isEmpty()
				? Component.translatable("railways_unlimited.rules.no_file") : Component.literal(s.path));
			case Step.PlayByValue s -> Component.literal("▶ " + (s.folder.isEmpty() ? "" : s.folder + " + "))
				.append(value(s.value));
			case Step.Pause s when s.preset == Step.Pause.Preset.CUSTOM && s.millis < 0 ->
				Component.literal("⏩ ").append(Component.translatable("railways_unlimited.rules.overlap_ms", -s.millis));
			case Step.Pause s -> Component.literal("⏸ ").append(s.preset == Step.Pause.Preset.CUSTOM
				? Component.translatable("railways_unlimited.rules.pause_ms", s.millis)
				: Component.translatable("railways_unlimited.rules.pause." + s.preset.name().toLowerCase()));
			case Step.Set s -> Component.literal("{" + s.name + "} = ").append(s.fromCall ? call(s.call)
				: value(s.value));
			case Step.If s -> Component.translatable("railways_unlimited.rules.code.if",
				conditions(s.branches.getFirst().conditions));
			case Step.ForEach s -> s.index.isEmpty()
				? Component.translatable("railways_unlimited.rules.code.for_each", "{" + s.item + "}", value(s.list))
				: Component.translatable("railways_unlimited.rules.code.for_each_index", "{" + s.item + "}",
					value(s.list), "{" + s.index + "}");
			case Step.Repeat s -> s.index.isEmpty()
				? Component.translatable("railways_unlimited.rules.code.repeat", value(s.count))
				: Component.translatable("railways_unlimited.rules.code.repeat_index", value(s.count),
					"{" + s.index + "}");
			case Step.Break s -> Component.translatable("railways_unlimited.rules.code.break");
			case Step.Call s -> call(s);
			case Step.Return s -> s.value.kind() == ValueRef.Kind.LITERAL && s.value.text().isEmpty()
				? Component.translatable("railways_unlimited.rules.code.return_nothing")
				: Component.translatable("railways_unlimited.rules.code.return", value(s.value));
		};
	}

	static Component elseIf(Step.If.Branch branch) {
		return Component.translatable("railways_unlimited.rules.code.else_if", conditions(branch.conditions));
	}

	static Component function(AnnouncementFunction f) {
		StringBuilder sb = new StringBuilder(f.name.isEmpty() ? "?" : f.name).append("(");
		for (int i = 0; i < f.params.size(); i++) {
			if (i > 0)
				sb.append(", ");
			sb.append(AnnouncementFunction.paramText(f.params.get(i)));
		}
		return Component.literal(sb.append(")").toString());
	}

	/** What to say about a deprecated game value; null when it is not deprecated. */
	@org.jetbrains.annotations.Nullable
	static Component deprecation(Variable v) {
		if (!v.deprecated())
			return null;
		Variable instead = v.replacement();
		return instead == null ? Component.translatable("railways_unlimited.rules.deprecated",
			Component.translatable(v.translationKey())) : Component.translatable("railways_unlimited.rules.deprecated_use",
			Component.translatable(v.translationKey()), Component.translatable(instead.translationKey()));
	}

	/**
	 * What is wrong with a step itself (not the blocks inside it), for a warning: a call of a missing function, or
	 * values for removed parameters, else a deprecated function or game value. Null when nothing is.
	 */
	@org.jetbrains.annotations.Nullable
	static Component warning(Step step) {
		Step.Call call = callOf(step);
		Component problem = call == null ? null : FunctionView.problem(call);
		if (problem != null)
			return problem;
		Component deprecation = call == null ? null : FunctionView.deprecation(call);
		if (deprecation != null)
			return deprecation;
		for (ValueRef ref : values(step)) {
			Variable v = ref.kind() == ValueRef.Kind.VARIABLE ? Variable.byKey(ref.text()) : null;
			if (v != null && v.deprecated())
				return deprecation(v);
		}
		return null;
	}

	/** The values a step uses itself (conditions and call arguments included, blocks inside not). */
	static List<ValueRef> values(Step step) {
		List<ValueRef> refs = new java.util.ArrayList<>();
		Step.Call call = callOf(step);
		if (call != null)
			refs.addAll(call.args);
		switch (step) {
			case Step.PlayByValue s -> refs.add(s.value);
			case Step.Set s -> {
				if (!s.fromCall)
					refs.add(s.value);
			}
			case Step.If s -> {
				for (Step.If.Branch b : s.branches)
					for (Condition c : b.conditions.list) {
						refs.add(c.left);
						refs.add(c.right);
					}
			}
			case Step.ForEach s -> refs.add(s.list);
			case Step.Repeat s -> refs.add(s.count);
			case Step.Return s -> refs.add(s.value);
			default -> {}
		}
		return refs;
	}

	static int color(Step step) {
		Step.Call call = callOf(step);
		if (call != null && FunctionView.problem(call) != null)
			return PROBLEM;
		if (warning(step) != null)
			return DEPRECATED;
		return switch (step) {
			case Step.PlayFile s -> PLAY;
			case Step.PlayByValue s -> PLAY;
			case Step.Pause s -> PAUSE;
			case Step.Set s -> SET;
			case Step.If s -> FLOW;
			case Step.ForEach s -> FLOW;
			case Step.Repeat s -> FLOW;
			case Step.Break s -> FLOW;
			case Step.Return s -> FLOW;
			case Step.Call s -> s.builtin ? FunctionView.BUILTIN_COLOR : FunctionView.USER_COLOR;
		};
	}

	/** Lines of steps as code, indented, for previews. */
	static void lines(List<Step> steps, int depth, List<StepTree.Line> out) {
		for (StepTree.Row row : StepTree.flatten(steps))
			out.add(new StepTree.Line(depth + row.depth, row.text(), row.color()));
	}
}
