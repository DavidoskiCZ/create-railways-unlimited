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
import net.minecraft.client.gui.components.Tooltip;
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
	/** Steps selected after {@link #selected} in its list (shift+click): 0 for one step. */
	private int extent;
	/** The step clicked without shift: a shift+click selects from it to the clicked one. */
	private int anchor;
	/** Rows shown highlighted as part of a selection of several steps (identity). */
	private final java.util.Set<StepTree.Row> highlighted = java.util.Collections.newSetFromMap(
		new java.util.IdentityHashMap<>());
	private Button editButton;
	private Button copyButton;
	private Button cutButton;
	private Button pasteButton;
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
		extent = keep == null || keep.kind != StepTree.Kind.STEP ? 0
			: Math.max(0, Math.min(extent, keep.list.size() - 1 - keep.index));
		highlight();
		addRenderableWidget(new StepList(minecraft, W, height - 84 - y - 12, y + 12));

		int by = height - 54;
		int third = (W - 8) / 3;
		copyButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.copy"),
			b -> copy()).bounds(left, by - 24, third, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.copy.tooltip"))).build());
		cutButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.cut"),
			b -> cut()).bounds(left + third + 4, by - 24, third, 20).build());
		pasteButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.paste"),
			b -> paste()).bounds(left + 2 * (third + 4), by - 24, third, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.paste.tooltip"))).build());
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
		editButton.active = selected != null && extent == 0 && hasEditor(selected);
		editButton.setMessage(Component.translatable(editable ? "railways_unlimited.rules.edit"
			: "railways_unlimited.rules.view"));
		boolean step = selected != null && selected.kind == StepTree.Kind.STEP;
		upButton.active = editable && step;
		downButton.active = editable && step;
		deleteButton.active = editable && selected != null && (step || selected.kind == StepTree.Kind.ELSE_IF
			|| selected.kind == StepTree.Kind.ELSE);
		copyButton.active = selected == null ? !steps.isEmpty() : step;
		cutButton.active = editable && step;
		pasteButton.active = editable;
	}

	/** The selected steps, in their list: {@code selected.index} to {@code selected.index + extent}. */
	private List<Step> selectedSteps() {
		if (selected == null || selected.kind != StepTree.Kind.STEP)
			return List.of();
		return selected.list.subList(selected.index, selected.index + extent + 1);
	}

	/** Marks the rows of the selected steps (blocks with everything inside them) when there are several. */
	private void highlight() {
		highlighted.clear();
		if (selected == null || extent == 0)
			return;
		boolean in = false;
		for (StepTree.Row row : rows) {
			boolean own = row.list == selected.list && row.kind != StepTree.Kind.EMPTY && row.index >= selected.index
				&& row.index <= selected.index + extent;
			if (own)
				in = true;
			else if (row.depth <= selected.depth)
				in = false;
			if (in)
				highlighted.add(row);
		}
	}

	/** Copies the selected steps, without a selection all of them. */
	private void copy() {
		List<Step> chosen = selected == null ? steps : selectedSteps();
		if (chosen.isEmpty())
			return;
		CodeClipboard.copySteps(chosen);
		EditorMessages.show(Component.translatable("railways_unlimited.rules.copied", chosen.size()), false);
	}

	private void cut() {
		if (!editable || selectedSteps().isEmpty())
			return;
		copy();
		delete();
	}

	/** Pastes after the selected steps (into a block when its first line is selected, like "add"). */
	private void paste() {
		if (!editable)
			return;
		CodeClipboard.Content content = CodeClipboard.read();
		if (content.error() != null) {
			EditorMessages.show(content.error(), true);
			return;
		}
		List<Step> pasted = CodeClipboard.steps(content);
		if (pasted.isEmpty()) {
			EditorMessages.show(Component.translatable("railways_unlimited.rules.clipboard.nothing"), true);
			return;
		}
		StepTree.Place place = extent > 0 && selected != null
			? new StepTree.Place(selected.list, selected.index + extent + 1, selected.depth)
			: StepTree.insertPlace(steps, selected);
		boolean fits = place.list().size() + pasted.size() <= RulesLimits.MAX_STEPS;
		for (Step step : pasted)
			fits &= place.depth() + StepTree.height(step) <= RulesLimits.MAX_DEPTH;
		if (!fits) {
			EditorMessages.show(Component.translatable("railways_unlimited.rules.clipboard.too_big"), true);
			return;
		}
		place.list().addAll(place.index(), pasted);
		selected = new StepTree.Row(StepTree.Kind.STEP, place.depth(), place.list(), place.index(), 0);
		extent = pasted.size() - 1;
		anchor = place.index();
		rebuildWidgets();
		EditorMessages.show(Component.translatable("railways_unlimited.rules.pasted", pasted.size()), false);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		boolean typing = getFocused() instanceof net.minecraft.client.gui.components.EditBox;
		if (!typing && hasControlDown() && !hasShiftDown() && !hasAltDown()) {
			switch (key) {
				case org.lwjgl.glfw.GLFW.GLFW_KEY_C -> {
					copy();
					return true;
				}
				case org.lwjgl.glfw.GLFW.GLFW_KEY_X -> {
					cut();
					return true;
				}
				case org.lwjgl.glfw.GLFW.GLFW_KEY_V -> {
					paste();
					return true;
				}
				default -> {}
			}
		}
		if (!typing && key == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE && deleteButton.active) {
			delete();
			return true;
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	private boolean hasEditor(StepTree.Row row) {
		if (row.kind == StepTree.Kind.EMPTY)
			return false;
		Step step = row.step();
		return !(step instanceof Step.Break) && !(step instanceof Step.Return && !inFunction);
	}

	private void select(@Nullable StepTree.Row row) {
		selected = row;
		extent = 0;
		anchor = row == null ? 0 : row.index;
	}

	/** Shift+click: the steps from the selected one to this one, when both are in the same list. */
	private void selectTo(StepTree.Row row) {
		if (selected == null || selected.kind != StepTree.Kind.STEP || row.kind != StepTree.Kind.STEP
			|| row.list != selected.list) {
			select(row);
			return;
		}
		int from = Math.min(anchor, row.index);
		int to = Math.max(anchor, row.index);
		for (StepTree.Row r : rows)
			if (r.kind == StepTree.Kind.STEP && r.list == row.list && r.index == from)
				selected = r;
		extent = to - from;
	}

	/** A new step is added only when its editor is confirmed. */
	private void add() {
		StepTree.Place place = StepTree.insertPlace(steps, selected);
		boolean blocks = place.depth() < RulesLimits.MAX_DEPTH;
		minecraft.setScreen(new StepTypeScreen(this, blocks, inFunction, type -> {
			Step step = Step.create(type);
			Consumer<Step> insert = s -> {
				place.list().add(place.index(), s);
				select(new StepTree.Row(StepTree.Kind.STEP, place.depth(), place.list(), place.index(), 0));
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
		if (extent > 0) { // several steps: the neighbouring step goes to their other side
			List<Step> list = selected.list;
			int from = selected.index;
			int to = from + extent;
			if (delta < 0 && from > 0)
				list.add(to, list.remove(from - 1));
			else if (delta > 0 && to < list.size() - 1)
				list.add(from, list.remove(to + 1));
			else
				return;
			selected = new StepTree.Row(StepTree.Kind.STEP, selected.depth, list, from + Integer.signum(delta), 0);
			anchor += Integer.signum(delta);
			rebuildWidgets();
			return;
		}
		StepTree.Place place = StepTree.move(steps, selected, delta);
		if (place == null)
			return;
		select(new StepTree.Row(StepTree.Kind.STEP, place.depth(), place.list(), place.index(), 0));
		rebuildWidgets();
	}

	private void delete() {
		if (selected == null)
			return;
		switch (selected.kind) {
			case STEP -> selected.list.subList(selected.index, selected.index + extent + 1).clear();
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
				if (highlighted.contains(row))
					graphics.fill(x - 2, y - 2, x + rowWidth - 2, y + rowHeight + 1, 0x40A0C8FF);
				int indent = Math.min(row.depth, 10) * INDENT;
				for (int d = 0; d < Math.min(row.depth, 10); d++)
					graphics.fill(x + 4 + d * INDENT, y - 1, x + 5 + d * INDENT, y + rowHeight + 1, 0x40FFFFFF);
				String text = font.plainSubstrByWidth(row.text().getString(), rowWidth - 6 - indent);
				graphics.drawString(font, text, x + 3 + indent, y + 1, row.color());
				if (hovered && row.kind == StepTree.Kind.STEP) {
					Component warning = RuleText.warning(row.step());
					if (warning != null)
						setTooltipForNextRenderPass(warning);
				}
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				if (hasShiftDown() && selected != null) {
					selectTo(row);
					highlight();
					setSelected(StepList.this.children().stream().filter(e -> e.row == selected).findFirst()
						.orElse(this));
					updateButtons();
					return true;
				}
				boolean doubleClick = Util.getMillis() - lastClick < 250 && selected == row;
				lastClick = Util.getMillis();
				select(row);
				highlight();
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
