package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Chooses what kind of step to add: sounds on the left, code on the right. */
class StepTypeScreen extends EditorScreen {
	private static final Step.Type[] SOUND = { Step.Type.PLAY_FILE, Step.Type.PLAY_BY_VALUE, Step.Type.PAUSE,
		Step.Type.CALL };
	private static final Step.Type[] CODE = { Step.Type.SET, Step.Type.IF, Step.Type.FOR_EACH, Step.Type.REPEAT,
		Step.Type.BREAK, Step.Type.RETURN };
	private final boolean blocks;
	private final boolean inFunction;
	private final Consumer<Step.Type> onPick;

	/** {@code blocks}: blocks ("if", loops) may still be nested here. */
	StepTypeScreen(Screen parent, boolean blocks, boolean inFunction, Consumer<Step.Type> onPick) {
		super(Component.translatable("railways_unlimited.rules.add_step_title"), parent);
		this.blocks = blocks;
		this.inFunction = inFunction;
		this.onPick = onPick;
	}

	static String key(Step.Type type, boolean inFunction) {
		if (type == Step.Type.RETURN && !inFunction)
			return "railways_unlimited.rules.step.stop";
		return "railways_unlimited.rules.step." + type.name().toLowerCase();
	}

	@Override
	protected void init() {
		super.init();
		int y = top + 40;
		column(SOUND, left, y);
		column(CODE, left + W / 2 + 4, y);
		addRenderableWidget(Button.builder(back(), b -> onClose())
			.bounds(width / 2 - 60, y + CODE.length * 24 + 12, 120, 20).build());
	}

	private void column(Step.Type[] types, int x, int y) {
		List<Step.Type> list = new ArrayList<>(List.of(types));
		for (Step.Type type : list) {
			String key = key(type, inFunction);
			// the pause step also makes overlaps (a negative length): its button says so
			String label = type == Step.Type.PAUSE ? key + ".button" : key;
			Button button = addRenderableWidget(Button.builder(Component.translatable(label), b -> {
					minecraft.setScreen(parent);
					onPick.accept(type);
				})
				.bounds(x, y, W / 2 - 4, 20)
				.tooltip(Tooltip.create(Component.translatable(key + ".tooltip")))
				.build());
			button.active = blocks || Step.create(type).bodies().isEmpty();
			y += 24;
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.step_group.sound"), left,
			top + 28, 0xAAAAAA);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.step_group.code"),
			left + W / 2 + 4, top + 28, 0xAAAAAA);
	}
}
