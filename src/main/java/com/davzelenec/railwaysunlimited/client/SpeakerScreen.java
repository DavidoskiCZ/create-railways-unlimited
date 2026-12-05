package com.davzelenec.railwaysunlimited.client;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.client.sound.SoundBrowserScreen;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.network.SpeakerSettingsPayload;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Speaker settings: how far it is heard and the platform number of each linked station. Sent to the server when
 * the screen closes or the test sound is played. Announcement rules come in a later phase.
 */
public class SpeakerScreen extends Screen {
	private static final int WIDTH = 240;
	private static final int VISIBLE_STATIONS = 6;
	private static final int ROW = 22;
	private static final int HIGHLIGHT_SECONDS = 10;
	private static final int STATIONS_Y = 84;

	private final BlockPos pos;
	private final List<SpeakerBlockEntity.Link> links;
	private final List<String> names = new ArrayList<>();
	private final int[] platforms;
	private int range;
	private String testSound;
	private int left;
	private int top;

	public static void open(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && mc.level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker)
			mc.setScreen(new SpeakerScreen(speaker));
	}

	private SpeakerScreen(SpeakerBlockEntity speaker) {
		super(Component.translatable("block.railways_unlimited.speaker"));
		pos = speaker.getBlockPos();
		links = speaker.links();
		platforms = new int[links.size()];
		for (int i = 0; i < links.size(); i++) {
			platforms[i] = links.get(i).platform();
			String name = speaker.stationName(links.get(i).station());
			names.add(name != null ? name : Component.translatable("railways_unlimited.speaker.screen.missing")
				.getString());
		}
		range = Mth.clamp(speaker.range(), RUServerConfig.MIN_RANGE, RUServerConfig.maxRange());
		testSound = speaker.testSound();
	}

	private int stationRows() {
		return Math.max(1, Math.min(VISIBLE_STATIONS, links.size()));
	}

	@Override
	protected void init() {
		int height = 130 + stationRows() * ROW + (links.size() > VISIBLE_STATIONS ? 12 : 0);
		left = width / 2 - WIDTH / 2;
		top = this.height / 2 - height / 2;

		int min = RUServerConfig.MIN_RANGE;
		int max = RUServerConfig.maxRange();
		addRenderableWidget(new AbstractSliderButton(left, top + 30, WIDTH, 20, Component.empty(),
			max == min ? 1 : (range - min) / (double) (max - min)) {
			{
				updateMessage();
				setTooltip(Tooltip.create(Component.translatable("railways_unlimited.speaker.screen.range_tooltip",
					max)));
			}

			@Override
			protected void updateMessage() {
				setMessage(Component.translatable("railways_unlimited.speaker.screen.range", range));
			}

			@Override
			protected void applyValue() {
				range = (int) Math.round(min + value * (max - min));
			}
		});

		addRenderableWidget(Button.builder(testSoundLabel(), b -> minecraft.setScreen(
				new SoundBrowserScreen(this, testSound, path -> testSound = path)))
			.bounds(left, top + 54, WIDTH, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speaker.screen.test_file_tooltip")))
			.build());

		int y = top + STATIONS_Y + 14;
		for (int i = 0; i < Math.min(VISIBLE_STATIONS, links.size()); i++) {
			int index = i;
			IconButton highlight = new IconButton(left, y + i * ROW + 1, 18, 18, AllIcons.I_TARGET);
			highlight.setToolTip(Component.translatable("railways_unlimited.speaker.screen.highlight"));
			highlight.withCallback(() -> highlight(index));
			addRenderableWidget(highlight);
			addRenderableWidget(Button.builder(Component.literal("-"), b -> changePlatform(index, -1))
				.bounds(left + WIDTH - 66, y + i * ROW, 20, 20).build());
			addRenderableWidget(Button.builder(Component.literal("+"), b -> changePlatform(index, 1))
				.bounds(left + WIDTH - 20, y + i * ROW, 20, 20).build());
		}

		int bottom = y + stationRows() * ROW + (links.size() > VISIBLE_STATIONS ? 12 : 0) + 8;
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speaker.screen.test"),
				b -> send(true))
			.bounds(left, bottom, WIDTH / 2 - 3, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speaker.screen.test_tooltip")))
			.build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
			.bounds(left + WIDTH / 2 + 3, bottom, WIDTH / 2 - 3, 20)
			.build());
	}

	/** Closes the screen and outlines the station for a while, so stations with the same name can be told apart. */
	private void highlight(int index) {
		onClose();
		SpeakerOutlines.highlight(links.get(index).station(), HIGHLIGHT_SECONDS * 20);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null)
			mc.player.displayClientMessage(Component.translatable(platforms[index] == 0
					? "railways_unlimited.speaker.highlighted" : "railways_unlimited.speaker.highlighted_platform",
				names.get(index), platforms[index], HIGHLIGHT_SECONDS).withStyle(ChatFormatting.GOLD), true);
	}

	private Component testSoundLabel() {
		Component file = testSound.isEmpty()
			? Component.translatable("railways_unlimited.speaker.screen.test_file_none")
			: Component.literal(testSound);
		return Component.translatable("railways_unlimited.speaker.screen.test_file", file);
	}

	private void changePlatform(int index, int delta) {
		int step = hasShiftDown() ? 10 : 1;
		platforms[index] = Mth.clamp(platforms[index] + delta * step, 0, SpeakerBlockEntity.MAX_PLATFORM);
	}

	private void send(boolean test) {
		List<BlockPos> stations = new ArrayList<>();
		List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < links.size(); i++) {
			stations.add(links.get(i).station());
			numbers.add(platforms[i]);
		}
		PacketDistributor.sendToServer(new SpeakerSettingsPayload(pos, range, testSound, stations, numbers, test));
	}

	@Override
	public void onClose() {
		send(false);
		super.onClose();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
		section(graphics, "railways_unlimited.speaker.screen.section.sound", top + 18);
		section(graphics, "railways_unlimited.speaker.screen.section.stations", top + STATIONS_Y);

		int y = top + STATIONS_Y + 14;
		if (links.isEmpty()) {
			graphics.drawWordWrap(font, Component.translatable("railways_unlimited.speaker.screen.no_stations"),
				left, y + 2, WIDTH, 0xAAAAAA);
			return;
		}
		for (int i = 0; i < Math.min(VISIBLE_STATIONS, links.size()); i++) {
			int rowY = y + i * ROW + 6;
			String name = font.plainSubstrByWidth(names.get(i), WIDTH - 164);
			graphics.drawString(font, name, left + 24, rowY, 0xFFFFFF);
			graphics.drawString(font, Component.translatable("railways_unlimited.speaker.screen.platform"),
				left + WIDTH - 72 - font.width(Component.translatable("railways_unlimited.speaker.screen.platform")),
				rowY, 0xAAAAAA);
			String number = platforms[i] == 0 ? "–" : String.valueOf(platforms[i]);
			graphics.drawCenteredString(font, number, left + WIDTH - 33, rowY, 0xFFFFFF);
		}
		if (links.size() > VISIBLE_STATIONS)
			graphics.drawString(font, Component.translatable("railways_unlimited.speaker.screen.more",
				links.size() - VISIBLE_STATIONS), left, y + VISIBLE_STATIONS * ROW + 2, 0xAAAAAA);
	}

	private void section(GuiGraphics graphics, String key, int y) {
		graphics.drawString(font, Component.translatable(key).withStyle(ChatFormatting.UNDERLINE), left, y,
			0xFFFFFF);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
