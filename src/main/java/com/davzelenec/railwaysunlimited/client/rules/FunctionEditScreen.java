package com.davzelenec.railwaysunlimited.client.rules;

import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.ChatFormatting;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A function: its name and parameters above, its steps below. */
class FunctionEditScreen extends StepListScreen {
	private final AnnouncementFunction function;

	private final Consumer<AnnouncementFunction> onDone;

	/** Edits a copy of {@code original}; "Done" hands the copy to {@code onDone}. */
	FunctionEditScreen(Screen parent, AnnouncementFunction original, boolean editable,
		Consumer<AnnouncementFunction> onDone) {
		this(parent, original.copy(), editable, onDone, true);
	}

	private FunctionEditScreen(Screen parent, AnnouncementFunction function, boolean editable,
		Consumer<AnnouncementFunction> onDone, boolean copied) {
		super(Component.translatable("railways_unlimited.rules.function_title"), parent, function.body,
			function.params, true, editable, null);
		this.function = function;
		this.onDone = onDone;
	}

	@Override
	protected void done() {
		if (!RulesLimits.validName(function.name)) {
			EditorMessages.show(Component.translatable("railways_unlimited.rules.name_invalid"), true);
			return;
		}
		onDone.accept(function);
		super.done();
	}

	@Override
	protected int headerHeight() {
		return 60;
	}

	@Override
	protected void initHeader(int y) {
		EditBox name = new EditBox(font, left + 60, y + 1, W / 2 - 64, 18, Component.empty());
		name.setMaxLength(RulesLimits.MAX_NAME);
		name.setFilter(text -> text.chars().allMatch(RulesLimits::nameChar));
		name.setValue(function.name);
		name.setResponder(text -> function.name = text);
		name.active = editable;
		addRenderableWidget(name);
		EditBox description = new EditBox(font, left + 60, y + 25, W - 60, 18, Component.empty());
		description.setMaxLength(RulesLimits.MAX_TEXT);
		description.setHint(Component.translatable("railways_unlimited.rules.description_hint")
			.withStyle(ChatFormatting.DARK_GRAY));
		description.setValue(function.description);
		description.setResponder(text -> function.description = text);
		description.active = editable;
		addRenderableWidget(description);
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.params_button",
				function.params.size()),
			b -> minecraft.setScreen(new ParamsScreen(this, function, editable, params -> {
				// the step editors hold this list: change it, do not replace it
				function.params.clear();
				function.params.addAll(params);
			})))
			.bounds(left + W / 2 + 2, y, W / 2 - 2, 20).build());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.name"), left, top + 22, 0xFFFFFF);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.description"), left, top + 46,
			0xFFFFFF);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.steps"), left, top + 16 + 52,
			0xAAAAAA);
	}
}
