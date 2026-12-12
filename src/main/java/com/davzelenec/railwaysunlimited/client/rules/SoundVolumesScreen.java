package com.davzelenec.railwaysunlimited.client.rules;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.AudioDecoders;
import com.davzelenec.railwaysunlimited.client.sound.ClientSoundCache;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerPlayback;
import com.davzelenec.railwaysunlimited.network.SoundVolumesPayload;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The volume of each sound file of the server's library, to even out recordings that are too loud or too quiet.
 * Folders open like in the sound browser (a search looks in all of them). A slider per file (0-400 %), a preview at the new volume, and "Even out", which measures recordings and sets them as
 * loud as the typical one. Only operators save; everyone else can look and listen.
 */
public class SoundVolumesScreen extends EditorScreen {
	private static final int STEP = 5;
	/** Measured recordings by hash: decoding is slow, files with the same content sound the same. */
	private static final Map<String, AudioDecoders.Loudness> measured = new ConcurrentHashMap<>();

	private final boolean editable = ClientFunctions.canEdit();
	/** New volumes not saved yet, by path. */
	private final Map<String, Integer> edits = new HashMap<>();
	@Nullable
	private String selected;
	/** The folder shown ("" for the top, else ending in '/'). */
	private String folder = "";
	/** A folder clicked in the list, opened on the next tick (not while the list handles the click). */
	@Nullable
	private String folderToOpen;
	private EditBox search;
	private FileList list;
	private VolumeSlider slider;
	private Button playButton;
	private Button levelButton;
	private Button levelAllButton;
	private Button saveButton;
	private List<SoundEntry> shownIndex = List.of();
	private Component status = Component.empty();
	/** Measuring in the background: how far, and what to even out once done (null: nothing running). */
	private volatile int measuredCount;
	private volatile int measureTotal;
	@Nullable
	private List<String> levelTargets;

	public SoundVolumesScreen(Screen parent) {
		super(Component.translatable("railways_unlimited.sound_volumes.title"), parent);
	}

	@Override
	protected void init() {
		super.init();
		String query = search == null ? "" : search.getValue();
		search = new EditBox(font, left, top + 28, W, 18, Component.translatable("railways_unlimited.sounds.search"));
		search.setHint(Component.translatable("railways_unlimited.sounds.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(query);
		search.setResponder(text -> list.fill());
		addRenderableWidget(search);

		list = addRenderableWidget(new FileList(minecraft, W, height - 110 - (top + 62), top + 62));
		int y = height - 102;
		int small = 40;
		slider = addRenderableWidget(new VolumeSlider(left, y, W - 2 * (small + 4)));
		playButton = addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
			if (selected != null)
				SpeakerPlayback.preview(selected);
		}).bounds(left + W - 2 * small - 4, y, small, 20).build());
		addRenderableWidget(Button.builder(Component.literal("■"), b -> SpeakerPlayback.stopPreview())
			.bounds(left + W - small, y, small, 20).build());
		levelButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sound_volumes.level"),
				b -> level(selected == null ? List.of() : List.of(selected)))
			.bounds(left, y + 24, W / 2 - 2, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.sound_volumes.level.tooltip")))
			.build());
		levelAllButton = addRenderableWidget(Button.builder(
				Component.translatable("railways_unlimited.sound_volumes.level_all"),
				b -> level(ClientSoundCache.index().stream().map(SoundEntry::path).toList()))
			.bounds(left + W / 2 + 2, y + 24, W / 2 - 2, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.sound_volumes.level_all.tooltip")))
			.build());
		addRenderableWidget(Button.builder(back(), b -> onClose()).bounds(width / 2 - 122, height - 30, 120, 20)
			.build());
		saveButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.save"),
			b -> save()).bounds(width / 2 + 2, height - 30, 120, 20).build());
		shownIndex = ClientSoundCache.index();
		list.fill();
		updateButtons();
	}

	private int volume(String path) {
		Integer edited = edits.get(path);
		if (edited != null)
			return edited;
		SoundEntry entry = ClientSoundCache.byPath(path);
		return entry == null ? SoundEntry.DEFAULT_VOLUME : entry.volume();
	}

	private void setVolume(String path, int volume) {
		SoundEntry entry = ClientSoundCache.byPath(path);
		if (entry != null && entry.volume() == volume)
			edits.remove(path);
		else
			edits.put(path, volume);
		ClientSoundCache.tryVolume(path, volume);
	}

	private void select(@Nullable String path) {
		selected = path;
		updateButtons();
	}

	private void updateButtons() {
		boolean file = selected != null && ClientSoundCache.byPath(selected) != null;
		slider.active = editable && file;
		slider.show(file ? volume(selected) : SoundEntry.DEFAULT_VOLUME);
		playButton.active = file && ClientSoundCache.file(ClientSoundCache.byPath(selected)) != null;
		boolean idle = levelTargets == null;
		levelButton.active = editable && file && idle;
		levelAllButton.active = editable && idle && !ClientSoundCache.index().isEmpty();
		saveButton.active = editable && !edits.isEmpty();
	}

	private void save() {
		if (edits.isEmpty())
			return;
		PacketDistributor.sendToServer(new SoundVolumesPayload(Map.copyOf(edits)));
		edits.clear();
		status = Component.translatable("railways_unlimited.sound_volumes.saved").withStyle(ChatFormatting.GREEN);
		updateButtons();
	}

	/**
	 * Evens out these files: measures every downloaded recording of the library (once), takes the median loudness
	 * as the target and sets each file so it reaches it, but never so loud that its peaks would distort.
	 */
	private void level(List<String> targets) {
		if (targets.isEmpty() || levelTargets != null)
			return;
		levelTargets = List.copyOf(targets);
		List<SoundEntry> all = new ArrayList<>(ClientSoundCache.index());
		measureTotal = all.size();
		measuredCount = 0;
		updateButtons();
		Util.backgroundExecutor().execute(() -> {
			for (SoundEntry entry : all) {
				Path file = ClientSoundCache.file(entry);
				if (file != null && !measured.containsKey(entry.hash()))
					try {
						measured.put(entry.hash(), AudioDecoders.measure(file));
					} catch (IOException | RuntimeException e) {
						RailwaysUnlimited.LOGGER.warn("Cannot measure speaker sound {}: {}", entry.path(),
							e.getMessage());
					}
				measuredCount++;
			}
			Minecraft.getInstance().execute(this::finishLevel);
		});
	}

	private void finishLevel() {
		List<String> targets = levelTargets;
		levelTargets = null;
		if (targets == null)
			return;
		List<Double> levels = new ArrayList<>();
		for (SoundEntry entry : ClientSoundCache.index()) {
			AudioDecoders.Loudness l = measured.get(entry.hash());
			if (l != null && l.rmsDb() > -90)
				levels.add(l.rmsDb());
		}
		if (levels.isEmpty()) {
			status = Component.translatable("railways_unlimited.sound_volumes.nothing_measured")
				.withStyle(ChatFormatting.GOLD);
			updateButtons();
			return;
		}
		levels.sort(null);
		double target = levels.get(levels.size() / 2);
		int done = 0;
		int capped = 0;
		int missing = 0;
		for (String path : targets) {
			SoundEntry entry = ClientSoundCache.byPath(path);
			AudioDecoders.Loudness l = entry == null ? null : measured.get(entry.hash());
			if (l == null || l.rmsDb() <= -90) {
				missing++;
				continue;
			}
			double factor = Math.pow(10, (target - l.rmsDb()) / 20);
			double loudest = l.peak() > 0 ? 1 / l.peak() : Double.MAX_VALUE;
			if (factor > loudest) {
				factor = loudest;
				capped++;
			}
			int percent = (int) Math.round(factor * 100 / STEP) * STEP;
			setVolume(path, Math.clamp(percent, STEP, SoundEntry.MAX_VOLUME));
			done++;
		}
		Component text = Component.translatable(capped > 0 ? "railways_unlimited.sound_volumes.leveled_capped"
			: "railways_unlimited.sound_volumes.leveled", done, capped);
		if (missing > 0)
			text = Component.empty().append(text).append(" ").append(Component.translatable(
				"railways_unlimited.sound_volumes.not_measured", missing));
		status = text.copy().withStyle(ChatFormatting.GREEN);
		updateButtons();
	}

	@Override
	public void tick() {
		super.tick();
		if (folderToOpen != null) {
			folder = folderToOpen;
			folderToOpen = null;
			list.setScrollAmount(0);
			list.fill();
		}
		// a save (by anyone) or a reload sends the library again
		if (shownIndex != ClientSoundCache.index()) {
			shownIndex = ClientSoundCache.index();
			list.fill();
			updateButtons();
		}
	}

	@Override
	public void onClose() {
		if (!editable || edits.isEmpty()) {
			leave();
			return;
		}
		minecraft.setScreen(new ChoiceScreen(this, Component.translatable("railways_unlimited.rules.unsaved.title"),
			Component.translatable("railways_unlimited.rules.unsaved.message"), List.of(
				ChoiceScreen.choice("railways_unlimited.rules.unsaved.leave", this::leave),
				ChoiceScreen.choice("railways_unlimited.rules.unsaved.stay", () -> minecraft.setScreen(this)))));
	}

	private void leave() {
		SpeakerPlayback.stopPreview();
		ClientSoundCache.stopTrying();
		minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, Component.translatable(editable ? "railways_unlimited.sound_volumes.help"
			: "railways_unlimited.sound_volumes.readonly"), width / 2, top + 14, 0x888888);
		String query = search.getValue().trim();
		graphics.drawString(font, query.isEmpty()
			? Component.translatable("railways_unlimited.sounds.folder", "/" + folder)
			: Component.translatable("railways_unlimited.sounds.results", list.children().size()), left, top + 50,
			0xAAAAAA);
		if (ClientSoundCache.index().isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.sounds.empty"), width / 2,
				top + 80, 0x888888);
		Component line = levelTargets != null
			? Component.translatable("railways_unlimited.sound_volumes.measuring", measuredCount, measureTotal)
			: status;
		graphics.drawCenteredString(font, line, width / 2, height - 52, 0xAAAAAA);
	}

	/** The volume of the selected file, 0-400 % in steps of 5. */
	private final class VolumeSlider extends AbstractSliderButton {
		VolumeSlider(int x, int y, int width) {
			super(x, y, width, 20, Component.empty(), 0.5);
			updateMessage();
		}

		int percent() {
			return (int) Math.round(value * SoundEntry.MAX_VOLUME / STEP) * STEP;
		}

		void show(int percent) {
			value = percent / (double) SoundEntry.MAX_VOLUME;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable("railways_unlimited.sound_volumes.volume", percent()));
		}

		@Override
		protected void applyValue() {
			if (selected != null && editable) {
				setVolume(selected, percent());
				saveButton.active = !edits.isEmpty();
			}
		}
	}

	private final class FileList extends ObjectSelectionList<FileList.Row> {
		FileList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 14);
			setX(left);
		}

		void fill() {
			clearEntries();
			String query = search.getValue().trim().toLowerCase(Locale.ROOT);
			List<SoundEntry> index = ClientSoundCache.index();
			Row selectedRow = null;
			if (!query.isEmpty()) {
				// a search shows matching files of all folders, with their folder
				for (SoundEntry entry : index)
					if (entry.path().toLowerCase(Locale.ROOT).contains(query))
						selectedRow = add(new Row(entry.path(), entry.path(), false), selectedRow);
			} else {
				if (!folder.isEmpty())
					addEntry(new Row("..", folder.substring(0, folder.lastIndexOf('/', folder.length() - 2) + 1),
						true));
				java.util.TreeSet<String> subfolders = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
				List<SoundEntry> files = new ArrayList<>();
				for (SoundEntry entry : index) {
					if (!entry.path().startsWith(folder))
						continue;
					String rest = entry.path().substring(folder.length());
					int slash = rest.indexOf('/');
					if (slash >= 0)
						subfolders.add(rest.substring(0, slash + 1));
					else
						files.add(entry);
				}
				for (String sub : subfolders)
					addEntry(new Row(sub, folder + sub, true));
				for (SoundEntry entry : files)
					selectedRow = add(new Row(entry.path().substring(folder.length()), entry.path(), false),
						selectedRow);
			}
			setSelected(selectedRow);
		}

		private Row add(Row row, @Nullable Row selectedRow) {
			addEntry(row);
			return row.target.equals(selected) ? row : selectedRow;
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
			private final String target;
			private final boolean isFolder;

			Row(String label, String target, boolean isFolder) {
				this.label = label;
				this.target = target;
				this.isFolder = isFolder;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				if (isFolder) {
					graphics.drawString(font, font.plainSubstrByWidth("▸ " + label, rowWidth - 4), x + 2, y + 2,
						0xF7CB6C);
					return;
				}
				int volume = volume(target);
				boolean edited = edits.containsKey(target);
				String percent = volume + " %" + (edited ? " *" : "");
				int percentWidth = font.width(percent);
				int slash = label.lastIndexOf('/');
				String inFolder = label.substring(0, slash + 1);
				String name = label.substring(slash + 1);
				int room = rowWidth - percentWidth - 12;
				String shownFolder = font.plainSubstrByWidth(inFolder, room / 2);
				graphics.drawString(font, shownFolder, x + 2, y + 2, 0x888888);
				graphics.drawString(font, font.plainSubstrByWidth(name, room - font.width(shownFolder)),
					x + 2 + font.width(shownFolder), y + 2, 0xFFFFFF);
				int color = edited ? 0x8FD3FF : volume == SoundEntry.DEFAULT_VOLUME ? 0xAAAAAA : 0xFFD27F;
				graphics.drawString(font, percent, x + rowWidth - percentWidth - 6, y + 2, color);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				if (isFolder) {
					folderToOpen = target;
					return true;
				}
				setSelected(this);
				select(target);
				return true;
			}

			@Override
			public Component getNarration() {
				return Component.literal(label);
			}
		}
	}
}
