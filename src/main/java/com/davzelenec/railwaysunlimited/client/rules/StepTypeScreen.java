package com.davzelenec.railwaysunlimited.client.rules;

import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Chooses what kind of step to add. */
class StepTypeScreen extends EditorScreen {
	private final Consumer<Step.Type> onPick;

	StepTypeScreen(Screen parent, Consumer<Step.Type> onPick) {
		super(Component.translatable("railways_unlimited.rules.add_step_title"), parent);
		this.onPick = onPick;
	}

	@Override
	protected void init() {
		super.init();
		int y = height / 2 - 70;
		for (Step.Type type : Step.Type.values()) {
			String key = "railways_unlimited.rules.step." + type.name().toLowerCase();
			addRenderableWidget(Button.builder(Component.translatable(key), b -> {
					minecraft.setScreen(parent);
					onPick.accept(type);
				})
				.bounds(width / 2 - 110, y, 220, 20)
				.tooltip(Tooltip.create(Component.translatable(key + ".tooltip")))
				.build());
			y += 24;
		}
		addRenderableWidget(Button.builder(back(), b -> onClose())
			.bounds(width / 2 - 60, y + 8, 120, 20).build());
	}
}
