package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.EditReplyPayload;
import com.davzelenec.railwaysunlimited.speaker.RulesEditing;

import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** One jingle (intro, separator or outro): its steps, with a button to hear it alone. "Save" saves just this one. */
class JingleEditScreen extends SavedStepListScreen {
	private final RulesScreen rules;
	private final Jingles.Part part;

	JingleEditScreen(RulesScreen parent, Jingles.Part part, List<Step> steps) {
		super(Component.translatable(part.translationKey()), parent, Step.copySteps(steps), List.of(),
			false, parent.editable, false);
		this.rules = parent;
		this.part = part;
	}

	@Override
	protected CompoundTag content() {
		return RulesEditing.steps(steps);
	}

	@Override
	protected void send(@Nullable CompoundTag base, boolean force, Consumer<EditReplyPayload> onReply) {
		CompoundTag op = EditRequests.op("save_jingle");
		op.putString("Part", part.name());
		op.put("Steps", content());
		if (base != null)
			op.put("Base", base);
		op.putBoolean("Force", force);
		EditRequests.rules(rules.ref, op, onReply);
	}

	@Override
	protected void load(CompoundTag theirs) {
		steps.clear();
		steps.addAll(Step.readSteps(theirs.getList("Steps", Tag.TAG_COMPOUND), 0));
	}

	@Override
	protected int headerHeight() {
		return 34;
	}

	@Override
	protected void initHeader(int y) {
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.try"),
				b -> rules.tryJingle(steps))
			.bounds(left + W - 100, y, 100, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.jingle.try_tooltip")))
			.build()).active = editable;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawWordWrap(font, Component.translatable(part.translationKey() + ".help"), left, top + 18,
			W - 108, 0xAAAAAA);
	}
}
