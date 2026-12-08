package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/**
 * The shared function library. Everyone can look, operators can change it: each function is saved in its editor,
 * deleting saves right away. Shows changes made by others as they come.
 */
class FunctionsScreen extends EditorScreen {
	private final List<AnnouncementFunction> functions = new ArrayList<>();
	private boolean editable = ClientFunctions.canEdit();
	private int seen;
	private int selected = -1;
	private Button editButton;
	private Button deleteButton;

	FunctionsScreen(Screen parent) {
		super(Component.translatable("railways_unlimited.rules.functions_title"), parent);
		reload();
	}

	/** The library as last received, keeping the selection on the same function. */
	private void reload() {
		long selectedId = selected >= 0 && selected < functions.size() ? functions.get(selected).id : 0;
		functions.clear();
		for (AnnouncementFunction f : ClientFunctions.functions())
			functions.add(f.copy());
		editable = ClientFunctions.canEdit();
		seen = ClientFunctions.revision();
		selected = selectedId == 0 ? -1 : AnnouncementFunction.indexOf(functions, selectedId);
	}

	@Override
	public void tick() {
		super.tick();
		if (seen != ClientFunctions.revision()) {
			reload();
			rebuildWidgets();
		}
	}

	@Override
	protected void init() {
		super.init();
		addRenderableWidget(new FunctionList(minecraft, W, height - 86 - (top + 30), top + 30));
		int by = height - 50;
		int third = (W - 8) / 3;
		Button add = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_function"),
			b -> {
				AnnouncementFunction f = new AnnouncementFunction();
				f.name = uniqueName();
				// on the server only once saved
				minecraft.setScreen(new FunctionEditScreen(this, f, true, true));
			}).bounds(left, by, third, 20).build());
		add.active = editable && functions.size() < RulesLimits.MAX_FUNCTIONS;
		editButton = addRenderableWidget(Button.builder(Component.translatable(editable
				? "railways_unlimited.rules.edit" : "railways_unlimited.rules.view"), b -> edit())
			.bounds(left + third + 4, by, third, 20).build());
		deleteButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.delete"),
			b -> delete()).bounds(left + 2 * (third + 4), by, third, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.close"), b -> onClose())
			.bounds(left, by + 24, W, 20).build());
		updateButtons();
	}

	private String uniqueName() {
		for (int i = 1; ; i++) {
			String name = "function" + i;
			if (functions.stream().noneMatch(f -> f.name.equals(name)))
				return name;
		}
	}

	private void updateButtons() {
		boolean has = selected >= 0 && selected < functions.size();
		editButton.active = has;
		deleteButton.active = editable && has;
	}

	private void edit() {
		int index = selected;
		if (index >= 0 && index < functions.size())
			minecraft.setScreen(new FunctionEditScreen(this, functions.get(index), editable, false));
	}

	/** Asks, then deletes on the server right away. */
	private void delete() {
		if (selected < 0 || selected >= functions.size())
			return;
		AnnouncementFunction f = functions.get(selected);
		minecraft.setScreen(new ChoiceScreen(this, Component.translatable("railways_unlimited.rules.delete_confirm"),
			Component.translatable("railways_unlimited.rules.delete_confirm.function", f.name), List.of(
				ChoiceScreen.choice("railways_unlimited.rules.delete", () -> {
					CompoundTag op = EditRequests.op("delete_function");
					op.putLong("Id", f.id);
					EditRequests.function(op, null);
					minecraft.setScreen(this);
				}),
				ChoiceScreen.choice("railways_unlimited.rules.back", () -> minecraft.setScreen(this)))));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, Component.translatable(editable ? "railways_unlimited.rules.functions_help"
			: "railways_unlimited.rules.functions_readonly"), width / 2, top + 14, 0x888888);
		if (functions.isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.rules.no_functions_yet"),
				width / 2, top + 60, 0x888888);
	}

	private final class FunctionList extends ObjectSelectionList<FunctionList.Row> {
		FunctionList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 24);
			setX(left);
			for (int i = 0; i < functions.size(); i++)
				addEntry(new Row(i));
			if (selected >= 0 && selected < children().size())
				setSelected(children().get(selected));
		}

		@Override
		public int getRowWidth() {
			return width - 12;
		}

		@Override
		protected int getScrollbarPosition() {
			return getX() + width - 6;
		}

		final class Row extends ObjectSelectionList.Entry<Row> {
			private final int index;
			private long lastClick;

			Row(int index) {
				this.index = index;
			}

			@Override
			public void render(GuiGraphics graphics, int i, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				AnnouncementFunction f = functions.get(index);
				String text = "ƒ " + RuleText.function(f).getString() + "   "
					+ Component.translatable("railways_unlimited.rules.step_count", f.body.size()).getString();
				graphics.drawString(font, font.plainSubstrByWidth(text, rowWidth - 6), x + 3, y + 2, 0x8FD3FF);
				if (!f.description.isEmpty())
					graphics.drawString(font, font.plainSubstrByWidth(f.description, rowWidth - 14), x + 11, y + 12,
						0x888888);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == index;
				lastClick = Util.getMillis();
				selected = index;
				setSelected(this);
				updateButtons();
				if (doubleClick)
					edit();
				return true;
			}

			@Override
			public Component getNarration() {
				return RuleText.function(functions.get(index));
			}
		}
	}
}
