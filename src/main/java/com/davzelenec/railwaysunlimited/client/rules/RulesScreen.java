package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;

import com.davzelenec.railwaysunlimited.network.SpeakerRulesPayload;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The announcements of a speaker group. Edits a copy; "Save" sends it to the server, which updates every speaker of
 * the group, "Cancel" drops the changes.
 */
public class RulesScreen extends EditorScreen {
	final SpeakerRef ref;
	/** Linked to stations (station triggers) or not (train triggers). */
	final boolean stationMode;
	/** False: the player may only look. */
	final boolean editable;
	private final List<Rule> rules;
	private final Jingles jingles;
	private int selected = -1;
	private Button editButton;
	private Button upButton;
	private Button downButton;
	private Button deleteButton;
	private Button toggleButton;

	public RulesScreen(Screen parent, SpeakerRef ref, boolean stationMode, boolean editable, List<Rule> rules,
		Jingles jingles) {
		super(Component.translatable("railways_unlimited.rules.title"), parent);
		this.ref = ref;
		this.stationMode = stationMode;
		this.editable = editable;
		this.rules = Rule.copyAll(rules);
		this.jingles = jingles.copy();
	}

	@Override
	protected void init() {
		super.init();
		addRenderableWidget(new RuleList(minecraft, W, height - 134 - (top + 30), top + 30));

		// jingles around a run of announcements
		int jy = height - 98;
		int third = (W - 8) / 3;
		Jingles.Part[] parts = Jingles.Part.values();
		for (int i = 0; i < parts.length; i++) {
			Jingles.Part part = parts[i];
			int count = jingles.get(part).size();
			addRenderableWidget(Button.builder(Component.translatable(part.translationKey())
						.append(count == 0 ? "" : " (" + count + ")"),
					b -> minecraft.setScreen(new JingleEditScreen(this, part, jingles.get(part),
						steps -> jingles.set(part, steps))))
				.bounds(left + i * (third + 4), jy, third, 20)
				.tooltip(Tooltip.create(Component.translatable(part.translationKey() + ".help")))
				.build());
		}

		int by = height - 74;
		int fifth = (W - 16) / 5;
		Button add = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.add_rule"),
			b -> {
				Rule rule = new Rule();
				rule.trigger.type = stationMode ? Trigger.Type.STATION_TRAIN_APPROACHING
					: Trigger.Type.TRAIN_APPROACHING_STATION;
				// added only when its editor is confirmed
				minecraft.setScreen(new RuleEditScreen(this, rule, edited -> {
					rules.add(edited);
					selected = rules.size() - 1;
				}));
			}).bounds(left, by, fifth, 20).build());
		add.active = editable && rules.size() < RulesLimits.MAX_RULES;
		editButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.edit"),
			b -> edit()).bounds(left + fifth + 4, by, fifth, 20).build());
		toggleButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.toggle"),
			b -> {
				rules.get(selected).enabled = !rules.get(selected).enabled;
				updateButtons();
			}).bounds(left + 2 * (fifth + 4), by, fifth, 20).build());
		upButton = addRenderableWidget(Button.builder(Component.literal("↑"), b -> move(-1))
			.bounds(left + 3 * (fifth + 4), by, fifth / 2 - 2, 20).build());
		downButton = addRenderableWidget(Button.builder(Component.literal("↓"), b -> move(1))
			.bounds(left + 3 * (fifth + 4) + fifth / 2 + 2, by, fifth / 2 - 2, 20).build());
		deleteButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.delete"),
			b -> {
				rules.remove(selected);
				selected = Math.min(selected, rules.size() - 1);
				rebuildWidgets();
			}).bounds(left + 4 * (fifth + 4), by, fifth, 20).build());

		int third2 = (W - 8) / 3;
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.functions"),
			b -> minecraft.setScreen(new FunctionsScreen(this))).bounds(left, by + 24, third2, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.builtins"),
				b -> minecraft.setScreen(FunctionPickerScreen.browseBuiltins(this)))
			.bounds(left + third2 + 4, by + 24, third2, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.builtins.tooltip")))
			.build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.examples"),
			b -> minecraft.setScreen(new ExamplesScreen(this))).bounds(left + 2 * (third2 + 4), by + 24, third2, 20)
			.build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.save"), b -> save())
			.bounds(left, by + 48, W / 2 - 2, 20).build()).active = editable;
		addRenderableWidget(Button.builder(back(), b -> onClose())
			.bounds(left + W / 2 + 2, by + 48, W / 2 - 2, 20).build());
		updateButtons();
	}

	private void updateButtons() {
		boolean has = selected >= 0 && selected < rules.size();
		editButton.active = has;
		editButton.setMessage(Component.translatable(editable ? "railways_unlimited.rules.edit"
			: "railways_unlimited.rules.view"));
		toggleButton.active = editable && has;
		if (has)
			toggleButton.setMessage(Component.translatable(rules.get(selected).enabled
				? "railways_unlimited.rules.disable" : "railways_unlimited.rules.enable"));
		upButton.active = editable && has && selected > 0;
		downButton.active = editable && has && selected < rules.size() - 1;
		deleteButton.active = editable && has;
	}

	private void edit() {
		int index = selected;
		if (index >= 0 && index < rules.size())
			minecraft.setScreen(new RuleEditScreen(this, rules.get(index), edited -> rules.set(index, edited)));
	}

	private void move(int delta) {
		int target = selected + delta;
		if (selected < 0 || target < 0 || target >= rules.size())
			return;
		rules.add(target, rules.remove(selected));
		selected = target;
		rebuildWidgets();
	}

	private void save() {
		CompoundTag tag = new CompoundTag();
		tag.put("Rules", Rule.writeAll(rules));
		tag.put("Jingles", jingles.write());
		PacketDistributor.sendToServer(new SpeakerRulesPayload(ref, tag, new CompoundTag(), false));
		onClose();
	}

	/** Plays one rule now, unsaved changes included, with the example values. */
	void tryRule(Rule rule) {
		CompoundTag tag = new CompoundTag();
		tag.put("Rules", Rule.writeAll(List.of(rule)));
		tag.put("Jingles", jingles.write()); // heard as it will sound: intro, the rule, outro
		PacketDistributor.sendToServer(new SpeakerRulesPayload(ref, tag, ClientExamples.write(), true));
	}

	/** Plays one jingle alone, unsaved changes included. */
	void tryJingle(List<Step> steps) {
		Rule rule = new Rule();
		rule.steps = Step.copySteps(steps);
		CompoundTag tag = new CompoundTag();
		tag.put("Rules", Rule.writeAll(List.of(rule)));
		PacketDistributor.sendToServer(new SpeakerRulesPayload(ref, tag, ClientExamples.write(), true));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, Component.translatable(stationMode ? "railways_unlimited.rules.mode_station"
			: "railways_unlimited.rules.mode_train"), width / 2, top + 14, 0x888888);
		if (rules.isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.rules.no_rules"), width / 2,
				top + 60, 0x888888);
	}

	private final class RuleList extends ObjectSelectionList<RuleList.Row> {
		RuleList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 26);
			setX(left);
			for (int i = 0; i < rules.size(); i++)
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
				Rule rule = rules.get(index);
				int color = rule.enabled ? 0xFFFFFF : 0x777777;
				graphics.drawString(font, font.plainSubstrByWidth(RuleText.rule(rule, index).getString(), rowWidth - 6),
					x + 3, y + 2, color);
				String steps = rule.steps.isEmpty() ? Component.translatable("railways_unlimited.rules.no_steps").getString()
					: RuleText.step(rule.steps.getFirst()).getString()
						+ (rule.steps.size() > 1 ? "  … +" + (rule.steps.size() - 1) : "");
				if (!rule.enabled)
					steps = Component.translatable("railways_unlimited.rules.disabled").getString() + "  " + steps;
				if (rule.trigger.type.station != stationMode)
					steps = Component.translatable("railways_unlimited.rules.wont_play").getString() + "  " + steps;
				graphics.drawString(font, font.plainSubstrByWidth(steps, rowWidth - 14), x + 11, y + 13, 0x888888);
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
				return RuleText.rule(rules.get(index), index);
			}
		}
	}
}
