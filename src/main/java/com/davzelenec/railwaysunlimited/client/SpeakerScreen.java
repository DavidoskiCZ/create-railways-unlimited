package com.davzelenec.railwaysunlimited.client;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.client.rules.EditorMessages;
import com.davzelenec.railwaysunlimited.client.rules.RulesScreen;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.network.SpeakerSettingsPayload;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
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
 * Speaker settings: how far it is heard, the platform number of each linked station, the announcements, and copying
 * all that to other speakers. Sent to the server when the screen closes.
 */
public class SpeakerScreen extends Screen {
	private static final int WIDTH = 240;
	private static final int VISIBLE_STATIONS = 6;
	private static final int ROW = 22;
	private static final int HIGHLIGHT_SECONDS = 10;
	private static final int STATIONS_Y = 84;

	private final SpeakerRef ref;
	private final boolean editable;
	private final List<SpeakerBlockEntity.Link> links;
	private final List<String> names = new ArrayList<>();
	private final int[] platforms;
	private int range;
	private final int version;
	/** Settings were pasted: show the speaker's new state as soon as the server sends it. */
	private boolean reloadWhenUpdated;
	private int left;
	private int top;

	/** A speaker block in the world. */
	public static void open(BlockPos pos) {
		open(SpeakerRef.block(pos), ClientSpeakers.canEdit());
	}

	public static void open(SpeakerRef ref, boolean editable) {
		SpeakerBlockEntity speaker = ClientSpeakers.get(ref);
		if (speaker != null)
			Minecraft.getInstance().setScreen(new SpeakerScreen(ref, speaker, editable));
	}

	private SpeakerScreen(SpeakerRef ref, SpeakerBlockEntity speaker, boolean editable) {
		super(Component.translatable(ref.onTrain() ? "railways_unlimited.speaker.screen.title_train"
			: "block.railways_unlimited.speaker"));
		this.ref = ref;
		this.editable = editable;
		links = speaker.links();
		platforms = new int[links.size()];
		for (int i = 0; i < links.size(); i++) {
			platforms[i] = links.get(i).platform();
			String name = speaker.stationName(links.get(i).station());
			names.add(name != null ? name : Component.translatable("railways_unlimited.speaker.screen.missing")
				.getString());
		}
		range = Mth.clamp(speaker.range(), RUServerConfig.MIN_RANGE, RUServerConfig.maxRange());
		version = speaker.clientVersion();
	}

	private int stationRows() {
		return Math.max(1, Math.min(VISIBLE_STATIONS, links.size()));
	}

	/** Without stations a note is shown instead of the list; it may wrap to several lines. */
	private Component note() {
		return Component.translatable(ref.onTrain() ? "railways_unlimited.speaker.screen.on_train"
			: "railways_unlimited.speaker.screen.no_stations");
	}

	/** Height of the stations part: the rows, or the wrapped note. */
	private int stationsHeight() {
		if (links.isEmpty())
			return Math.max(ROW, font.split(note(), WIDTH).size() * font.lineHeight + 4);
		return stationRows() * ROW + (links.size() > VISIBLE_STATIONS ? 12 : 0);
	}

	@Override
	protected void init() {
		int height = 130 + stationsHeight();
		left = width / 2 - WIDTH / 2;
		top = this.height / 2 - height / 2;

		int min = RUServerConfig.MIN_RANGE;
		int max = RUServerConfig.maxRange();
		// speakers on trains move with them: their range is not drawn
		int sliderWidth = ref.onTrain() ? WIDTH : WIDTH - 22;
		AbstractSliderButton slider = addRenderableWidget(new AbstractSliderButton(left, top + 30, sliderWidth, 20,
			Component.empty(),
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
				SpeakerRanges.preview(ref.pos(), range);
			}
		});
		slider.active = editable;
		if (!ref.onTrain()) {
			SpeakerRanges.preview(ref.pos(), range);
			SpeakerBlockEntity speaker = ClientSpeakers.get(ref);
			boolean shown = speaker != null && SpeakerRanges.showing(speaker);
			Button ranges = new Button(left + WIDTH - 20, top + 30, 20, 20, Component.empty(), b -> {
				SpeakerBlockEntity current = ClientSpeakers.get(ref);
				if (current != null) {
					SpeakerRanges.toggle(current);
					rebuildWidgets();
				}
			}, supplier -> Component.translatable(shown ? "railways_unlimited.speaker.screen.hide_ranges"
				: "railways_unlimited.speaker.screen.show_ranges")) {
				@Override
				protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
					super.renderWidget(graphics, mouseX, mouseY, partialTick);
					ring(graphics, getX() + width / 2, getY() + height / 2, shown ? 0xFF68C586 : 0xFFC0C0C0);
				}
			};
			ranges.setTooltip(Tooltip.create(Component.translatable(shown
				? "railways_unlimited.speaker.screen.hide_ranges" : "railways_unlimited.speaker.screen.show_ranges")));
			addRenderableWidget(ranges);
		}

		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speaker.screen.rules"),
				b -> openRules())
			.bounds(left, top + 54, WIDTH, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speaker.screen.rules_tooltip")))
			.build());

		int y = top + STATIONS_Y + 14;
		for (int i = 0; i < Math.min(VISIBLE_STATIONS, links.size()); i++) {
			int index = i;
			IconButton highlight = new IconButton(left, y + i * ROW + 1, 18, 18, AllIcons.I_TARGET);
			highlight.setToolTip(Component.translatable("railways_unlimited.speaker.screen.highlight"));
			highlight.withCallback(() -> highlight(index));
			addRenderableWidget(highlight);
			addRenderableWidget(Button.builder(Component.literal("-"), b -> changePlatform(index, -1))
				.bounds(left + WIDTH - 66, y + i * ROW, 20, 20).build()).active = editable;
			addRenderableWidget(Button.builder(Component.literal("+"), b -> changePlatform(index, 1))
				.bounds(left + WIDTH - 20, y + i * ROW, 20, 20).build()).active = editable;
		}

		int bottom = y + stationsHeight() + 8;
		int third = (WIDTH - 8) / 3;
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speaker.copy"), b -> copy())
			.bounds(left, bottom, third, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speaker.copy_tooltip")))
			.build());
		Button paste = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speaker.paste"),
				b -> openPaste())
			.bounds(left + third + 4, bottom, third, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speaker.paste_tooltip")))
			.build());
		paste.active = editable && SpeakerClipboard.get() != null && !reloadWhenUpdated;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
			.bounds(left + 2 * (third + 4), bottom, third, 20)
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

	/** The announcement editor; settings typed here so far are sent first so nothing is lost. */
	private void openRules() {
		send();
		SpeakerBlockEntity speaker = ClientSpeakers.get(ref);
		if (speaker != null)
			minecraft.setScreen(new RulesScreen(this, ref, !links.isEmpty(), editable, speaker.rules(),
				speaker.jingles()));
	}

	/** Copies what this screen shows (unsaved range and platforms included) and the announcements. */
	private void copy() {
		SpeakerBlockEntity speaker = ClientSpeakers.get(ref);
		if (minecraft.level == null || speaker == null)
			return;
		List<BlockPos> stations = new ArrayList<>();
		List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < links.size(); i++) {
			stations.add(links.get(i).station());
			numbers.add(platforms[i]);
		}
		SpeakerClipboard.set(new SpeakerClipboard.Copy(minecraft.level.dimension().location(), range, stations,
			numbers, List.copyOf(names), Rule.copyAll(speaker.rules()), speaker.jingles().copy()));
		EditorMessages.show(Component.translatable("railways_unlimited.speaker.copied"), false);
		rebuildWidgets();
	}

	private void openPaste() {
		SpeakerClipboard.Copy copy = SpeakerClipboard.get();
		if (copy == null || minecraft.level == null)
			return;
		send();
		minecraft.setScreen(new SpeakerPasteScreen(this, ref, copy,
			copy.dimension().equals(minecraft.level.dimension().location())));
	}

	void reloadWhenUpdated() {
		reloadWhenUpdated = true;
	}

	@Override
	public void tick() {
		SpeakerBlockEntity speaker = ClientSpeakers.get(ref);
		if (reloadWhenUpdated && speaker != null && speaker.clientVersion() != version)
			minecraft.setScreen(new SpeakerScreen(ref, speaker, editable));
	}

	private void changePlatform(int index, int delta) {
		int step = hasShiftDown() ? 10 : 1;
		platforms[index] = Mth.clamp(platforms[index] + delta * step, 0, SpeakerBlockEntity.MAX_PLATFORM);
	}

	private void send() {
		if (!editable)
			return;
		List<BlockPos> stations = new ArrayList<>();
		List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < links.size(); i++) {
			stations.add(links.get(i).station());
			numbers.add(platforms[i]);
		}
		PacketDistributor.sendToServer(new SpeakerSettingsPayload(ref, range, stations, numbers));
	}

	/** A plain circle (radius 5, 1 pixel thick, with a shadow) centered at {@code cx, cy}: the range icon. */
	private static void ring(GuiGraphics graphics, int cx, int cy, int color) {
		for (int dx = -6; dx <= 6; dx++)
			for (int dy = -6; dy <= 6; dy++) {
				double d = Math.sqrt(dx * dx + dy * dy);
				if (Math.abs(d - 5) <= 0.5) {
					graphics.fill(cx + dx, cy + dy + 1, cx + dx + 1, cy + dy + 2, 0xFF3F3F3F);
					graphics.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
				}
			}
	}

	@Override
	public void removed() {
		SpeakerRanges.preview(null, -1);
		super.removed();
	}

	@Override
	public void onClose() {
		// right after a paste this screen still shows the old settings: they must not overwrite the pasted ones
		if (!reloadWhenUpdated)
			send();
		super.onClose();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
		// drawn above everything else (it sits on a higher layer)
		EditorMessages.render(graphics, font, left, top - 4, WIDTH);
		section(graphics, "railways_unlimited.speaker.screen.section.sound", top + 18);
		section(graphics, "railways_unlimited.speaker.screen.section.stations", top + STATIONS_Y);

		int y = top + STATIONS_Y + 14;
		if (!editable)
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.speaker.screen.read_only"),
				width / 2, top + 9, 0xFF8080);
		if (links.isEmpty()) {
			graphics.drawWordWrap(font, note(), left, y + 2, WIDTH, 0xAAAAAA);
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
