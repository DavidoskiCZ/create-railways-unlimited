package com.davzelenec.railwaysunlimited.client.rules;

import java.util.Map;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Example values used when trying a rule in the editor, until real trains provide them. */
class ExamplesScreen extends EditorScreen {
	private final Map<Variable, String> values = ClientExamples.copy();

	ExamplesScreen(Screen parent) {
		super(Component.translatable("railways_unlimited.rules.examples_title"), parent);
	}

	@Override
	protected void done() {
		ClientExamples.setAll(values);
		super.done();
	}

	@Override
	protected void init() {
		super.init();
		Variable[] all = Variable.values();
		for (int i = 0; i < all.length; i++) {
			Variable v = all[i];
			EditBox box = new EditBox(font, column(i) + LABEL, row(i), COLUMN - LABEL - 6, 18, Component.empty());
			box.setMaxLength(RulesLimits.MAX_TEXT);
			box.setValue(values.getOrDefault(v, ""));
			box.setResponder(text -> values.put(v, text));
			addRenderableWidget(box);
		}
		addBackDone(true);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.examples_help"), left, top + 18, W,
			0xAAAAAA);
		Variable[] all = Variable.values();
		for (int i = 0; i < all.length; i++)
			graphics.drawString(font, Component.translatable(all[i].translationKey()), column(i), row(i) + 5, 0xFFFFFF);
	}

	/** Two columns, so the list fits. */
	private static final int COLUMN = W / 2, LABEL = 72, ROW = 22;

	private int column(int i) {
		return left + i / rows() * COLUMN;
	}

	private int row(int i) {
		return top + 50 + i % rows() * ROW;
	}

	private static int rows() {
		return (Variable.values().length + 1) / 2;
	}
}
