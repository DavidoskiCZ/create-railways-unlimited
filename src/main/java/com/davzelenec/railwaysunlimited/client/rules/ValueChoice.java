package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * Picks a value: typed text, a game variable, or a variable of the announcement or function being edited (its
 * parameters included). A cycle button chooses which; for typed text an edit box appears next to it.
 */
final class ValueChoice {
	private record Option(ValueRef.Kind kind, String key, Component label) {}

	private ValueChoice() {}

	static void add(Consumer<AbstractWidget> adder, Font font, int x, int y, int width, ValueRef initial,
		List<String> locals, boolean allowText, Consumer<ValueRef> onChange) {
		List<Option> options = new ArrayList<>();
		if (allowText)
			options.add(new Option(ValueRef.Kind.LITERAL, "", Component.translatable("railways_unlimited.rules.text")));
		List<String> names = new ArrayList<>(locals);
		// a variable no longer set anywhere stays pickable, so opening the editor never changes the value
		if (initial.kind() == ValueRef.Kind.LOCAL && !names.contains(initial.text()))
			names.add(initial.text());
		for (String name : names)
			options.add(new Option(ValueRef.Kind.LOCAL, name, Component.literal("{" + name + "}")));
		for (Variable v : Variable.values())
			options.add(new Option(ValueRef.Kind.VARIABLE, v.key,
				Component.literal("[").append(Component.translatable(v.translationKey())).append("]")));

		Option current = options.getFirst();
		for (Option o : options)
			if (o.kind == initial.kind() && (o.kind == ValueRef.Kind.LITERAL || o.key.equals(initial.text())))
				current = o;

		int buttonWidth = allowText ? width * 9 / 20 : width;
		EditBox box = new EditBox(font, x + buttonWidth + 4, y + 1, width - buttonWidth - 4, 18, Component.empty());
		box.setMaxLength(RulesLimits.MAX_TEXT);
		box.setValue(initial.kind() == ValueRef.Kind.LITERAL ? initial.text() : "");
		box.visible = current.kind == ValueRef.Kind.LITERAL;
		box.setResponder(text -> onChange.accept(ValueRef.literal(text)));

		CycleButton<Option> button = CycleButton.<Option>builder(Option::label)
			.withValues(options)
			.withInitialValue(current)
			.displayOnlyValue()
			.create(x, y, buttonWidth, 20, Component.empty(), (b, o) -> {
				box.visible = o.kind == ValueRef.Kind.LITERAL;
				onChange.accept(switch (o.kind) {
					case LITERAL -> ValueRef.literal(box.getValue());
					case VARIABLE -> new ValueRef(ValueRef.Kind.VARIABLE, o.key);
					case LOCAL -> ValueRef.local(o.key);
				});
			});
		adder.accept(button);
		if (allowText)
			adder.accept(box);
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
