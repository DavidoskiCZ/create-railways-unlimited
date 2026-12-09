package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.EditReplyPayload;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.ChatFormatting;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** A function: its name and parameters above, its steps below. "Save" saves just this one. */
class FunctionEditScreen extends SavedStepListScreen {
	private final AnnouncementFunction function;

	/** Edits a copy of {@code original}; {@code isNew}: not on the server yet. */
	FunctionEditScreen(Screen parent, AnnouncementFunction original, boolean editable, boolean isNew) {
		this(parent, original.copy(), editable, isNew, true);
	}

	private FunctionEditScreen(Screen parent, AnnouncementFunction function, boolean editable, boolean isNew,
		boolean copied) {
		super(Component.translatable("railways_unlimited.rules.function_title"), parent, function.body,
			function.params, true, editable, isNew);
		this.function = function;
	}

	@Override
	protected String problem() {
		return RulesLimits.validName(function.name) ? null : "railways_unlimited.rules.name_invalid";
	}

	@Override
	protected CompoundTag content() {
		return function.content();
	}

	@Override
	protected void send(@Nullable CompoundTag base, boolean force, Consumer<EditReplyPayload> onReply) {
		CompoundTag op = EditRequests.op("save_function");
		op.put("Function", function.write());
		if (base != null)
			op.put("Base", base);
		op.putBoolean("Force", force);
		EditRequests.function(op, onReply);
	}

	/** Parameters removed since the last save that calls still hand values to: asks before saving. */
	@Override
	protected void confirmSave(Runnable save) {
		CompoundTag saved = savedContent();
		if (saved == null) {
			save.run();
			return;
		}
		List<Long> removed = new ArrayList<>();
		for (AnnouncementFunction.Param p : AnnouncementFunction.read(saved).params)
			if (function.params.stream().noneMatch(q -> q.id() == p.id()))
				removed.add(p.id());
		if (removed.isEmpty()) {
			save.run();
			return;
		}
		long[] ids = removed.stream().mapToLong(Long::longValue).toArray();
		UsagesScreen.request(function.id, ids, usages -> {
			int calls = UsagesScreen.calls(usages);
			if (calls == 0) {
				save.run();
				return;
			}
			Component subtitle = Component.literal("ƒ " + function.name);
			minecraft.setScreen(new ChoiceScreen(this, Component.translatable("railways_unlimited.rules.removed_params.title"),
				Component.translatable("railways_unlimited.rules.removed_params.message", calls, usages.size()), List.of(
					ChoiceScreen.choice("railways_unlimited.rules.save", () -> {
						showAgain();
						save.run();
					}),
					ChoiceScreen.choice("railways_unlimited.rules.usages.show", () -> minecraft.setScreen(
						new UsagesScreen(minecraft.screen, subtitle, usages))),
					ChoiceScreen.choice("railways_unlimited.rules.back", this::showAgain))));
		});
	}

	@Override
	protected void load(CompoundTag theirs) {
		AnnouncementFunction loaded = AnnouncementFunction.read(theirs);
		function.name = loaded.name;
		function.description = loaded.description;
		// the step editors hold these lists: change them, do not replace them
		function.params.clear();
		function.params.addAll(loaded.params);
		function.body.clear();
		function.body.addAll(loaded.body);
	}

	@Override
	protected int headerHeight() {
		return 60;
	}

	@Override
	protected void initHeader(int y) {
		EditBox name = new EditBox(font, left + 60, y + 1, W / 2 - 64, 18, Component.empty());
		name.setMaxLength(RulesLimits.MAX_NAME);
		name.setFilter(text -> text.chars().allMatch(RulesLimits::nameChar));
		name.setValue(function.name);
		name.setResponder(text -> function.name = text);
		name.active = editable;
		addRenderableWidget(name);
		EditBox description = new EditBox(font, left + 60, y + 25, W - 60, 18, Component.empty());
		description.setMaxLength(RulesLimits.MAX_TEXT);
		description.setHint(Component.translatable("railways_unlimited.rules.description_hint")
			.withStyle(ChatFormatting.DARK_GRAY));
		description.setValue(function.description);
		description.setResponder(text -> function.description = text);
		description.active = editable;
		addRenderableWidget(description);
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.params_button",
				function.params.size()),
			b -> minecraft.setScreen(new ParamsScreen(this, function, editable, params -> {
				// the step editors hold this list: change it, do not replace it
				function.params.clear();
				function.params.addAll(params);
			})))
			.bounds(left + W / 2 + 2, y, W / 2 - 2, 20).build());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.name"), left, top + 22, 0xFFFFFF);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.description"), left, top + 46,
			0xFFFFFF);
		graphics.drawString(font, Component.translatable("railways_unlimited.rules.steps"), left, top + 16 + 52,
			0xAAAAAA);
	}
}
