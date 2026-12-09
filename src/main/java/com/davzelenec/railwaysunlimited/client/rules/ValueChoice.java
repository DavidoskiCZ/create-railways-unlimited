package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Picks a value: typed text, a game variable, or a variable of the announcement or function being edited (its
 * parameters included). A button opens {@link ValuePickerScreen} to choose which; for typed text an edit box appears
 * next to it.
 */
final class ValueChoice {
	enum Group {
		TEXT("text"),
		LOCALS("locals"),
		GAME("game");

		private final String key;

		Group(String key) {
			this.key = key;
		}

		String translationKey() {
			return "railways_unlimited.rules.value_group." + key;
		}
	}

	record Option(ValueRef.Kind kind, String key, Component label, Group group, @Nullable Variable variable) {
		int color() {
			return switch (kind) {
				case LITERAL -> 0xFFFFFF;
				case LOCAL -> RuleText.SET;
				case VARIABLE -> 0xFFD27F;
			};
		}

		Component description() {
			Component text = Component.translatable(switch (kind) {
				case LITERAL -> "railways_unlimited.rules.value.text.description";
				case LOCAL -> "railways_unlimited.rules.value.local.description";
				case VARIABLE -> variable == null ? "railways_unlimited.rules.no_description"
					: variable.translationKey() + ".description";
			});
			Component deprecation = variable == null ? null : RuleText.deprecation(variable);
			return deprecation == null ? text : Component.empty().append(deprecation).append("\n").append(text);
		}

		boolean same(Option other) {
			return kind == other.kind && (kind == ValueRef.Kind.LITERAL || key.equals(other.key));
		}

		ValueRef ref(String text) {
			return switch (kind) {
				case LITERAL -> ValueRef.literal(text);
				case VARIABLE -> new ValueRef(ValueRef.Kind.VARIABLE, key);
				case LOCAL -> ValueRef.local(key);
			};
		}
	}

	private ValueChoice() {}

	static void add(Consumer<AbstractWidget> adder, Font font, int x, int y, int width, ValueRef initial,
		List<String> locals, boolean allowText, Consumer<ValueRef> onChange) {
		List<Option> options = new ArrayList<>();
		if (allowText)
			options.add(new Option(ValueRef.Kind.LITERAL, "", Component.translatable("railways_unlimited.rules.text"),
				Group.TEXT, null));
		List<String> names = new ArrayList<>(locals);
		// a variable no longer set anywhere stays pickable, so opening the editor never changes the value
		if (initial.kind() == ValueRef.Kind.LOCAL && !names.contains(initial.text()))
			names.add(initial.text());
		for (String name : names)
			options.add(new Option(ValueRef.Kind.LOCAL, name, Component.literal("{" + name + "}"), Group.LOCALS,
				null));
		for (Variable v : Variable.values())
			if (!v.deprecated() || initial.kind() == ValueRef.Kind.VARIABLE && Variable.byKey(initial.text()) == v)
				options.add(new Option(ValueRef.Kind.VARIABLE, v.key,
					Component.literal("[").append(Component.translatable(v.translationKey())).append("]"), Group.GAME,
					v));

		Option initialOption = options.getFirst();
		Variable known = initial.kind() == ValueRef.Kind.VARIABLE ? Variable.byKey(initial.text()) : null;
		Option probe = new Option(initial.kind(), known != null ? known.key : initial.text(), Component.empty(),
			Group.TEXT, null); // a renamed key finds its value
		for (Option o : options)
			if (o.same(probe))
				initialOption = o;
		Option current = initialOption;

		int buttonWidth = allowText ? width * 9 / 20 : width;
		EditBox box = new EditBox(font, x + buttonWidth + 4, y + 1, width - buttonWidth - 4, 18, Component.empty());
		box.setMaxLength(RulesLimits.MAX_TEXT);
		box.setValue(initial.kind() == ValueRef.Kind.LITERAL ? initial.text() : "");
		box.visible = current.kind == ValueRef.Kind.LITERAL;
		spaceHint(box, box.getValue());
		box.setResponder(text -> {
			spaceHint(box, text);
			onChange.accept(ValueRef.literal(text));
		});

		Component label = Component.literal(font.plainSubstrByWidth(current.label().getString(), buttonWidth - 8))
			.withColor(current.color());
		Button button = Button.builder(label, b -> {
			Minecraft mc = Minecraft.getInstance();
			Screen parent = mc.screen;
			// the parent rebuilds its widgets from the changed value when it is shown again
			mc.setScreen(new ValuePickerScreen(parent, options, current, o -> {
				if (!o.same(current))
					onChange.accept(o.ref(""));
			}));
		}).bounds(x, y, buttonWidth, 20).tooltip(Tooltip.create(current.description())).build();
		adder.accept(button);
		if (allowText)
			adder.accept(box);
	}

	/** A text of only spaces can't be seen: "(space)" shows after it. */
	private static void spaceHint(EditBox box, String text) {
		box.setSuggestion(!text.isEmpty() && text.isBlank()
			? " " + Component.translatable("railways_unlimited.rules.space").getString() : null);
	}

	/** An edit box for a variable name: letters, digits and '_' only. */
	static EditBox nameBox(Font font, int x, int y, int width, String value, Consumer<String> onChange) {
		EditBox box = new EditBox(font, x, y, width, 18, Component.empty());
		box.setMaxLength(RulesLimits.MAX_NAME);
		box.setFilter(text -> text.chars().allMatch(RulesLimits::nameChar));
		box.setValue(value);
		box.setResponder(onChange);
		return box;
	}
}
