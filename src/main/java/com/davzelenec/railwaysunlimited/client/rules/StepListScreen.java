package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.client.sound.SoundBrowserScreen;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A list of steps (an announcement, a branch of a condition, a function body) to add, edit, move and delete. Works
 * on the list it is given (the opener passes a copy); "Done" hands it to {@code onDone}.
 */
class StepListScreen extends EditorScreen {
	protected final List<Step> steps;
	protected final List<AnnouncementFunction.Param> params;
	protected final boolean editable;
	private int selected = -1;
	private Button editButton;
	private Button upButton;
	private Button downButton;
	private Button deleteButton;
	private Button addButton;
	@Nullable
	private final Consumer<List<Step>> onDone;

	StepListScreen(Component title, Screen parent, List<Step> steps, List<AnnouncementFunction.Param> params,
		boolean editable, @Nullable Consumer<List<Step>> onDone) {
		super(title, parent);
		this.steps = steps;
		this.params = params;
		this.editable = editable;
		this.onDone = onDone;
	}

	@Override
	protected void done() {
		if (onDone != null)
			onDone.accept(steps);
		super.done();
	}

	/** Room for widgets above the list, added by {@link #initHeader(int)}. */
	protected int headerHeight() {
		return 0;
	}

	protected void initHeader(int y) {}

	@Override
	protected void init() {
		super.init();
		int y = top + 16;
		initHeader(y);
		y += headerHeight();
		addRenderableWidget(new StepList(minecraft, W, height - 60 - y - 12, y + 12));

		int by = height - 54;
		int quarter = (W - 12) / 4;
		addButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_step"),
			b -> add()).bounds(left, by, quarter, 20).build());
		editButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.edit"),
			b -> edit(selected)).bounds(left + quarter + 4, by, quarter, 20).build());
		upButton = addRenderableWidget(Button.builder(Component.literal("↑"), b -> move(-1))
			.bounds(left + 2 * (quarter + 4), by, quarter / 2 - 2, 20).build());
		downButton = addRenderableWidget(Button.builder(Component.literal("↓"), b -> move(1))
			.bounds(left + 2 * (quarter + 4) + quarter / 2 + 2, by, quarter / 2 - 2, 20).build());
		deleteButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.delete"),
			b -> delete()).bounds(left + 3 * (quarter + 4), by, quarter, 20).build());
		addBackDone(editable);
		updateButtons();
	}

	private void updateButtons() {
		boolean has = selected >= 0 && selected < steps.size();
		addButton.active = editable && steps.size() < RulesLimits.MAX_STEPS;
		editButton.active = has;
		editButton.setMessage(Component.translatable(editable ? "railways_unlimited.rules.edit"
			: "railways_unlimited.rules.view"));
		upButton.active = editable && has && selected > 0;
		downButton.active = editable && has && selected < steps.size() - 1;
		deleteButton.active = editable && has;
	}

	/** A new step is added only when its editor is confirmed. */
	private void add() {
		int index = selected >= 0 ? selected + 1 : steps.size();
		minecraft.setScreen(new StepTypeScreen(this, type -> open(Step.create(type), step -> {
			steps.add(index, step);
			selected = index;
		})));
	}

	private void move(int delta) {
		int target = selected + delta;
		if (selected < 0 || target < 0 || target >= steps.size())
			return;
		steps.add(target, steps.remove(selected));
		selected = target;
		rebuildWidgets();
	}

	private void delete() {
		if (selected < 0 || selected >= steps.size())
			return;
		steps.remove(selected);
		selected = Math.min(selected, steps.size() - 1);
		rebuildWidgets();
	}

	private void edit(int index) {
		if (index >= 0 && index < steps.size())
			open(steps.get(index), step -> steps.set(index, step));
	}

	/** Opens the editor for a step; it works on a copy and calls {@code onDone} with it when confirmed. */
	private void open(Step step, Consumer<Step> onDone) {
		Screen editor = switch (step.copy()) {
			case Step.PlayFile s -> new SoundBrowserScreen(this, s.path, editable ? path -> {
				s.path = path;
				onDone.accept(s);
			} : null);
			case Step.PlayByValue s -> new StepEditors.PlayByValueScreen(this, s, params, editable, onDone);
			case Step.Pause s -> new StepEditors.PauseScreen(this, s, editable, onDone);
			case Step.If s -> new StepEditors.IfScreen(this, s, params, editable, onDone);
			case Step.Call s -> StepEditors.CallScreen.pick(this, s, params, editable, onDone);
		};
		if (editor != null)
			minecraft.setScreen(editor);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		if (steps.isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.rules.no_steps"), width / 2,
				top + 16 + headerHeight() + 30, 0x888888);
	}

	private final class StepList extends ObjectSelectionList<StepList.Row> {
		StepList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 14);
			setX(left);
			for (int i = 0; i < steps.size(); i++)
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
				Step step = steps.get(index);
				String text = font.plainSubstrByWidth(RuleText.step(step).getString(), rowWidth - 6);
				graphics.drawString(font, text, x + 3, y + 2, RuleText.color(step));
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == index;
				lastClick = Util.getMillis();
				selected = index;
				setSelected(this);
				updateButtons();
				if (doubleClick)
					edit(index);
				return true;
			}

			@Override
			public Component getNarration() {
				return RuleText.step(steps.get(index));
			}
		}
	}
}
