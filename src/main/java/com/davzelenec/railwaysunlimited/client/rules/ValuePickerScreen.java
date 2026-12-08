package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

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
 * Picks where a value comes from: typed text, a variable of the announcement or function, or a value of the game.
 * A searchable list in groups, and the chosen one's description (and example value) beside it.
 */
final class ValuePickerScreen extends EditorScreen {
	private static final int LIST_W = 120;
	private final List<ValueChoice.Option> options;
	private final Consumer<ValueChoice.Option> onChoose;
	@Nullable
	private ValueChoice.Option selected;
	private EditBox search;
	private OptionList list;
	private Button chooseButton;

	ValuePickerScreen(Screen parent, List<ValueChoice.Option> options, ValueChoice.Option current,
		Consumer<ValueChoice.Option> onChoose) {
		super(Component.translatable("railways_unlimited.rules.pick_value"), parent);
		this.options = options;
		this.onChoose = onChoose;
		this.selected = current;
	}

	@Override
	protected void init() {
		super.init();
		String query = search == null ? "" : search.getValue();
		search = new EditBox(font, left, top + 16, W, 18, Component.translatable("railways_unlimited.rules.search"));
		search.setHint(Component.translatable("railways_unlimited.rules.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(query);
		search.setResponder(text -> list.fill());
		addRenderableWidget(search);
		list = addRenderableWidget(new OptionList(minecraft, LIST_W, height - 40 - (top + 40), top + 40));
		list.fill();
		addRenderableWidget(Button.builder(back(), b -> onClose())
			.bounds(width / 2 - 122, height - 30, 120, 20).build());
		chooseButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.choose"),
			b -> choose()).bounds(width / 2 + 2, height - 30, 120, 20).build());
		chooseButton.active = selected != null;
		setInitialFocus(search);
	}

	private void choose() {
		if (selected == null)
			return;
		onChoose.accept(selected);
		onClose();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int x = left + LIST_W + 8;
		int w = W - LIST_W - 8;
		int y = top + 42;
		if (selected == null)
			return;
		graphics.drawWordWrap(font, selected.label(), x, y, w, selected.color());
		y += font.wordWrapHeight(selected.label(), w) + 6;
		Component description = selected.description();
		graphics.drawWordWrap(font, description, x, y, w, 0xFFFFFF);
		y += font.wordWrapHeight(description, w) + 6;
		Variable variable = selected.variable();
		if (variable == null)
			return;
		Component type = Component.translatable("railways_unlimited.rules.value_type", Component.translatable(
			variable.number ? "railways_unlimited.rules.param.number" : "railways_unlimited.rules.param.text"));
		graphics.drawWordWrap(font, type, x, y, w, 0xAAAAAA);
		y += font.wordWrapHeight(type, w) + 2;
		String example = ClientExamples.get(variable);
		Component exampleLine = example.isEmpty()
			? Component.translatable("railways_unlimited.rules.example_value_none")
			: Component.translatable("railways_unlimited.rules.example_value", example);
		graphics.drawWordWrap(font, exampleLine, x, y, w, 0xAAAAAA);
	}

	private final class OptionList extends ObjectSelectionList<OptionList.Row> {
		OptionList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 14);
			setX(left);
		}

		void fill() {
			clearEntries();
			String query = search.getValue().trim().toLowerCase(Locale.ROOT);
			Row selectedRow = null;
			ValueChoice.Group group = null;
			for (ValueChoice.Option o : options) {
				if (!query.isEmpty() && !o.label().getString().toLowerCase(Locale.ROOT).contains(query))
					continue;
				if (o.group() != group) {
					group = o.group();
					addEntry(new Row(null, Component.translatable(group.translationKey())));
				}
				Row row = new Row(o, null);
				addEntry(row);
				if (selected != null && o.same(selected))
					selectedRow = row;
			}
			setSelected(selectedRow);
			if (selectedRow != null)
				centerScrollOn(selectedRow);
		}

		@Override
		public int getRowWidth() {
			return width - 10;
		}

		@Override
		protected int getScrollbarPosition() {
			return getX() + width - 6;
		}

		/** An option, or (with {@code option} null) the heading of a group. */
		final class Row extends ObjectSelectionList.Entry<Row> {
			@Nullable
			private final ValueChoice.Option option;
			@Nullable
			private final Component heading;
			private long lastClick;

			Row(@Nullable ValueChoice.Option option, @Nullable Component heading) {
				this.option = option;
				this.heading = heading;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				if (option == null) {
					graphics.drawString(font, font.plainSubstrByWidth(heading.getString(), rowWidth - 4), x + 2, y + 2,
						0xAAAAAA);
					return;
				}
				graphics.drawString(font, font.plainSubstrByWidth(option.label().getString(), rowWidth - 10), x + 8,
					y + 2, option.color());
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				if (option == null)
					return false;
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == option;
				lastClick = Util.getMillis();
				selected = option;
				setSelected(this);
				chooseButton.active = true;
				if (doubleClick)
					choose();
				return true;
			}

			@Override
			public Component getNarration() {
				return option == null ? heading : option.label();
			}
		}
	}
}
