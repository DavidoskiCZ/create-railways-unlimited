package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.Builtin;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Picks a function, shared or built-in: a searchable list, and the chosen one's description, parameters and steps
 * (or example) beside it. Without {@code onChoose} it only shows them (the built-in functions' browser).
 */
class FunctionPickerScreen extends EditorScreen {
	private static final int LIST_W = 120;
	private final List<FunctionView> functions;
	private final boolean builtin;
	@Nullable
	private final BiConsumer<FunctionPickerScreen, FunctionView> onChoose;
	@Nullable
	private FunctionView selected;
	private EditBox search;
	private FunctionList list;
	@Nullable
	private Button chooseButton;

	/** {@code onChoose} gets this screen (to come back to) and the function; it decides where to go next. */
	FunctionPickerScreen(Screen parent, List<FunctionView> functions, boolean builtin, String current,
		@Nullable BiConsumer<FunctionPickerScreen, FunctionView> onChoose) {
		super(Component.translatable(onChoose == null ? "railways_unlimited.rules.builtins_title" : builtin
			? "railways_unlimited.rules.pick_builtin" : "railways_unlimited.rules.pick_function"), parent);
		this.functions = functions;
		this.builtin = builtin;
		this.onChoose = onChoose;
		for (FunctionView f : functions)
			if (f.key().equals(current))
				selected = f;
	}

	/** The built-in functions to look at. */
	static FunctionPickerScreen browseBuiltins(Screen parent) {
		return new FunctionPickerScreen(parent, FunctionView.builtins(), true, "", null);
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
		if (onChoose == null) {
			addRenderableWidget(Button.builder(back(), b -> onClose())
				.bounds(width / 2 - 60, height - 30, 120, 20).build());
			chooseButton = null;
		} else {
			addRenderableWidget(Button.builder(back(), b -> onClose())
				.bounds(width / 2 - 122, height - 30, 120, 20).build());
			chooseButton = addRenderableWidget(Button.builder(Component.translatable(
				"railways_unlimited.sounds.choose"), b -> choose()).bounds(width / 2 + 2, height - 30, 120, 20).build());
			chooseButton.active = selected != null;
		}
		setInitialFocus(search);
	}

	private void choose() {
		if (selected != null && onChoose != null)
			onChoose.accept(this, selected);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int x = left + LIST_W + 8;
		int w = W - LIST_W - 8;
		int y = top + 42;
		int bottom = height - 40;
		if (functions.isEmpty()) {
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.no_functions"), x, y, w,
				0xAAAAAA);
			return;
		}
		if (selected == null) {
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.pick_function_help"), x, y,
				w, 0x888888);
			return;
		}
		Component signature = selected.signature();
		graphics.drawWordWrap(font, signature, x, y, w, selected.color());
		y += font.wordWrapHeight(signature, w) + 6;
		Component description = selected.description().isEmpty()
			? Component.translatable("railways_unlimited.rules.no_description").withStyle(ChatFormatting.ITALIC)
			: Component.literal(selected.description());
		graphics.drawWordWrap(font, description, x, y, w, selected.description().isEmpty() ? 0x777777 : 0xFFFFFF);
		y += font.wordWrapHeight(description, w) + 6;
		if (!selected.builtin())
			for (int i = 0; i < selected.params().size(); i++) {
				graphics.drawString(font, font.plainSubstrByWidth(selected.paramLabel(i), w), x, y, 0xAAAAAA);
				y += 10;
			}
		if (!selected.example().isEmpty()) {
			Component example = Component.translatable("railways_unlimited.rules.example", selected.example());
			graphics.drawWordWrap(font, example, x, y, w, 0xAAAAAA);
			y += font.wordWrapHeight(example, w) + 6;
		}
		y += 4;
		List<StepTree.Line> lines = new ArrayList<>();
		RuleText.lines(selected.body(), 0, lines);
		for (StepTree.Line line : lines) {
			if (y > bottom - 10) {
				graphics.drawString(font, "…", x, y, 0x777777);
				break;
			}
			int indent = Math.min(line.depth(), 6) * 8;
			graphics.drawString(font, font.plainSubstrByWidth(line.text().getString(), w - indent), x + indent, y,
				line.color());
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
			Builtin.Group group = null;
			for (FunctionView f : functions) {
				if (!f.matches(query))
					continue;
				if (builtin && f.group() != group) {
					group = f.group();
					addEntry(new Row(null, Component.translatable(group.translationKey())));
				}
				Row row = new Row(f, null);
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

		/** A function, or (with {@code function} null) the heading of a group. */
		final class Row extends ObjectSelectionList.Entry<Row> {
			@Nullable
			private final FunctionView function;
			@Nullable
			private final Component heading;
			private long lastClick;

			Row(@Nullable FunctionView function, @Nullable Component heading) {
				this.function = function;
				this.heading = heading;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				if (function == null) {
					graphics.drawString(font, font.plainSubstrByWidth(heading.getString(), rowWidth - 4), x + 2, y + 2,
						0xAAAAAA);
					return;
				}
				graphics.drawString(font, font.plainSubstrByWidth("ƒ " + function.name(), rowWidth - 4), x + 2,
					y + 2, function.color());
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				if (function == null)
					return false;
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == function;
				lastClick = Util.getMillis();
				selected = function;
				setSelected(this);
				if (chooseButton != null)
					chooseButton.active = true;
				if (doubleClick)
					choose();
				return true;
			}

			@Override
			public Component getNarration() {
				return function == null ? heading : Component.literal(function.name());
			}
		}
	}
}
