package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;
import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.speaker.rules.Condition;
import com.davzelenec.railwaysunlimited.speaker.rules.Conditions;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Conditions of which all (or at least one) must hold: "[train name] starts with „R“". */
class ConditionsScreen extends EditorScreen {
	private static final int ROW = 24;
	private final Conditions conditions;
	private final List<String> locals;
	private final boolean editable;
	private final Consumer<Conditions> onDone;

	/** Works on a copy of {@code conditions}; "Done" hands the copy to {@code onDone}. */
	ConditionsScreen(Screen parent, Conditions conditions, List<String> locals, boolean editable,
		Consumer<Conditions> onDone) {
		super(Component.translatable("railways_unlimited.rules.conditions"), parent);
		this.conditions = conditions.copy();
		this.locals = locals;
		this.editable = editable;
		this.onDone = onDone;
	}

	@Override
	protected void done() {
		onDone.accept(conditions);
		super.done();
	}

	@Override
	protected void init() {
		super.init();
		addRenderableWidget(CycleButton.<Boolean>builder(any -> Component.translatable(any
				? "railways_unlimited.rules.match_any" : "railways_unlimited.rules.match_all"))
			.withValues(false, true)
			.withInitialValue(conditions.any)
			.displayOnlyValue()
			.create(left, top + 18, W, 20, Component.empty(), (b, any) -> conditions.any = any));
		int y = top + 44;
		List<Condition> list = conditions.list;
		for (int i = 0; i < list.size(); i++) {
			Condition c = list.get(i);
			int rowY = y + i * ROW;
			ValueChoice.add(this::addRenderableWidget, font, left, rowY, 100, c.left, locals, false,
				value -> c.left = value);
			CycleButton<Condition.Op> op = CycleButton.<Condition.Op>builder(o -> Component.translatable(
					o.translationKey()))
				.withValues(Condition.Op.values())
				.withInitialValue(c.op)
				.displayOnlyValue()
				.create(left + 104, rowY, 70, 20, Component.empty(), (b, o) -> {
					boolean changed = o.unary != c.op.unary;
					c.op = o;
					if (changed)
						rebuildWidgets();
				});
			addRenderableWidget(op);
			if (!c.op.unary)
				ValueChoice.add(this::addRenderableWidget, font, left + 178, rowY, W - 178 - 24, c.right, locals,
					true, value -> c.right = value);
			int index = i;
			addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
				list.remove(index);
				rebuildWidgets();
			}).bounds(left + W - 20, rowY, 20, 20).build());
		}
		Button add = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_condition"),
			b -> {
				list.add(new Condition());
				rebuildWidgets();
			}).bounds(left, y + list.size() * ROW + 4, 140, 20).build());
		add.active = list.size() < RulesLimits.MAX_CONDITIONS;
		addBackDone(editable);
		lock(editable);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.conditions_help"), left,
			height - 70, W, 0x888888);
	}
}
