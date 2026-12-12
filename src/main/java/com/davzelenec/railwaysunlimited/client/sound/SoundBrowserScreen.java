package com.davzelenec.railwaysunlimited.client.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * A small file explorer over the server's sound library: folders to open, a search across all subfolders, a preview
 * and the choice handed back to the screen that opened it.
 */
public class SoundBrowserScreen extends Screen {
	private static final int WIDTH = 300;

	private final Screen parent;
	/** Null: only for listening (players who may not change the speaker). */
	@Nullable
	private final Consumer<String> onChoose;
	private String folder = "";
	@Nullable
	private String selected;
	private EditBox search;
	private FileList list;
	private Button chooseButton;
	private Button playButton;
	private int top;
	private int left;
	private int shownDownloads = -1;
	/** A folder clicked in the list, opened on the next tick (not while the list handles the click). */
	@Nullable
	private String folderToOpen;
	/**
	 * The text the top box got from clicking in the list (where the player is: a folder or a file). While the box
	 * holds it, the list shows the folder; typing something else searches.
	 */
	private String location = "";
	/** Whether the library was empty when the widgets were made: they differ then. */
	private boolean builtEmpty;
	/** What the last "Reload" from this screen found (single player); null before any. */
	@Nullable
	private static volatile ServerSoundLibrary.ScanResult reloaded;

	/** {@code onChoose} gets the picked file's path, or "" for no file; null to only listen. */
	public SoundBrowserScreen(Screen parent, String current, @Nullable Consumer<String> onChoose) {
		super(Component.translatable("railways_unlimited.sounds.title"));
		this.parent = parent;
		this.onChoose = onChoose;
		if (!current.isEmpty()) {
			selected = current;
			folder = current.contains("/") ? current.substring(0, current.lastIndexOf('/') + 1) : "";
			location = current;
		}
	}

	@Override
	protected void init() {
		left = width / 2 - WIDTH / 2;
		top = 20;
		String query = search == null ? location : search.getValue();
		search = new EditBox(font, left, top + 16, WIDTH, 18, Component.translatable("railways_unlimited.sounds.search"));
		search.setHint(Component.translatable("railways_unlimited.sounds.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(query);
		search.setResponder(text -> refresh());
		addRenderableWidget(search);

		int listTop = top + 52;
		int listBottom = height - 56;
		list = new FileList(minecraft, WIDTH, listBottom - listTop, listTop);
		list.setX(left);
		addRenderableWidget(list);

		int y = height - 48;
		int third = (WIDTH - 8) / 3;
		playButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.play"), b -> {
			if (selected != null)
				SpeakerPlayback.preview(selected);
		}).bounds(left, y, third, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.stop"),
			b -> SpeakerPlayback.stopPreview()).bounds(left + third + 4, y, third, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.none"), b -> choose(""))
			.bounds(left + 2 * (third + 4), y, third, 20).build()).active = onChoose != null;
		chooseButton = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.choose"),
			b -> choose(selected)).bounds(left, y + 24, WIDTH / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
			.bounds(left + WIDTH / 2 + 2, y + 24, WIDTH / 2 - 2, 20).build());
		builtEmpty = ClientSoundCache.index().isEmpty();
		if (builtEmpty && local()) {
			// with nothing to list, how to get files there: the folder of this game, and a rescan
			int by = height / 2 + 30;
			addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.open_folder"),
				b -> Util.getPlatform().openPath(ServerSoundLibrary.folder()))
				.bounds(width / 2 - 122, by, 120, 20).build());
			addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.sounds.reload"), b -> {
				var server = minecraft.getSingleplayerServer();
				if (server != null)
					server.execute(() -> reloaded = ServerSoundLibrary.reload(server));
			}).bounds(width / 2 + 2, by, 120, 20).build());
		}
		refresh();
		setInitialFocus(search);
	}

	/** Single player (or this game's world open to LAN): the sounds folder is on this computer. */
	private boolean local() {
		return minecraft.getSingleplayerServer() != null;
	}

	private void refresh() {
		list.fill();
		updateButtons();
	}

	private void updateButtons() {
		boolean file = selected != null && ClientSoundCache.byPath(selected) != null;
		chooseButton.active = file && onChoose != null;
		playButton.active = file && ClientSoundCache.file(ClientSoundCache.byPath(selected)) != null;
	}

	private void open(String newFolder) {
		folder = newFolder;
		list.setScrollAmount(0);
		showLocation(newFolder);
	}

	/** Puts where the player is into the top box (which refreshes the list). */
	private void showLocation(String path) {
		location = path;
		search.setValue(path);
		search.moveCursorToEnd(false);
		refresh();
	}

	/** Typed text to search for; empty while the box shows the location picked in the list. */
	private String query() {
		String text = search.getValue();
		return text.equals(location) ? "" : text.trim();
	}

	private void choose(@Nullable String path) {
		if (path == null)
			return;
		if (onChoose == null) {
			// listening only: a double click plays the file instead
			if (!path.isEmpty() && ClientSoundCache.byPath(path) != null)
				SpeakerPlayback.preview(path);
			return;
		}
		onChoose.accept(path);
		onClose();
	}

	@Override
	public void tick() {
		if (folderToOpen != null) {
			open(folderToOpen);
			folderToOpen = null;
		}
		if (builtEmpty != ClientSoundCache.index().isEmpty()) {
			rebuildWidgets();
			return;
		}
		// files may still be arriving: refresh the playable state and the status line as they do
		if (shownDownloads != ClientSoundCache.pendingDownloads()) {
			shownDownloads = ClientSoundCache.pendingDownloads();
			updateButtons();
		}
	}

	@Override
	public void onClose() {
		SpeakerPlayback.stopPreview();
		minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
		Component where = query().isEmpty()
			? Component.translatable("railways_unlimited.sounds.folder", "/" + folder)
			: Component.translatable("railways_unlimited.sounds.results", list.children().size());
		graphics.drawString(font, where, left, top + 40, 0xAAAAAA);

		Component status;
		if (ClientSoundCache.index().isEmpty()) {
			status = Component.translatable("railways_unlimited.sounds.empty");
			renderEmptyHelp(graphics);
		}
		else if (ClientSoundCache.pendingDownloads() > 0)
			status = Component.translatable("railways_unlimited.sounds.downloading", ClientSoundCache.pendingDownloads());
		else
			status = Component.translatable("railways_unlimited.sounds.count", ClientSoundCache.index().size());
		graphics.drawCenteredString(font, status, width / 2, height - 60 + 0, 0x888888);
	}

	/** With no sounds at all: where files go, in the middle of the empty list. */
	private void renderEmptyHelp(GuiGraphics graphics) {
		List<Component> lines = new ArrayList<>();
		if (local()) {
			lines.add(Component.translatable("railways_unlimited.sounds.empty_local"));
			lines.add(Component.literal(ServerSoundLibrary.folder().toAbsolutePath().normalize().toString())
				.withStyle(ChatFormatting.YELLOW));
			ServerSoundLibrary.ScanResult result = reloaded;
			if (result != null && result.files() == 0)
				lines.add(Component.translatable("railways_unlimited.sounds.reload_none")
					.withStyle(ChatFormatting.GOLD));
			if (result != null && !result.skipped().isEmpty())
				lines.add(Component.translatable("railways_unlimited.sounds.reload_skipped", result.skipped().size(),
					result.skipped().getFirst()).withStyle(ChatFormatting.GOLD));
		} else
			lines.add(Component.translatable("railways_unlimited.sounds.empty_server"));
		int w = WIDTH - 20;
		int h = 0;
		for (Component line : lines)
			h += font.wordWrapHeight(line, w) + 4;
		int y = (local() ? height / 2 + 24 : height / 2 + 10) - h;
		for (Component line : lines) {
			for (var part : font.split(line, w)) {
				graphics.drawString(font, part, width / 2 - font.width(part) / 2, y, 0xDDDDDD);
				y += 9;
			}
			y += 4;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private final class FileList extends ObjectSelectionList<FileList.Row> {
		FileList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 14);
		}

		@Override
		public int getRowWidth() {
			return width - 12;
		}

		@Override
		protected int getScrollbarPosition() {
			return getX() + width - 6;
		}

		void fill() {
			clearEntries();
			String query = query().toLowerCase(Locale.ROOT);
			List<SoundEntry> index = ClientSoundCache.index();
			Row selectedRow = null;
			if (!query.isEmpty()) {
				for (SoundEntry entry : index)
					if (entry.path().toLowerCase(Locale.ROOT).contains(query))
						selectedRow = add(new Row(entry.path(), entry.path(), false), entry.path(), selectedRow);
			} else {
				if (!folder.isEmpty()) {
					String up = folder.substring(0, folder.lastIndexOf('/', folder.length() - 2) + 1);
					addEntry(new Row("..", up, true));
				}
				TreeSet<String> subfolders = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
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
						entry.path(), selectedRow);
			}
			setSelected(selectedRow);
		}

		private Row add(Row row, String path, @Nullable Row selectedRow) {
			addEntry(row);
			return path.equals(selected) ? row : selectedRow;
		}

		final class Row extends ObjectSelectionList.Entry<Row> {
			private final String label;
			private final String target;
			private final boolean isFolder;
			private long lastClick;

			Row(String label, String target, boolean isFolder) {
				this.label = label;
				this.target = target;
				this.isFolder = isFolder;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				String text = isFolder ? "▸ " + label : label;
				int color = isFolder ? 0xF7CB6C : 0xFFFFFF;
				SoundEntry entry = isFolder ? null : ClientSoundCache.byPath(target);
				if (entry != null && ClientSoundCache.file(entry) == null)
					color = 0x888888; // still downloading
				graphics.drawString(font, font.plainSubstrByWidth(text, rowWidth - 4), x + 2, y + 2, color);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				boolean doubleClick = Util.getMillis() - lastClick < 250;
				lastClick = Util.getMillis();
				if (isFolder) {
					folderToOpen = target;
					return true;
				}
				selected = target;
				setSelected(this);
				if (query().isEmpty()) // browsing: the box follows; while searching, the search stays
					showLocation(target);
				updateButtons();
				if (doubleClick)
					choose(target);
				return true;
			}

			@Override
			public Component getNarration() {
				return Component.literal(label);
			}
		}
	}
}
