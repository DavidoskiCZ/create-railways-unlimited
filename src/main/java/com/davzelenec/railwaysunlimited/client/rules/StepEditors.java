package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.client.sound.ClientSoundCache;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Editors for the single steps. */
final class StepEditors {
	private StepEditors() {}

	/**
	 * "Play the file named like a value": a folder and the value, plus a look into the sound library so nobody has to
	 * remember the paths.
	 */
	static final class PlayByValueScreen extends EditorScreen {
		private final Step.PlayByValue step;
		private final StepListScreen.Context context;
		private final boolean editable;
		private final Consumer<Step> onDone;
		/** The library folder shown below (not part of the step). */
		@Nullable
		private String browse;

		PlayByValueScreen(Screen parent, Step.PlayByValue step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super(Component.translatable("railways_unlimited.rules.step.play_by_value"), parent);
			this.step = step;
			this.context = context;
			this.editable = editable;
			this.onDone = onDone;
		}

		@Override
		protected void done() {
			onDone.accept(step);
			super.done();
		}

		private int fieldsTop() {
			return top + 24;
		}

		private int listTop() {
			return fieldsTop() + 88;
		}

		@Override
		protected void init() {
			super.init();
			int y = fieldsTop();
			if (browse == null)
				browse = startFolder();
			EditBox folder = new EditBox(font, left + 70, y + 1, W - 70, 18, Component.empty());
			folder.setMaxLength(RulesLimits.MAX_TEXT);
			folder.setHint(Component.literal("stanice/").withStyle(ChatFormatting.DARK_GRAY));
			folder.setValue(step.folder);
			folder.setResponder(text -> step.folder = text.trim());
			folder.setTooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.play_by_value_help")));
			addRenderableWidget(folder);
			ValueChoice.add(this::addRenderableWidget, font, left + 70, y + 24, W - 70, step.value, context.locals(),
				true, value -> step.value = value);
			addRenderableWidget(new LibraryList(this, listTop(), height - 36 - listTop()));
			addBackDone(editable);
			lock(editable);
		}

		/** The step's folder when the library has it, else the top. */
		private String startFolder() {
			String prefix = step.folder.isEmpty() || step.folder.endsWith("/") ? step.folder : step.folder + "/";
			for (SoundEntry entry : ClientSoundCache.index())
				if (entry.path().startsWith(prefix))
					return prefix;
			return "";
		}

		/** Opens a folder of the library below; in an editable step it also becomes the step's folder. */
		void openFolder(String folder) {
			browse = folder;
			if (editable)
				step.folder = folder;
			rebuildWidgets();
		}

		@Override
		public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			super.render(graphics, mouseX, mouseY, partialTick);
			int y = fieldsTop();
			graphics.drawString(font, Component.translatable("railways_unlimited.rules.folder"), left, y + 6, 0xFFFFFF);
			graphics.drawString(font, Component.translatable("railways_unlimited.rules.value"), left, y + 30, 0xFFFFFF);
			graphics.drawString(font, Component.translatable("railways_unlimited.rules.library", "/" + browse), left,
				listTop() - 11, 0xAAAAAA);
			renderCheck(graphics, y + 50);
		}

		/** Which file the value leads to: only for typed text and example values, which are known in advance. */
		private void renderCheck(GuiGraphics graphics, int y) {
			String value = switch (step.value.kind()) {
				case LITERAL -> step.value.text();
				case VARIABLE -> ClientExamples.get(Variable.byKey(step.value.text()));
				case LOCAL -> "";
			};
			if (value.isEmpty())
				return;
			Set<String> files = new HashSet<>();
			for (SoundEntry entry : ClientSoundCache.index())
				files.add(entry.path());
			List<String> found = Announcer.candidates(step.folder, value, files);
			Component text;
			int color;
			if (found.isEmpty()) {
				String prefix = step.folder.isEmpty() || step.folder.endsWith("/") ? step.folder : step.folder + "/";
				text = Component.translatable("railways_unlimited.rules.file_missing_named",
					prefix + Announcer.fileName(value));
				color = 0xFF8080;
			} else if (found.size() > 1) {
				text = Component.translatable("railways_unlimited.rules.file_ambiguous", String.join(", ", found),
					found.getFirst());
				color = 0xF7CB6C;
			} else {
				text = Component.translatable("railways_unlimited.rules.file_found", found.getFirst());
				color = 0x80FF80;
			}
			graphics.drawWordWrap(font, text, left, y, W, color);
		}
	}

	/** The sound library as folders and files: clicking a folder opens it and makes it the step's folder. */
	private static final class LibraryList extends ObjectSelectionList<LibraryList.Row> {
		private final PlayByValueScreen screen;

		LibraryList(PlayByValueScreen screen, int y, int height) {
			super(Minecraft.getInstance(), EditorScreen.W, Math.max(height, 14), y, 12);
			this.screen = screen;
			setX(screen.left);
			String folder = screen.browse == null ? "" : screen.browse;
			if (!folder.isEmpty())
				addEntry(new Row("..", folder.substring(0, folder.lastIndexOf('/', folder.length() - 2) + 1), true));
			TreeSet<String> subfolders = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
			List<String> files = new ArrayList<>();
			for (SoundEntry entry : ClientSoundCache.index()) {
				if (!entry.path().startsWith(folder))
					continue;
				String rest = entry.path().substring(folder.length());
				int slash = rest.indexOf('/');
				if (slash >= 0)
					subfolders.add(rest.substring(0, slash + 1));
				else
					files.add(rest);
			}
			for (String sub : subfolders)
				addEntry(new Row(sub, folder + sub, true));
			files.sort(String.CASE_INSENSITIVE_ORDER);
			for (String file : files)
				addEntry(new Row(file, null, false));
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
			private final String label;
			@Nullable
			private final String target;
			private final boolean isFolder;

			Row(String label, @Nullable String target, boolean isFolder) {
				this.label = label;
				this.target = target;
				this.isFolder = isFolder;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				var font = Minecraft.getInstance().font;
				graphics.drawString(font, font.plainSubstrByWidth(isFolder ? "▸ " + label : label, rowWidth - 4),
					x + 2, y + 1, isFolder ? 0xF7CB6C : 0xCCCCCC);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				if (isFolder && target != null) {
					String folder = target;
					// not while the list is handling the click
					Minecraft.getInstance().tell(() -> screen.openFolder(folder));
				}
				return true;
			}

			@Override
			public Component getNarration() {
				return Component.literal(label);
			}
		}
	}

	/** A pause: a preset length or a custom one in milliseconds. */
	static final class PauseScreen extends EditorScreen {
		private final Step.Pause step;
		private final boolean editable;

		private final Consumer<Step> onDone;

		PauseScreen(Screen parent, Step.Pause step, boolean editable, Consumer<Step> onDone) {
			super(Component.translatable("railways_unlimited.rules.step.pause"), parent);
			this.step = step;
			this.editable = editable;
			this.onDone = onDone;
		}

		@Override
		protected void done() {
			onDone.accept(step);
			super.done();
		}

		@Override
		protected void init() {
			super.init();
			int y = top + 40;
			addRenderableWidget(CycleButton.<Step.Pause.Preset>builder(p -> Component.translatable(
					"railways_unlimited.rules.pause." + p.name().toLowerCase()))
				.withValues(Step.Pause.Preset.values())
				.withInitialValue(step.preset)
				.create(left, y, W, 20, Component.translatable("railways_unlimited.rules.pause_length"), (b, p) -> {
					step.preset = p;
					rebuildWidgets();
				}));
			if (step.preset == Step.Pause.Preset.CUSTOM) {
				EditBox ms = new EditBox(font, left + 110, y + 28, 80, 18, Component.empty());
				ms.setMaxLength(5);
				ms.setFilter(text -> text.chars().allMatch(Character::isDigit));
				ms.setValue(String.valueOf(step.millis));
				ms.setResponder(text -> {
					try {
						step.millis = Math.clamp(Integer.parseInt(text), 0, RulesLimits.MAX_PAUSE_MS);
					} catch (NumberFormatException ignored) {
						// empty while typing
					}
				});
				addRenderableWidget(ms);
			}
			addBackDone(editable);
			lock(editable);
		}

		@Override
		public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			super.render(graphics, mouseX, mouseY, partialTick);
			if (step.preset == Step.Pause.Preset.CUSTOM)
				graphics.drawString(font, Component.translatable("railways_unlimited.rules.milliseconds"), left,
					top + 73, 0xFFFFFF);
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.pause_help"), left, top + 100,
				W, 0xAAAAAA);
		}
	}

	/** Base of the small step editors: a few labelled rows, "Done" hands the edited copy back. */
	private abstract static class FormScreen<S extends Step> extends EditorScreen {
		protected static final int LABEL = 96;
		protected final S step;
		protected final StepListScreen.Context context;
		protected final boolean editable;
		private final Consumer<Step> onDone;
		private final List<Component> labels = new ArrayList<>();
		private final List<Integer> labelY = new ArrayList<>();
		private int helpY;

		FormScreen(String titleKey, Screen parent, S step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super(Component.translatable(titleKey), parent);
			this.step = step;
			this.context = context;
			this.editable = editable;
			this.onDone = onDone;
		}

		/** Null when the step can be handed back, else the key of the message why not. */
		@Nullable
		protected String problem() {
			return null;
		}

		@Override
		protected void done() {
			String problem = problem();
			if (problem != null) {
				EditorMessages.show(Component.translatable(problem), true);
				return;
			}
			onDone.accept(step);
			super.done();
		}

		protected abstract void addRows(int y);

		/** The help text below the rows, or null. */
		@Nullable
		protected Component help() {
			return null;
		}

		protected void label(int y, String key) {
			labels.add(Component.translatable(key));
			labelY.add(y + 6);
			helpY = Math.max(helpY, y + 30);
		}

		/** The help text goes below {@code y}. */
		protected void below(int y) {
			helpY = Math.max(helpY, y);
		}

		@Override
		protected void init() {
			super.init();
			labels.clear();
			labelY.clear();
			helpY = 0;
			addRows(top + 30);
			addBackDone(editable);
			lock(editable);
		}

		@Override
		public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			super.render(graphics, mouseX, mouseY, partialTick);
			for (int i = 0; i < labels.size(); i++)
				graphics.drawString(font, font.plainSubstrByWidth(labels.get(i).getString(), LABEL - 4), left,
					labelY.get(i), 0xFFFFFF);
			Component help = help();
			if (help != null)
				graphics.drawWordWrap(font, help, left, helpY + 4, W, 0xAAAAAA);
		}
	}

	/** "x = value" or "x = result of a function". */
	static final class SetScreen extends FormScreen<Step.Set> {
		private enum Source { VALUE, FUNCTION, BUILTIN }

		SetScreen(Screen parent, Step.Set step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super("railways_unlimited.rules.step.set", parent, step, context, editable, onDone);
		}

		private Source source() {
			return !step.fromCall ? Source.VALUE : step.call.builtin ? Source.BUILTIN : Source.FUNCTION;
		}

		@Override
		protected String problem() {
			return RulesLimits.validName(step.name) ? null : "railways_unlimited.rules.name_invalid";
		}

		@Override
		protected void addRows(int y) {
			label(y, "railways_unlimited.rules.variable");
			addRenderableWidget(ValueChoice.nameBox(font, left + LABEL, y + 1, W - LABEL, step.name,
				name -> step.name = name));
			y += 24;
			y = existingNames(y);
			label(y, "railways_unlimited.rules.set_source");
			addRenderableWidget(CycleButton.<Source>builder(s -> Component.translatable(
					"railways_unlimited.rules.set_source." + s.name().toLowerCase()))
				.withValues(Source.values())
				.withInitialValue(source())
				.displayOnlyValue()
				.create(left + LABEL, y, W - LABEL, 20, Component.empty(), (b, s) -> {
					step.fromCall = s != Source.VALUE;
					boolean builtin = s == Source.BUILTIN;
					if (step.fromCall && step.call.builtin != builtin) {
						step.call = new Step.Call();
						step.call.builtin = builtin;
					}
					rebuildWidgets();
				}));
			y += 24;
			if (!step.fromCall) {
				label(y, "railways_unlimited.rules.value");
				ValueChoice.add(this::addRenderableWidget, font, left + LABEL, y, W - LABEL, step.value,
					context.locals(), true, value -> step.value = value);
				return;
			}
			label(y, "railways_unlimited.rules.function");
			Component text = step.call.function.isEmpty()
				? Component.translatable("railways_unlimited.rules.pick_function_button") : RuleText.call(step.call);
			addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(text.getString(),
					W - LABEL - 8)), b -> {
					Screen picker = CallScreen.pick(this, this, (Step.Call) step.call.copy(), step.call.builtin,
						context, editable, call -> step.call = call);
					minecraft.setScreen(picker);
				})
				.bounds(left + LABEL, y, W - LABEL, 20).build());
		}

		/** The variables already there, as small buttons that put their name in the box; wraps onto more rows. */
		private int existingNames(int y) {
			List<String> names = context.locals();
			if (names.isEmpty())
				return y;
			label(y - 2, "railways_unlimited.rules.existing");
			int x = left + LABEL;
			for (String name : names) {
				String text = "{" + name + "}";
				int w = Math.min(font.width(text) + 8, W - LABEL);
				if (x + w > left + W) {
					x = left + LABEL;
					y += 16;
				}
				Button button = Button.builder(Component.literal(text).withColor(RuleText.SET), b -> {
					step.name = name;
					rebuildWidgets();
				}).bounds(x, y, w, 14).build();
				button.active = !name.equals(step.name);
				addRenderableWidget(button);
				x += w + 3;
			}
			return y + 20;
		}

		@Override
		protected Component help() {
			return Component.translatable("railways_unlimited.rules.set_help");
		}
	}

	/** "if ... else if ... else": the conditions of each branch; the steps are edited in the list. */
	static final class IfScreen extends FormScreen<Step.If> {
		IfScreen(Screen parent, Step.If step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super("railways_unlimited.rules.step.if", parent, step, context, editable, onDone);
		}

		@Override
		protected void addRows(int y) {
			for (int i = 0; i < step.branches.size(); i++) {
				Step.If.Branch branch = step.branches.get(i);
				label(y, i == 0 ? "railways_unlimited.rules.branch.if" : "railways_unlimited.rules.branch.else_if");
				int index = i;
				addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(
						RuleText.conditions(branch.conditions).getString(), W - LABEL - 34)) .append("…"),
						b -> minecraft.setScreen(new ConditionsScreen(this, branch.conditions, context.locals(),
							editable, conditions -> branch.conditions = conditions)))
					.bounds(left + LABEL, y, W - LABEL - 24, 20).build());
				Button delete = addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
					step.branches.remove(index);
					rebuildWidgets();
				}).bounds(left + W - 20, y, 20, 20).build());
				delete.active = step.branches.size() > 1;
				y += 24;
			}
			Button add = addRenderableWidget(Button.builder(Component.translatable(
				"railways_unlimited.rules.add_else_if"), b -> {
					step.branches.add(new Step.If.Branch());
					rebuildWidgets();
				}).bounds(left + LABEL, y, (W - LABEL) / 2 - 2, 20).build());
			add.active = step.branches.size() < RulesLimits.MAX_BRANCHES;
			addRenderableWidget(CycleButton.onOffBuilder(step.hasElse)
				.create(left + LABEL + (W - LABEL) / 2 + 2, y, (W - LABEL) / 2 - 2, 20,
					Component.translatable("railways_unlimited.rules.branch.else"), (b, on) -> step.hasElse = on));
			below(y + 26);
		}

		@Override
		protected Component help() {
			return Component.translatable("railways_unlimited.rules.if_help");
		}
	}

	/** "for each item in list". */
	static final class ForEachScreen extends FormScreen<Step.ForEach> {
		ForEachScreen(Screen parent, Step.ForEach step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super("railways_unlimited.rules.step.for_each", parent, step, context, editable, onDone);
		}

		@Override
		protected String problem() {
			return RulesLimits.validName(step.item) && (step.index.isEmpty() || RulesLimits.validName(step.index))
				? null : "railways_unlimited.rules.name_invalid";
		}

		@Override
		protected void addRows(int y) {
			label(y, "railways_unlimited.rules.list");
			ValueChoice.add(this::addRenderableWidget, font, left + LABEL, y, W - LABEL, step.list, context.locals(),
				true, value -> step.list = value);
			y += 24;
			label(y, "railways_unlimited.rules.item_variable");
			addRenderableWidget(ValueChoice.nameBox(font, left + LABEL, y + 1, W - LABEL, step.item,
				name -> step.item = name));
			y += 24;
			label(y, "railways_unlimited.rules.index_variable");
			EditBox index = ValueChoice.nameBox(font, left + LABEL, y + 1, W - LABEL, step.index,
				name -> step.index = name);
			index.setHint(Component.translatable("railways_unlimited.rules.optional").withStyle(ChatFormatting.DARK_GRAY));
			addRenderableWidget(index);
		}

		@Override
		protected Component help() {
			return Component.translatable("railways_unlimited.rules.for_each_help", RulesLimits.MAX_LIST);
		}
	}

	/** "repeat n times". */
	static final class RepeatScreen extends FormScreen<Step.Repeat> {
		RepeatScreen(Screen parent, Step.Repeat step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super("railways_unlimited.rules.step.repeat", parent, step, context, editable, onDone);
		}

		@Override
		protected String problem() {
			return step.index.isEmpty() || RulesLimits.validName(step.index) ? null
				: "railways_unlimited.rules.name_invalid";
		}

		@Override
		protected void addRows(int y) {
			label(y, "railways_unlimited.rules.times");
			ValueChoice.add(this::addRenderableWidget, font, left + LABEL, y, W - LABEL, step.count,
				context.locals(), true, value -> step.count = value);
			y += 24;
			label(y, "railways_unlimited.rules.index_variable");
			EditBox index = ValueChoice.nameBox(font, left + LABEL, y + 1, W - LABEL, step.index,
				name -> step.index = name);
			index.setHint(Component.translatable("railways_unlimited.rules.optional").withStyle(ChatFormatting.DARK_GRAY));
			addRenderableWidget(index);
		}

		@Override
		protected Component help() {
			return Component.translatable("railways_unlimited.rules.repeat_help", RulesLimits.MAX_REPEAT);
		}
	}

	/** "return value" in a function. */
	static final class ReturnScreen extends FormScreen<Step.Return> {
		ReturnScreen(Screen parent, Step.Return step, StepListScreen.Context context, boolean editable,
			Consumer<Step> onDone) {
			super("railways_unlimited.rules.step.return", parent, step, context, editable, onDone);
		}

		@Override
		protected void addRows(int y) {
			label(y, "railways_unlimited.rules.value");
			ValueChoice.add(this::addRenderableWidget, font, left + LABEL, y, W - LABEL, step.value, context.locals(),
				true, value -> step.value = value);
		}

		@Override
		protected Component help() {
			return Component.translatable("railways_unlimited.rules.return_help");
		}
	}

	/**
	 * A call of a shared or built-in function: first the function is picked, then (if it has any) its parameters
	 * get values here. "Back" here returns to the picking.
	 */
	static final class CallScreen extends EditorScreen {
		private final Screen end;
		private final Step.Call step;
		private final FunctionView function;
		private final StepListScreen.Context context;
		private final boolean editable;
		private final Consumer<Step.Call> onDone;

		/**
		 * The picker for a call; {@code end} is where the editing ends. {@code onDone} gets the call (a copy of
		 * {@code step} is edited).
		 */
		static Screen pick(Screen parent, Screen end, Step.Call original, boolean builtin,
			StepListScreen.Context context, boolean editable, Consumer<Step.Call> onDone) {
			Step.Call step = (Step.Call) original.copy();
			List<FunctionView> functions = builtin ? FunctionView.builtins() : FunctionView.users();
			FunctionView now = step.builtin == builtin ? FunctionView.forCall(step) : null;
			String current = now != null ? now.key() : step.builtin == builtin ? step.function : "";
			return new FunctionPickerScreen(parent, functions, builtin, current, (picker, f) -> {
				if (now == null || !now.key().equals(f.key()) || now.builtin() != f.builtin()) {
					step.args = new ArrayList<>(); // another function: the values were for the old one
					step.argParams = new ArrayList<>();
				}
				step.builtin = f.builtin();
				step.function = f.key();
				step.functionId = f.user() == null ? 0 : f.user().id;
				if (f.params().isEmpty() && editable) {
					step.args = new ArrayList<>();
					step.argParams = new ArrayList<>();
					onDone.accept(step);
					Minecraft.getInstance().setScreen(end);
				} else
					Minecraft.getInstance().setScreen(new CallScreen(picker, end, step, f, context, editable,
						onDone));
			});
		}

		private CallScreen(Screen picker, Screen end, Step.Call step, FunctionView function,
			StepListScreen.Context context, boolean editable, Consumer<Step.Call> onDone) {
			super(Component.translatable(function.builtin() ? "railways_unlimited.rules.builtin_call"
				: "railways_unlimited.rules.step.call"), picker);
			this.end = end;
			this.step = step;
			this.function = function;
			this.context = context;
			this.editable = editable;
			this.onDone = onDone;
			if (function.user() == null) { // built-in: by position
				List<ValueRef> args = new ArrayList<>(step.args);
				while (args.size() < function.params().size())
					args.add(ValueRef.EMPTY);
				while (args.size() > function.params().size())
					args.removeLast();
				step.args = args;
				step.argParams = new ArrayList<>();
				leftOver = 0;
				return;
			}
			// shared: one value per parameter it has now, found by the parameter's id
			leftOver = function.user().leftOver(step).size();
			List<ValueRef> args = new ArrayList<>();
			List<Long> ids = new ArrayList<>();
			for (AnnouncementFunction.Param p : function.user().params) {
				ValueRef arg = step.arg(p.id());
				args.add(arg == null ? ValueRef.EMPTY : arg);
				ids.add(p.id());
			}
			step.args = args;
			step.argParams = ids;
		}

		/** Values the call handed to parameters the function no longer has; saving here leaves them out. */
		private final int leftOver;

		@Override
		protected void done() {
			onDone.accept(step);
			minecraft.setScreen(end);
		}

		@Override
		protected void init() {
			super.init();
			int argsY = argsTop();
			for (int i = 0; i < function.params().size(); i++) {
				int index = i;
				ValueChoice.add(this::addRenderableWidget, font, left + 110, argsY + i * 24, W - 110,
					step.args.get(i), context.locals(), true, value -> step.args.set(index, value));
			}
			addBackDone(editable);
			lock(editable);
		}

		/** Arguments start below the name and description. */
		private int argsTop() {
			int y = top + 40;
			if (!function.description().isEmpty())
				y += font.wordWrapHeight(Component.literal(function.description()), W) + 6;
			return y + 14;
		}

		@Override
		public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			super.render(graphics, mouseX, mouseY, partialTick);
			graphics.drawString(font, function.signature(), left, top + 24, function.color());
			if (!function.description().isEmpty())
				graphics.drawWordWrap(font, Component.literal(function.description()), left, top + 38, W, 0xAAAAAA);
			int argsY = argsTop();
			graphics.drawString(font, Component.translatable("railways_unlimited.rules.arguments"), left, argsY - 12,
				0xFFFFFF);
			for (int i = 0; i < function.params().size(); i++)
				graphics.drawString(font, font.plainSubstrByWidth(function.paramLabel(i), 106), left,
					argsY + i * 24 + 6, 0xAAAAAA);
			int y = argsY + function.params().size() * 24 + 4;
			if (function.user() != null && function.user().params.stream().anyMatch(p -> !p.fallback().isEmpty())) {
				Component help = Component.translatable("railways_unlimited.rules.args_default_help");
				graphics.drawWordWrap(font, help, left, y, W, 0x888888);
				y += font.wordWrapHeight(help, W) + 4;
			}
			if (leftOver > 0)
				graphics.drawWordWrap(font, Component.translatable("railways_unlimited.rules.args_left_over", leftOver),
					left, y, W, RuleText.PROBLEM);
		}
	}
}
