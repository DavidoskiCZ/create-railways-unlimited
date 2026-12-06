package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.network.FunctionsPayload;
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
import net.neoforged.neoforge.network.PacketDistributor;

/** The shared function library. Everyone can look, operators can change it. */
class FunctionsScreen extends EditorScreen {
	private final List<AnnouncementFunction> functions = new ArrayList<>();
	private final boolean editable = ClientFunctions.canEdit();
	private int selected = -1;
	private Button editButton;
	private Button deleteButton;

	FunctionsScreen(Screen parent) {
		super(Component.translatable("railways_unlimited.rules.functions_title"), parent);
		for (AnnouncementFunction f : ClientFunctions.functions())
			functions.add(f.copy());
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
				// added only when its editor is confirmed
				minecraft.setScreen(new FunctionEditScreen(this, f, true, edited -> {
					functions.add(edited);
					selected = functions.size() - 1;
				}));
			}).bounds(left, by, third, 20).build());
		add.active = editable && functions.size() < RulesLimits.MAX_FUNCTIONS;
		editButton = addRenderableWidget(Button.builder(Component.translatable(editable
				? "railways_unlimited.rules.edit" : "railways_unlimited.rules.view"), b -> edit())
			.bounds(left + third + 4, by, third, 20).build());
		deleteButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.delete"),
			b -> {
				functions.remove(selected);
				selected = Math.min(selected, functions.size() - 1);
				rebuildWidgets();
			}).bounds(left + 2 * (third + 4), by, third, 20).build());
		Button save = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.save"),
			b -> save()).bounds(left, by + 24, W / 2 - 2, 20).build());
		save.active = editable;
		addRenderableWidget(Button.builder(back(), b -> onClose()).bounds(left + W / 2 + 2, by + 24, W / 2 - 2, 20).build());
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
			minecraft.setScreen(new FunctionEditScreen(this, functions.get(index), editable,
				edited -> functions.set(index, edited)));
	}

	private void save() {
		CompoundTag tag = new CompoundTag();
		tag.put("Functions", AnnouncementFunction.writeAll(functions));
		PacketDistributor.sendToServer(new FunctionsPayload(tag, true));
		// show the new library right away; the server confirms by sending it back
		ClientFunctions.receive(functions, editable);
		onClose();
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
