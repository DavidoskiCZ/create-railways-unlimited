package com.davzelenec.railwaysunlimited.client;

import com.davzelenec.railwaysunlimited.network.SpeakerPastePayload;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Chooses which parts of the copied settings to paste onto this speaker. Everything is ticked at first. */
class SpeakerPasteScreen extends Screen {
	private static final int WIDTH = 260;
	private final SpeakerScreen parent;
	private final SpeakerRef ref;
	private final SpeakerClipboard.Copy copy;
	private final boolean sameDimension;
	private boolean rules = true;
	private boolean range = true;
	private boolean stations;
	private boolean platforms;
	private Checkbox platformsBox;

	SpeakerPasteScreen(SpeakerScreen parent, SpeakerRef ref, SpeakerClipboard.Copy copy, boolean sameDimension) {
		super(Component.translatable("railways_unlimited.speaker.paste.title"));
		this.parent = parent;
		this.ref = ref;
		this.copy = copy;
		this.sameDimension = sameDimension;
		stations = canTakeStations();
		platforms = stations;
	}

	/** Speakers on trains have no stations. */
	private boolean canTakeStations() {
		return sameDimension && !copy.stations().isEmpty() && !ref.onTrain();
	}

	@Override
	protected void init() {
		int left = width / 2 - WIDTH / 2;
		int y = height / 2 - 60;
		addRenderableWidget(Checkbox.builder(Component.translatable("railways_unlimited.speaker.paste.rules",
				copy.rules().size()), font)
			.pos(left, y).selected(rules).onValueChange((box, value) -> rules = value).build());
		addRenderableWidget(Checkbox.builder(Component.translatable("railways_unlimited.speaker.paste.range",
				copy.range()), font)
			.pos(left, y + 24).selected(range).onValueChange((box, value) -> range = value).build());
		String names = String.join(", ", copy.names());
		Checkbox stationsBox = addRenderableWidget(Checkbox.builder(Component.translatable(
				"railways_unlimited.speaker.paste.stations", copy.stations().size(),
				font.plainSubstrByWidth(names, WIDTH - 120)), font)
			.pos(left, y + 48).selected(stations).onValueChange((box, value) -> {
				stations = value;
				platformsBox.active = value;
			}).build());
		stationsBox.active = canTakeStations();
		platformsBox = addRenderableWidget(Checkbox.builder(Component.translatable(
				"railways_unlimited.speaker.paste.platforms"), font)
			.pos(left + 20, y + 72).selected(platforms).onValueChange((box, value) -> platforms = value).build());
		platformsBox.active = stations;

		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speaker.paste"), b -> paste())
			.bounds(left, y + 110, WIDTH / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
			.bounds(left + WIDTH / 2 + 2, y + 110, WIDTH / 2 - 2, 20).build());
	}

	private void paste() {
		CompoundTag tag = new CompoundTag();
		if (rules) {
			tag.put("Rules", Rule.writeAll(copy.rules()));
			tag.put("Jingles", copy.jingles().write());
		}
		PacketDistributor.sendToServer(new SpeakerPastePayload(ref, rules, range, stations, stations && platforms,
			copy.range(), copy.stations(), copy.platforms(), tag));
		parent.reloadWhenUpdated();
		minecraft.setScreen(parent);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int left = width / 2 - WIDTH / 2;
		int y = height / 2 - 60;
		graphics.drawCenteredString(font, title, width / 2, y - 30, 0xFFFFFF);
		if (!sameDimension && !copy.stations().isEmpty())
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.speaker.paste.other_dimension"),
				left, y + 94, WIDTH, 0xFF8080);
		else if (stations)
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.speaker.paste.stations_help"),
				left, y + 94, WIDTH, 0x888888);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
