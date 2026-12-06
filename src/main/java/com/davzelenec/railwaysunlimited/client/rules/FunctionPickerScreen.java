package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Picks a shared function: a searchable list, and the chosen one's description, parameters and steps beside it. */
class FunctionPickerScreen extends EditorScreen {
	private static final int LIST_W = 120;
	private final BiConsumer<FunctionPickerScreen, AnnouncementFunction> onChoose;
	@Nullable
	private AnnouncementFunction selected;
	private EditBox search;
	private FunctionList list;
	private Button chooseButton;

	/** {@code onChoose} gets this screen (to come back to) and the function; it decides where to go next. */
	FunctionPickerScreen(Screen parent, String current, boolean editable,
		BiConsumer<FunctionPickerScreen, AnnouncementFunction> onChoose) {
		super(Component.translatable("railways_unlimited.rules.pick_function"), parent);
		this.onChoose = onChoose;
		for (AnnouncementFunction f : ClientFunctions.functions())
			if (f.name.equals(current))
				selected = f;
	}

	@Override
	protected void init() {
		super.init();
		String query = search == null ? "" : search.getValue();
		search = new EditBox(font, left, top + 16, W, 18, Component.translatable("railways_unlimited.sounds.search"));
		search.setHint(Component.translatable("railways_unlimited.sounds.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(query);
		search.setResponder(text -> list.fill());
		addRenderableWidget(search);
		list = addRenderableWidget(new FunctionList(minecraft, LIST_W, height - 40 - (top + 40), top + 40));
		list.fill();
		addRenderableWidget(Button.builder(back(), b -> onClose())
			.bounds(width / 2 - 122, height - 30, 120, 20).build());
		chooseButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.choose"),
			b -> choose()).bounds(width / 2 + 2, height - 30, 120, 20).build());
		chooseButton.active = selected != null;
		setInitialFocus(search);
	}

	private void choose() {
		if (selected != null)
			onChoose.accept(this, selected);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int x = left + LIST_W + 8;
		int w = W - LIST_W - 8;
		int y = top + 42;
		int bottom = height - 40;
		if (ClientFunctions.functions().isEmpty()) {
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.no_functions"), x, y, w,
				0xAAAAAA);
			return;
		}
		if (selected == null) {
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.pick_function_help"), x, y,
				w, 0x888888);
			return;
		}
		Component signature = Component.literal("ƒ ").append(RuleText.function(selected));
		graphics.drawWordWrap(font, signature, x, y, w, 0x8FD3FF);
		y += font.wordWrapHeight(signature, w) + 6;
		Component description = selected.description.isEmpty()
			? Component.translatable("railways_unlimited.rules.no_description").withStyle(ChatFormatting.ITALIC)
			: Component.literal(selected.description);
		graphics.drawWordWrap(font, description, x, y, w, selected.description.isEmpty() ? 0x777777 : 0xFFFFFF);
		y += font.wordWrapHeight(description, w) + 6;
		for (AnnouncementFunction.Param p : selected.params) {
			graphics.drawString(font, font.plainSubstrByWidth("{" + p.name() + "}: " + Component.translatable(
				"railways_unlimited.rules.param." + p.type().name().toLowerCase(Locale.ROOT)).getString(), w), x, y,
				0xAAAAAA);
			y += 10;
		}
		y += 4;
		for (Step step : selected.body) {
			if (y > bottom - 10) {
				graphics.drawString(font, "…", x, y, 0x777777);
				break;
			}
			graphics.drawString(font, font.plainSubstrByWidth(RuleText.step(step).getString(), w), x, y,
				RuleText.color(step));
			y += 10;
		}
	}

	private final class FunctionList extends ObjectSelectionList<FunctionList.Row> {
		FunctionList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 14);
			setX(left);
		}

		void fill() {
			clearEntries();
			String query = search.getValue().trim().toLowerCase(Locale.ROOT);
			Row selectedRow = null;
			List<AnnouncementFunction> functions = ClientFunctions.functions();
			for (AnnouncementFunction f : functions) {
				if (!query.isEmpty() && !f.name.toLowerCase(Locale.ROOT).contains(query)
					&& !f.description.toLowerCase(Locale.ROOT).contains(query))
					continue;
				Row row = new Row(f);
				addEntry(row);
				if (f == selected)
					selectedRow = row;
			}
			setSelected(selectedRow);
		}

		@Override
		public int getRowWidth() {
			return width - 10;
		}

		@Override
		protected int getScrollbarPosition() {
			return getX() + width - 6;
		}

		final class Row extends ObjectSelectionList.Entry<Row> {
			private final AnnouncementFunction function;
			private long lastClick;

			Row(AnnouncementFunction function) {
				this.function = function;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				graphics.drawString(font, font.plainSubstrByWidth("ƒ " + function.name, rowWidth - 4), x + 2, y + 2,
					0x8FD3FF);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == function;
				lastClick = Util.getMillis();
				selected = function;
				setSelected(this);
				chooseButton.active = true;
				if (doubleClick)
					choose();
				return true;
			}

			@Override
			public Component getNarration() {
				return Component.literal(function.name);
			}
		}
	}
}
