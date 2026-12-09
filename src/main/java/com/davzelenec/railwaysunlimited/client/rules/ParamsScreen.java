package com.davzelenec.railwaysunlimited.client.rules;

import java.util.function.Consumer;
import java.util.List;
import java.util.ArrayList;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Parameters of a function: a name, a default value (optional) and a type (text, number or list) each. */
class ParamsScreen extends EditorScreen {
	private final AnnouncementFunction function;
	private final boolean editable;

	private final Consumer<List<AnnouncementFunction.Param>> onDone;

	/** Works on a copy of the function's parameters; "Done" hands them to {@code onDone}. */
	ParamsScreen(Screen parent, AnnouncementFunction function, boolean editable,
		Consumer<List<AnnouncementFunction.Param>> onDone) {
		super(Component.translatable("railways_unlimited.rules.params"), parent);
		this.function = new AnnouncementFunction();
		this.function.params = new ArrayList<>(function.params);
		this.editable = editable;
		this.onDone = onDone;
	}

	@Override
	protected void done() {
		AnnouncementFunction.Param misplaced = function.requiredAfterOptional();
		if (misplaced != null) {
			EditorMessages.show(Component.translatable("railways_unlimited.rules.param_required_after_optional",
				misplaced.name()), true);
			return;
		}
		onDone.accept(function.params);
		super.done();
	}

	@Override
	protected void init() {
		super.init();
		// below the help text, however many lines it wraps to
		int y = top + 18 + font.wordWrapHeight(help(), W) + 8;
		for (int i = 0; i < function.params.size(); i++) {
			int index = i;
			AnnouncementFunction.Param p = function.params.get(i);
			EditBox name = new EditBox(font, left, y + 1, 96, 18, Component.empty());
			name.setMaxLength(RulesLimits.MAX_NAME);
			name.setFilter(text -> text.chars().allMatch(RulesLimits::nameChar));
			name.setValue(p.name());
			name.setResponder(text -> function.params.set(index, function.params.get(index).withName(text)));
			name.active = editable;
			addRenderableWidget(name);
			EditBox fallback = new EditBox(font, left + 100, y + 1, 84, 18, Component.empty());
			fallback.setMaxLength(RulesLimits.MAX_TEXT);
			fallback.setValue(p.fallback());
			fallback.setHint(Component.translatable("railways_unlimited.rules.param_default")
				.withStyle(ChatFormatting.DARK_GRAY));
			fallback.setTooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.param_default_help")));
			fallback.setResponder(text -> function.params.set(index,
				function.params.get(index).withFallback(text)));
			fallback.active = editable;
			addRenderableWidget(fallback);
			CycleButton<AnnouncementFunction.ParamType> type = CycleButton.<AnnouncementFunction.ParamType>builder(
					t -> Component.translatable("railways_unlimited.rules.param." + t.name().toLowerCase()))
				.withValues(AnnouncementFunction.ParamType.values())
				.withInitialValue(p.type())
				.displayOnlyValue()
				.create(left + 188, y, 74, 20, Component.empty(), (b, t) -> function.params.set(index,
					function.params.get(index).withType(t)));
			type.active = editable;
			addRenderableWidget(type);
			Button up = addRenderableWidget(Button.builder(Component.literal("↑"), b -> move(index, -1))
				.bounds(left + 265, y, 16, 20).build());
			up.active = editable && index > 0;
			Button down = addRenderableWidget(Button.builder(Component.literal("↓"), b -> move(index, 1))
				.bounds(left + 282, y, 16, 20).build());
			down.active = editable && index < function.params.size() - 1;
			Button delete = addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
				function.params.remove(index);
				rebuildWidgets();
			}).bounds(left + W - 19, y, 19, 20).build());
			delete.active = editable;
			y += 26;
		}
		Button add = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_param"),
			b -> {
				function.params.add(new AnnouncementFunction.Param("param" + (function.params.size() + 1),
					AnnouncementFunction.ParamType.TEXT));
				rebuildWidgets();
			}).bounds(left, y + 4, 140, 20).build());
		add.active = editable && function.params.size() < RulesLimits.MAX_PARAMS;
		addBackDone(editable);
	}

	/** Moves a parameter one place; calls pass values in order, so saving the function asks about its calls. */
	private void move(int index, int delta) {
		int to = index + delta;
		if (to < 0 || to >= function.params.size())
			return;
		function.params.add(to, function.params.remove(index));
		rebuildWidgets();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawWordWrap(font, help(), left, top + 18, W, 0xAAAAAA);
	}

	private static Component help() {
		return Component.translatable("railways_unlimited.rules.params_help");
	}
}
