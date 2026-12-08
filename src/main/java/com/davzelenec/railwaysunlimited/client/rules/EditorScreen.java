package com.davzelenec.railwaysunlimited.client.rules;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Base of the rule editor screens. Each screen works on its own copy: "Done" hands the copy back to the screen that
 * opened it, "Back" (or Escape) drops it. Widgets are rebuilt from the copy in {@link #init()}.
 */
abstract class EditorScreen extends Screen {
	static final int W = 320;
	protected final Screen parent;
	protected int left;
	protected int top;
	@Nullable
	private Button backButton;

	protected EditorScreen(Component title, Screen parent) {
		super(title);
		this.parent = parent;
	}

	@Override
	protected void init() {
		left = width / 2 - W / 2;
		top = 12;
	}

	/** "Back" and, when the screen can change anything, "Done", side by side at the bottom. */
	protected void addBackDone(boolean editable) {
		int y = height - 30;
		if (!editable) {
			backButton = addRenderableWidget(Button.builder(back(), b -> onClose())
				.bounds(width / 2 - 60, y, 120, 20).build());
			return;
		}
		backButton = addRenderableWidget(Button.builder(back(), b -> onClose())
			.bounds(width / 2 - 122, y, 120, 20).build());
		addRenderableWidget(Button.builder(doneLabel(), b -> done())
			.bounds(width / 2 + 2, y, 120, 20).build());
	}

	/** The label of the button next to "Back". */
	protected Component doneLabel() {
		return CommonComponents.GUI_DONE;
	}

	static Component back() {
		return Component.translatable("railways_unlimited.rules.back");
	}

	/** Read-only: everything off except "Back" and scrolling the lists. */
	protected void lock(boolean editable) {
		if (editable)
			return;
		for (var child : children())
			if (child instanceof AbstractWidget w && w != backButton && !(w instanceof AbstractSelectionList<?>))
				w.active = false;
	}

	/** Hands the changes back; by default there is nothing to hand back. */
	protected void done() {
		onClose();
	}

	/** Back to the screen that opened this one, dropping the changes made here. */
	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
		EditorMessages.render(graphics, font, left, top - 4, W);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
