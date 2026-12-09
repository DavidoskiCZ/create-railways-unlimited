package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.EditReplyPayload;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/**
 * A step list saved on the server on its own (an announcement, a jingle, a function): "Save" sends it and stays,
 * "Back" asks first when there are unsaved changes. A save carries the version it started from, so when someone
 * else saved in between the player chooses: overwrite theirs, or load theirs.
 */
abstract class SavedStepListScreen extends StepListScreen {
	/** As last saved or loaded; null while a new one was never saved. */
	@Nullable
	private CompoundTag saved;
	/** As it was when opened: a new one left like this has nothing to save. */
	@Nullable
	private CompoundTag pristine;

	SavedStepListScreen(Component title, Screen parent, List<Step> steps, List<AnnouncementFunction.Param> params,
		boolean inFunction, boolean editable, boolean isNew) {
		super(title, parent, steps, params, inFunction, editable, null);
		this.isNew = isNew;
	}

	private final boolean isNew;

	/** What is compared and saved, as it is now. */
	protected abstract CompoundTag content();

	/** Sends the save: {@code base} is the version it started from (null: new), {@code force} saves anyway. */
	protected abstract void send(@Nullable CompoundTag base, boolean force, Consumer<EditReplyPayload> onReply);

	/** Takes over the version someone else saved, as the server sent it. */
	protected abstract void load(CompoundTag theirs);

	/** Null when it can be saved, else the key of the message why not. */
	@Nullable
	protected String problem() {
		return null;
	}

	@Override
	protected void init() {
		if (pristine == null) {
			pristine = content();
			if (!isNew)
				saved = pristine;
		}
		super.init();
	}

	@Override
	protected Component doneLabel() {
		return Component.translatable("railways_unlimited.rules.save");
	}

	boolean dirty() {
		return pristine != null && !content().equals(saved != null ? saved : pristine);
	}

	/** "Save": sends it and stays. */
	@Override
	protected void done() {
		String problem = problem();
		if (problem != null) {
			EditorMessages.show(Component.translatable(problem), true);
			return;
		}
		confirmSave(() -> save(false));
	}

	/** Runs {@code save} once the player agrees, if there is anything to ask first; by default right away. */
	protected void confirmSave(Runnable save) {
		save.run();
	}

	/** As last saved or loaded; null while a new one was never saved. */
	@Nullable
	protected CompoundTag savedContent() {
		return saved;
	}

	private void save(boolean force) {
		AnnouncementFunction.link(steps, ClientFunctions.functions()); // calls saved before ids get them
		CompoundTag sent = content();
		send(saved, force, reply -> {
			switch (reply.status()) {
				case EditReplyPayload.OK -> {
					saved = sent;
					EditorMessages.show(Component.translatable("railways_unlimited.rules.saved_one"), false);
				}
				case EditReplyPayload.CONFLICT -> minecraft.setScreen(new ChoiceScreen(this,
					Component.translatable("railways_unlimited.rules.conflict.title"),
					Component.translatable("railways_unlimited.rules.conflict.message"), List.of(
						ChoiceScreen.choice("railways_unlimited.rules.conflict.overwrite", () -> {
							showAgain();
							save(true);
						}),
						ChoiceScreen.choice("railways_unlimited.rules.conflict.load", () -> {
							load(reply.current());
							saved = content();
							showAgain();
						}),
						ChoiceScreen.choice("railways_unlimited.rules.back", this::showAgain))));
				case EditReplyPayload.DELETED -> minecraft.setScreen(new ChoiceScreen(this,
					Component.translatable("railways_unlimited.rules.deleted.title"),
					Component.translatable("railways_unlimited.rules.deleted.message"), List.of(
						ChoiceScreen.choice("railways_unlimited.rules.deleted.save", () -> {
							showAgain();
							saved = null;
							save(true);
						}),
						ChoiceScreen.choice("railways_unlimited.rules.back", this::showAgain))));
				default -> {
					// not saved; the server said why
				}
			}
		});
	}

	/** Shows this editor again (rebuilt from what it edits). */
	protected void showAgain() {
		if (minecraft.screen == this)
			rebuildWidgets();
		else
			minecraft.setScreen(this);
	}

	/** "Back" or Escape: asks first when there is something unsaved. */
	@Override
	public void onClose() {
		if (!editable || !dirty()) {
			super.onClose();
			return;
		}
		minecraft.setScreen(new ChoiceScreen(this, Component.translatable("railways_unlimited.rules.unsaved.title"),
			Component.translatable("railways_unlimited.rules.unsaved.message"), List.of(
				ChoiceScreen.choice("railways_unlimited.rules.unsaved.leave", () -> minecraft.setScreen(parent)),
				ChoiceScreen.choice("railways_unlimited.rules.unsaved.stay", () -> minecraft.setScreen(this)))));
	}
}
