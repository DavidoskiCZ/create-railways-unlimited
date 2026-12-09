package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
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
 * The steps of an announcement, a jingle or a function body, shown as code: blocks ("if", loops) with their steps
 * indented below them. Add, edit, move and delete work on the selected row. Works on the list it is given (the
 * opener passes a copy); "Done" hands it to {@code onDone}.
 */
class StepListScreen extends EditorScreen {
	/** Values the step editors can pick from: the variables set in these steps (and the parameters). */
	record Context(List<String> locals, boolean inFunction) {}

	private static final int INDENT = 12;
	protected final List<Step> steps;
	/** The function's parameters (changed in place by its editor), empty for an announcement. */
	protected final List<AnnouncementFunction.Param> params;
	protected final boolean inFunction;
	protected final boolean editable;
	private List<StepTree.Row> rows = List.of();
	@Nullable
	private StepTree.Row selected;
	private Button editButton;
	private Button upButton;
	private Button downButton;
	private Button deleteButton;
	private Button addButton;
	@Nullable
	private final Consumer<List<Step>> onDone;

	StepListScreen(Component title, Screen parent, List<Step> steps, List<AnnouncementFunction.Param> params,
		boolean inFunction, boolean editable, @Nullable Consumer<List<Step>> onDone) {
		super(title, parent);
		this.steps = steps;
		this.params = params;
		this.inFunction = inFunction;
		this.editable = editable;
		this.onDone = onDone;
	}

	@Override
	protected void done() {
		if (onDone != null)
			onDone.accept(steps);
		super.done();
	}

	Context context() {
		List<String> names = new ArrayList<>();
		for (AnnouncementFunction.Param p : params)
			names.add(p.name());
		for (String name : Step.localNames(steps))
			if (!names.contains(name))
				names.add(name);
		return new Context(names, inFunction);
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
		rows = StepTree.flatten(steps);
		// keep the selection on the same place, if it is still there
		StepTree.Row keep = null;
		if (selected != null)
			for (StepTree.Row row : rows)
				if (row.same(selected))
					keep = row;
		selected = keep;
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
		StepTree.Place place = StepTree.insertPlace(steps, selected);
		addButton.active = editable && place.list().size() < RulesLimits.MAX_STEPS;
		editButton.active = selected != null && hasEditor(selected);
		editButton.setMessage(Component.translatable(editable ? "railways_unlimited.rules.edit"
			: "railways_unlimited.rules.view"));
		boolean step = selected != null && selected.kind == StepTree.Kind.STEP;
		upButton.active = editable && step;
		downButton.active = editable && step;
		deleteButton.active = editable && selected != null && (step || selected.kind == StepTree.Kind.ELSE_IF
			|| selected.kind == StepTree.Kind.ELSE);
	}

	private boolean hasEditor(StepTree.Row row) {
		if (row.kind == StepTree.Kind.EMPTY)
			return false;
		Step step = row.step();
		return !(step instanceof Step.Break) && !(step instanceof Step.Return && !inFunction);
	}

	private void select(@Nullable StepTree.Row row) {
		selected = row;
	}

	/** A new step is added only when its editor is confirmed. */
	private void add() {
		StepTree.Place place = StepTree.insertPlace(steps, selected);
		boolean blocks = place.depth() < RulesLimits.MAX_DEPTH;
		minecraft.setScreen(new StepTypeScreen(this, blocks, inFunction, type -> {
			Step step = Step.create(type);
			Consumer<Step> insert = s -> {
				place.list().add(place.index(), s);
				selected = new StepTree.Row(StepTree.Kind.STEP, place.depth(), place.list(), place.index(), 0);
			};
			if (!open(step, insert)) {
				insert.accept(step); // nothing to set: added right away
				rebuildWidgets();
			}
		}));
	}

	private void move(int delta) {
		if (selected == null)
			return;
		StepTree.Place place = StepTree.move(steps, selected, delta);
		if (place == null)
			return;
		selected = new StepTree.Row(StepTree.Kind.STEP, place.depth(), place.list(), place.index(), 0);
		rebuildWidgets();
	}

	private void delete() {
		if (selected == null)
			return;
		switch (selected.kind) {
			case STEP -> selected.list.remove(selected.index);
			case ELSE_IF -> ((Step.If) selected.list.get(selected.index)).branches.remove(selected.branch);
			case ELSE -> {
				Step.If s = (Step.If) selected.list.get(selected.index);
				s.hasElse = false;
				s.otherwise.clear();
			}
			default -> {
				return;
			}
		}
		selected = null;
		rebuildWidgets();
	}

	private void edit(@Nullable StepTree.Row row) {
		if (row == null || !hasEditor(row))
			return;
		List<Step> list = row.list;
		int index = row.index;
		if (row.kind == StepTree.Kind.ELSE_IF) {
			Step.If s = (Step.If) list.get(index);
			Step.If.Branch branch = s.branches.get(row.branch);
			minecraft.setScreen(new ConditionsScreen(this, branch.conditions, context().locals(), editable,
				conditions -> branch.conditions = conditions));
			return;
		}
		open(list.get(index), step -> list.set(index, step));
	}

	/**
	 * Opens the editor for a step; it works on a copy and calls {@code onDone} with it when confirmed.
	 *
	 * @return false when the step has nothing to set
	 */
	private boolean open(Step step, Consumer<Step> onDone) {
		Context context = context();
		Screen editor = switch (step.copy()) {
			case Step.PlayFile s -> new SoundBrowserScreen(this, s.path, editable ? path -> {
				s.path = path;
				onDone.accept(s);
			} : null);
			case Step.PlayByValue s -> new StepEditors.PlayByValueScreen(this, s, context, editable, onDone);
			case Step.Pause s -> new StepEditors.PauseScreen(this, s, editable, onDone);
			case Step.Set s -> new StepEditors.SetScreen(this, s, context, editable, onDone);
			case Step.If s -> new StepEditors.IfScreen(this, s, context, editable, onDone);
			case Step.ForEach s -> new StepEditors.ForEachScreen(this, s, context, editable, onDone);
			case Step.Repeat s -> new StepEditors.RepeatScreen(this, s, context, editable, onDone);
			case Step.Call s -> StepEditors.CallScreen.pick(this, this, s, false, context, editable, call -> onDone
				.accept(call));
			case Step.Return s -> inFunction ? new StepEditors.ReturnScreen(this, s, context, editable, onDone) : null;
			case Step.Break s -> null;
		};
		if (editor == null)
			return false;
		minecraft.setScreen(editor);
		return true;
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
			super(mc, width, height, y, 12);
			setX(left);
			for (StepTree.Row row : rows) {
				Row entry = new Row(row);
				addEntry(entry);
				if (row == selected)
					setSelected(entry);
			}
			if (getSelected() != null)
				ensureVisible(getSelected());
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
			private final StepTree.Row row;
			private long lastClick;

			Row(StepTree.Row row) {
				this.row = row;
			}

			@Override
			public void render(GuiGraphics graphics, int i, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				int indent = Math.min(row.depth, 10) * INDENT;
				for (int d = 0; d < Math.min(row.depth, 10); d++)
					graphics.fill(x + 4 + d * INDENT, y - 1, x + 5 + d * INDENT, y + rowHeight + 1, 0x40FFFFFF);
				String text = font.plainSubstrByWidth(row.text().getString(), rowWidth - 6 - indent);
				graphics.drawString(font, text, x + 3 + indent, y + 1, row.color());
				if (hovered && row.kind == StepTree.Kind.STEP) {
					Step.Call call = RuleText.callOf(row.step());
					Component problem = call == null ? null : FunctionView.problem(call);
					if (problem != null)
						setTooltipForNextRenderPass(problem);
				}
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == row;
				lastClick = Util.getMillis();
				select(row);
				setSelected(this);
				updateButtons();
				if (doubleClick)
					edit(row);
				return true;
			}

			@Override
			public Component getNarration() {
				return row.text();
			}
		}
	}
}
