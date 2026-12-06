package com.davzelenec.railwaysunlimited.client.rules;

import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import java.util.function.Consumer;
import java.util.List;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Condition;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Conditions that must all hold: "[train name] starts with „R“". */
class ConditionsScreen extends EditorScreen {
	private static final int ROW = 24;
	private final List<Condition> conditions;
	private final List<AnnouncementFunction.Param> params;
	private final boolean editable;
	private final Consumer<List<Condition>> onDone;

	/** Works on a copy of {@code conditions}; "Done" hands the copy to {@code onDone}. */
	ConditionsScreen(Screen parent, List<Condition> conditions, List<AnnouncementFunction.Param> params,
		boolean editable, Consumer<List<Condition>> onDone) {
		super(Component.translatable("railways_unlimited.rules.conditions"), parent);
		this.conditions = Step.copyConditions(conditions);
		this.params = params;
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
		int y = top + 30;
		for (int i = 0; i < conditions.size(); i++) {
			Condition c = conditions.get(i);
			int rowY = y + i * ROW;
			ValueChoice.add(this::addRenderableWidget, font, left, rowY, 100, c.left, params, false,
				value -> c.left = value);
			CycleButton<Condition.Op> op = CycleButton.<Condition.Op>builder(o -> Component.translatable(
					o.translationKey()))
				.withValues(Condition.Op.values())
				.withInitialValue(c.op)
				.displayOnlyValue()
				.create(left + 104, rowY, 70, 20, Component.empty(), (b, o) -> c.op = o);
			op.active = editable;
			addRenderableWidget(op);
			ValueChoice.add(this::addRenderableWidget, font, left + 178, rowY, W - 178 - 24, c.right, params, true,
				value -> c.right = value);
			int index = i;
			Button delete = addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
				conditions.remove(index);
				rebuildWidgets();
			}).bounds(left + W - 20, rowY, 20, 20).build());
			delete.active = editable;
		}
		Button add = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_condition"),
			b -> {
				conditions.add(new Condition());
				rebuildWidgets();
			}).bounds(left, y + conditions.size() * ROW + 4, 140, 20).build());
		add.active = editable && conditions.size() < RulesLimits.MAX_CONDITIONS;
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
