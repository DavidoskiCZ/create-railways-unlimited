package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.EditReplyPayload;

import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** One announcement: its trigger and conditions above, its steps below. "Save" saves just this one. */
class RuleEditScreen extends SavedStepListScreen {
	private final RulesScreen rules;
	private final Rule rule;

	/** Edits a copy of {@code original}; {@code isNew}: not on the server yet. */
	RuleEditScreen(RulesScreen parent, Rule original, boolean isNew) {
		this(parent, original.copy(), isNew, true);
	}

	private RuleEditScreen(RulesScreen parent, Rule rule, boolean isNew, boolean copied) {
		super(Component.translatable("railways_unlimited.rules.rule"), parent, rule.steps, List.of(), false,
			parent.editable, isNew);
		this.rules = parent;
		this.rule = rule;
	}

	@Override
	protected CompoundTag content() {
		return rule.content();
	}

	@Override
	protected void send(@Nullable CompoundTag base, boolean force, Consumer<EditReplyPayload> onReply) {
		CompoundTag op = EditRequests.op("save_rule");
		op.put("Rule", rule.write());
		if (base != null)
			op.put("Base", base);
		op.putBoolean("Force", force);
		EditRequests.rules(rules.ref, op, onReply);
	}

	@Override
	protected void load(CompoundTag theirs) {
		Rule loaded = Rule.read(theirs);
		rule.trigger = loaded.trigger;
		rule.conditions = loaded.conditions;
		// the list shows this very list: change it, do not replace it
		rule.steps.clear();
		rule.steps.addAll(loaded.steps);
	}

	@Override
	protected int headerHeight() {
		return 60;
	}

	@Override
	protected void initHeader(int y) {
		Trigger t = rule.trigger;
		int before = children().size();
		List<Trigger.Type> types = new ArrayList<>(Arrays.stream(Trigger.Type.values())
			.filter(type -> type.station == rules.stationMode && type.available()).toList());
		// a trigger of the other kind (e.g. the speaker lost its stations) is kept, never silently changed
		if (!types.contains(t.type))
			types.addFirst(t.type);
		addRenderableWidget(CycleButton.<Trigger.Type>builder(type -> Component.translatable(type.translationKey()))
			.withValues(types)
			.withInitialValue(t.type)
			.displayOnlyValue()
			.create(left, y, W - 128, 20, Component.empty(), (b, type) -> {
				t.type = type;
				t.amount = Math.max(t.amount, type.minAmount());
				if (!type.distance)
					t.unit = Trigger.Unit.SECONDS;
				rebuildWidgets();
			}));
		if (t.type.hasAmount()) {
			EditBox amount = new EditBox(font, left + W - 124, y + 1, 50, 18, Component.empty());
			amount.setMaxLength(4);
			amount.setFilter(text -> text.chars().allMatch(Character::isDigit));
			amount.setValue(String.valueOf(t.amount));
			amount.setResponder(text -> {
				try {
					t.amount = Math.clamp(Integer.parseInt(text), t.type.minAmount(), 3600);
				} catch (NumberFormatException ignored) {
					// empty while typing
				}
			});
			addRenderableWidget(amount);
			CycleButton<Trigger.Unit> unit = CycleButton.<Trigger.Unit>builder(u -> Component.translatable(
					"railways_unlimited.rules.unit." + u.name().toLowerCase()))
				.withValues(t.type.distance ? List.of(Trigger.Unit.values()) : List.of(Trigger.Unit.SECONDS))
				.withInitialValue(t.unit)
				.displayOnlyValue()
				.create(left + W - 70, y, 70, 20, Component.empty(), (b, u) -> t.unit = u);
			addRenderableWidget(unit);
		}
		// read-only: the trigger stays as it is (the conditions can still be looked at)
		if (!editable)
			for (int i = before; i < children().size(); i++)
				if (children().get(i) instanceof net.minecraft.client.gui.components.AbstractWidget w)
					w.active = false;
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.conditions_button",
				rule.conditions.list.size()),
			b -> minecraft.setScreen(new ConditionsScreen(this, rule.conditions, List.of(), editable,
				conditions -> rule.conditions = conditions)))
			.bounds(left, y + 26, W / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.try"),
				b -> rules.tryRule(rule))
			.bounds(left + W / 2 + 2, y + 26, W / 2 - 2, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.try_tooltip")))
			.build()).active = editable;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		if (!rule.trigger.type.playsFor(rules.stationMode))
			graphics.drawString(font, Component.translatable(rules.stationMode
				? "railways_unlimited.rules.trigger_train_only" : "railways_unlimited.rules.trigger_needs_station"),
				left, top + 16 + 52, 0xFF8080);
		else
			graphics.drawString(font, Component.translatable("railways_unlimited.rules.steps"), left, top + 16 + 52,
				0xAAAAAA);
	}
}
