package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A question with a few answers, one button each. Escape goes back to {@code parent} and does nothing else. */
class ChoiceScreen extends EditorScreen {
	record Choice(Component label, Runnable action) {}

	private final Component message;
	private final List<Choice> choices;
	private int messageBottom;

	ChoiceScreen(Screen parent, Component title, Component message, List<Choice> choices) {
		super(title, parent);
		this.message = message;
		this.choices = choices;
	}

	static Choice choice(String key, Runnable action) {
		return new Choice(Component.translatable(key), action);
	}

	@Override
	protected void init() {
		super.init();
		int y = Math.max(top + 30, height / 2 - 30);
		messageBottom = y;
		y += font.wordWrapHeight(message, W) + 12;
		int w = 200;
		for (Choice choice : choices) {
			addRenderableWidget(Button.builder(choice.label(), b -> choice.action().run())
				.bounds(width / 2 - w / 2, y, w, 20).build());
			y += 24;
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int y = messageBottom;
		for (var line : font.split(message, W)) {
			graphics.drawCenteredString(font, line, width / 2, y, 0xFFFFFF);
			y += 9;
		}
	}
}
