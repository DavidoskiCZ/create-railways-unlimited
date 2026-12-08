package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * What trying an announcement did, line by line: which branches and loop rounds ran, the values variables got,
 * the files played or missing, and warnings. Opens over the editor when the server sends it.
 */
public class TraceScreen extends EditorScreen {
	private static final int INDENT = 10;
	private final List<Announcer.TraceLine> lines;

	TraceScreen(Screen parent, List<Announcer.TraceLine> lines) {
		super(Component.translatable("railways_unlimited.trace.title"), parent);
		this.lines = lines;
	}

	/** Shows the trace when the player is still in the editor (an older trace there is replaced). */
	public static void show(List<Announcer.TraceLine> lines) {
		Minecraft mc = Minecraft.getInstance();
		Screen current = mc.screen;
		if (current instanceof TraceScreen trace)
			current = trace.parent;
		if (current instanceof EditorScreen)
			mc.setScreen(new TraceScreen(current, lines));
	}

	static Component text(Announcer.TraceLine line) {
		Component text = Component.translatable("railways_unlimited.trace." + line.key(), line.args().toArray());
		String icon = switch (line.kind()) {
			case STEP -> "";
			case PLAY -> "▶ ";
			case MISSING -> "✕ ";
			case WARN -> "⚠ ";
		};
		return Component.literal(icon).append(text);
	}

	static int color(Announcer.TraceLine line) {
		return switch (line.kind()) {
			case STEP -> 0xCCCCCC;
			case PLAY -> 0x80FF80;
			case MISSING -> 0xFF8080;
			case WARN -> RuleText.FLOW;
		};
	}

	@Override
	protected void init() {
		super.init();
		addRenderableWidget(new LineList(minecraft, W, height - 40 - (top + 30), top + 30));
		addBackDone(false);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		long played = lines.stream().filter(l -> l.kind() == Announcer.TraceKind.PLAY).count();
		long problems = lines.stream().filter(l -> l.kind() != Announcer.TraceKind.STEP
			&& l.kind() != Announcer.TraceKind.PLAY).count();
		graphics.drawCenteredString(font, Component.translatable("railways_unlimited.trace.summary", played,
			problems), width / 2, top + 14, problems > 0 ? RuleText.FLOW : 0x888888);
		if (lines.isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.trace.nothing"), width / 2,
				top + 60, 0x888888);
	}

	private final class LineList extends ObjectSelectionList<LineList.Row> {
		LineList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 11);
			setX(left);
			List<Row> rows = new ArrayList<>();
			for (Announcer.TraceLine line : lines)
				rows.add(new Row(line));
			rows.forEach(this::addEntry);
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
			private final Announcer.TraceLine line;

			Row(Announcer.TraceLine line) {
				this.line = line;
			}

			@Override
			public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				int indent = Math.min(line.depth(), 10) * INDENT;
				graphics.drawString(font, font.plainSubstrByWidth(text(line).getString(), rowWidth - 6 - indent),
					x + 3 + indent, y + 1, color(line));
			}

			@Override
			public Component getNarration() {
				return text(line);
			}
		}
	}
}
