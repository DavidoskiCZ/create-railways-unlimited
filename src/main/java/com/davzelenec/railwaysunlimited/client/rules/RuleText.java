package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Condition;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The one-line "pseudocode" shown for rules, steps, conditions and values in the editor. */
final class RuleText {
	private RuleText() {}

	static Component value(ValueRef ref) {
		return switch (ref.kind()) {
			case LITERAL -> Component.literal("„" + ref.text() + "“");
			case VARIABLE -> {
				Variable v = Variable.byKey(ref.text());
				yield Component.literal("[").append(v == null ? Component.literal("?") : Component.translatable(
					v.translationKey())).append("]");
			}
			case PARAMETER -> Component.literal("{" + ref.text() + "}");
		};
	}

	static Component condition(Condition c) {
		return Component.empty().append(value(c.left)).append(" ")
			.append(Component.translatable(c.op.translationKey())).append(" ").append(value(c.right));
	}

	static Component conditions(List<Condition> conditions) {
		MutableComponent text = Component.empty();
		for (int i = 0; i < conditions.size(); i++) {
			if (i > 0)
				text.append(Component.translatable("railways_unlimited.rules.and"));
			text.append(condition(conditions.get(i)));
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

	static Component step(Step step) {
		return switch (step) {
			case Step.PlayFile s -> Component.literal("▶ ").append(s.path.isEmpty()
				? Component.translatable("railways_unlimited.rules.no_file") : Component.literal(s.path));
			case Step.PlayByValue s -> Component.literal("▶ " + (s.folder.isEmpty() ? "" : s.folder + " + "))
				.append(value(s.value)).append(s.split
					? Component.literal(" ").append(Component.translatable("railways_unlimited.rules.split_short"))
					: Component.empty());
			case Step.Pause s -> Component.literal("⏸ ").append(s.preset == Step.Pause.Preset.CUSTOM
				? Component.translatable("railways_unlimited.rules.pause_ms", s.millis)
				: Component.translatable("railways_unlimited.rules.pause." + s.preset.name().toLowerCase()));
			case Step.If s -> Component.translatable("railways_unlimited.rules.if_step", conditions(s.conditions),
				s.then.size(), s.otherwise.size());
			case Step.Call s -> {
				MutableComponent text = Component.literal("ƒ " + (s.function.isEmpty() ? "?" : s.function) + "(");
				for (int i = 0; i < s.args.size(); i++) {
					if (i > 0)
						text.append(", ");
					text.append(value(s.args.get(i)));
				}
				yield text.append(")");
			}
		};
	}

	static Component function(AnnouncementFunction f) {
		StringBuilder sb = new StringBuilder(f.name.isEmpty() ? "?" : f.name).append("(");
		for (int i = 0; i < f.params.size(); i++) {
			if (i > 0)
				sb.append(", ");
			sb.append(f.params.get(i).name());
		}
		return Component.literal(sb.append(")").toString());
	}

	static int color(Step step) {
		return switch (step.type()) {
			case PLAY_FILE, PLAY_BY_VALUE -> 0xFFFFFF;
			case PAUSE -> 0xAAAAAA;
			case IF -> 0xF7CB6C;
			case CALL -> 0x8FD3FF;
		};
	}
}
