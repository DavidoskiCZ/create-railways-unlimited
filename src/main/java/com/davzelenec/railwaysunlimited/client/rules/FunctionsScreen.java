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
import net.minecraft.client.gui.components.Tooltip;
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
	private Button usagesButton;
	private Button copyButton;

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
		int quarter = (W - 12) / 4;
		Button add = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_function"),
			b -> {
				AnnouncementFunction f = new AnnouncementFunction();
				f.name = uniqueName();
				// on the server only once saved
				minecraft.setScreen(new FunctionEditScreen(this, f, true, true));
			}).bounds(left, by, quarter, 20).build());
		add.active = editable && functions.size() < RulesLimits.MAX_FUNCTIONS;
		editButton = addRenderableWidget(Button.builder(Component.translatable(editable
				? "railways_unlimited.rules.edit" : "railways_unlimited.rules.view"), b -> edit())
			.bounds(left + quarter + 4, by, quarter, 20).build());
		usagesButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.usages"),
			b -> usages()).bounds(left + 2 * (quarter + 4), by, quarter, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.usages.tooltip"))).build());
		deleteButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.delete"),
			b -> delete()).bounds(left + 3 * (quarter + 4), by, quarter, 20).build());
		int third = (W - 8) / 3;
		copyButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.copy"),
				b -> copy()).bounds(left, by + 24, third, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.copy_function.tooltip"))).build());
		Button paste = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.paste"),
				b -> paste()).bounds(left + third + 4, by + 24, third, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.paste_function.tooltip"))).build());
		paste.active = editable && functions.size() < RulesLimits.MAX_FUNCTIONS;
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.close"), b -> onClose())
			.bounds(left + 2 * (third + 4), by + 24, third, 20).build());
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
		usagesButton.active = editable && has; // where it is called: for those who may change it
		deleteButton.active = editable && has;
		copyButton.active = has;
	}

	private void copy() {
		if (selected < 0 || selected >= functions.size())
			return;
		CodeClipboard.copyFunction(functions.get(selected));
		EditorMessages.show(Component.translatable("railways_unlimited.rules.copied_function"), false);
	}

	/**
	 * Opens a copied function (or copied steps as the body of a new one) in the editor as a new function; it is saved
	 * with "Save" there. It keeps its id when that is free, so announcements copied along with it (from another
	 * world) find it by id.
	 */
	private void paste() {
		if (!editable || functions.size() >= RulesLimits.MAX_FUNCTIONS)
			return;
		CodeClipboard.Content content = CodeClipboard.read();
		if (content.error() != null) {
			EditorMessages.show(content.error(), true);
			return;
		}
		AnnouncementFunction f;
		if (content.kind() == CodeClipboard.Kind.FUNCTION) {
			f = AnnouncementFunction.read(content.data());
			if (AnnouncementFunction.indexOf(functions, f.id) >= 0)
				f.id = com.davzelenec.railwaysunlimited.speaker.rules.Rule.newId();
			if (functions.stream().anyMatch(o -> o.name.equals(f.name)))
				f.name = uniqueName(f.name);
		} else {
			f = new AnnouncementFunction();
			f.name = uniqueName();
			f.body = CodeClipboard.steps(content);
		}
		minecraft.setScreen(new FunctionEditScreen(this, f, true, true));
	}

	/** {@code base} with a number added that no function has yet. */
	private String uniqueName(String base) {
		for (int i = 2; ; i++) {
			String suffix = "_" + i;
			String name = (base.length() + suffix.length() > RulesLimits.MAX_NAME
				? base.substring(0, RulesLimits.MAX_NAME - suffix.length()) : base) + suffix;
			if (functions.stream().noneMatch(f -> f.name.equals(name)))
				return name;
		}
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (hasControlDown() && !hasShiftDown() && !hasAltDown()) {
			if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_C) {
				copy();
				return true;
			}
			if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_V) {
				paste();
				return true;
			}
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	private void edit() {
		int index = selected;
		if (index >= 0 && index < functions.size())
			minecraft.setScreen(new FunctionEditScreen(this, functions.get(index), editable, false));
	}

	private void usages() {
		if (selected < 0 || selected >= functions.size())
			return;
		AnnouncementFunction f = functions.get(selected);
		UsagesScreen.request(f.id, new long[0], usages -> minecraft.setScreen(new UsagesScreen(this,
			Component.literal("ƒ " + f.name), usages)));
	}

	/** Asks (saying where the function is called), then deletes on the server right away. */
	private void delete() {
		if (selected < 0 || selected >= functions.size())
			return;
		AnnouncementFunction f = functions.get(selected);
		UsagesScreen.request(f.id, new long[0], usages -> {
			int calls = UsagesScreen.calls(usages);
			List<ChoiceScreen.Choice> choices = new ArrayList<>();
			choices.add(ChoiceScreen.choice("railways_unlimited.rules.delete", () -> {
				CompoundTag op = EditRequests.op("delete_function");
				op.putLong("Id", f.id);
				EditRequests.function(op, null);
				minecraft.setScreen(this);
			}));
			if (calls > 0)
				choices.add(ChoiceScreen.choice("railways_unlimited.rules.usages.show", () -> minecraft.setScreen(
					new UsagesScreen(minecraft.screen, Component.literal("ƒ " + f.name), usages))));
			choices.add(ChoiceScreen.choice("railways_unlimited.rules.back", () -> minecraft.setScreen(this)));
			Component message = Component.translatable("railways_unlimited.rules.delete_confirm.function", f.name);
			if (calls > 0)
				message = message.copy().append("\n\n").append(Component.translatable(
					"railways_unlimited.rules.usages.delete_warning", calls, usages.size()));
			minecraft.setScreen(new ChoiceScreen(this, Component.translatable("railways_unlimited.rules.delete_confirm"),
				message, choices));
		});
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
