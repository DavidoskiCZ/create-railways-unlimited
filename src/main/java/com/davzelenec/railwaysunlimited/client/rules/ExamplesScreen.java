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
		int y = top + 50;
		for (Variable v : Variable.values()) {
			EditBox box = new EditBox(font, left + 130, y, W - 130, 18, Component.empty());
			box.setMaxLength(RulesLimits.MAX_TEXT);
			box.setValue(values.getOrDefault(v, ""));
			box.setResponder(text -> values.put(v, text));
			addRenderableWidget(box);
			y += 24;
		}
		addBackDone(true);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.examples_help"), left, top + 18, W,
			0xAAAAAA);
		int y = top + 55;
		for (Variable v : Variable.values()) {
			graphics.drawString(font, Component.translatable(v.translationKey()), left, y, 0xFFFFFF);
			y += 24;
		}
	}
}
