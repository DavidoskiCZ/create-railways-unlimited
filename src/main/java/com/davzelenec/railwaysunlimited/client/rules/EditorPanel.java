package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.mojang.blaze3d.systems.RenderSystem;

import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.element.AnimatedOverlayElementBase;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A likeness of the announcement editor's screens for Ponder scenes, drawn the way the real screens are: the same
 * layout (a screen of {@link #VW}×{@link #VH} scaled to fit), vanilla buttons, text fields and lists, and the texts
 * and code of the real editor, so it is translated and always looks like the thing it explains. A caption on the
 * right says what happens; a mouse pointer shows what is clicked.
 */
public class EditorPanel extends AnimatedOverlayElementBase {
	private static final int VW = 340;
	private static final int VH = 250;
	private static final int W = 320;
	private static final int LEFT = (VW - W) / 2;
	private static final int TOP = 12;
	private static final int INDENT = 12;
	private static final ResourceLocation LIST_BACKGROUND =
		ResourceLocation.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");
	private static final ResourceLocation HEADER =
		ResourceLocation.withDefaultNamespace("textures/gui/inworld_header_separator.png");
	private static final ResourceLocation FOOTER =
		ResourceLocation.withDefaultNamespace("textures/gui/inworld_footer_separator.png");

	/** One row of a list, drawn at its place. */
	public interface Row {
		void render(GuiGraphics graphics, Font font, int x, int y, int rowWidth);
	}

	private sealed interface Widget {}

	private record Button(int x, int y, int w, Component label, boolean active) implements Widget {}

	private record Field(int x, int y, int w, Component text, boolean hint) implements Widget {}

	/** A vanilla slider at {@code value} (0-1) with its label. */
	private record Slider(int x, int y, int w, double value, Component label) implements Widget {}

	private record Text(int x, int y, Component text, int color, boolean centered) implements Widget {}

	/** Word-wrapped texts, e.g. the details next to a list. */
	private record Paragraph(int x, int y, int w, List<Component> lines, List<Integer> colors) implements Widget {}

	private record ListBox(int x, int y, int w, int h, int itemHeight, int rowShrink, List<Row> rows, int selected,
		Set<Integer> marked) implements Widget {}

	/** One screen: its title and widgets, as laid out by the real screen. */
	public static final class Screen {
		final Component title;
		final List<Widget> widgets = new ArrayList<>();

		Screen(Component title) {
			this.title = title;
		}

		void button(int x, int y, int w, Component label, boolean active) {
			widgets.add(new Button(x, y, w, label, active));
		}

		void button(int x, int y, int w, Component label) {
			button(x, y, w, label, true);
		}

		void text(int x, int y, Component text, int color) {
			widgets.add(new Text(x, y, text, color, false));
		}

		void centered(int y, Component text, int color) {
			widgets.add(new Text(VW / 2, y, text, color, true));
		}

		/** "Back" and the done button at the bottom, as {@link EditorScreen#addBackDone}. */
		Screen backDone(Component done) {
			button(VW / 2 - 122, VH - 30, 120, tr("back"));
			button(VW / 2 + 2, VH - 30, 120, done);
			return this;
		}
	}

	private Screen screen = new Screen(Component.empty());
	private Component caption = Component.empty();
	private String pointed = "";

	public void show(Screen screen) {
		this.screen = screen;
		this.pointed = "";
	}

	public void caption(Component caption) {
		this.caption = caption;
	}

	/** Points the mouse at the button with this label (none: empty). */
	public void point(Component button) {
		this.pointed = button.getString();
	}

	/**
	 * Sets the fade at once. Ponder's own way only sets the current value and blends from the previous one between
	 * ticks, which nothing moves on for this element: the panel would fade in again every tick.
	 */
	@Override
	public void setFade(float fade) {
		this.fade.startWithValue(fade);
	}

	public static net.minecraft.network.chat.MutableComponent tr(String key, Object... args) {
		return Component.translatable("railways_unlimited.rules." + key, args);
	}

	// ---- the screens, laid out as the real ones ----

	/** {@link RulesScreen}: the announcements of a speaker. */
	public static Screen rules(List<Rule> rules, int selected, boolean stationMode, int[] jingles) {
		Screen s = new Screen(tr("title"));
		s.centered(TOP + 14, tr(stationMode ? "mode_station" : "mode_train"), 0x888888);
		List<Row> rows = new ArrayList<>();
		for (int i = 0; i < rules.size(); i++) {
			Rule rule = rules.get(i);
			int index = i;
			rows.add((g, font, x, y, w) -> {
				g.drawString(font, font.plainSubstrByWidth(RuleText.rule(rule, index).getString(), w - 6), x + 3,
					y + 2, 0xFFFFFF);
				String steps = rule.steps.isEmpty() ? tr("no_steps").getString()
					: RuleText.step(rule.steps.getFirst()).getString()
						+ (rule.steps.size() > 1 ? "  … +" + (rule.steps.size() - 1) : "");
				g.drawString(font, font.plainSubstrByWidth(steps, w - 14), x + 11, y + 13, 0x888888);
			});
		}
		int listTop = TOP + 30;
		s.widgets.add(new ListBox(LEFT, listTop, W, VH - 134 - listTop, 26, 12, rows, selected, Set.of()));
		if (rules.isEmpty())
			s.centered(TOP + 60, tr("no_rules"), 0x888888);
		int third = (W - 8) / 3;
		String[] parts = {"intro", "separator", "outro"};
		for (int i = 0; i < 3; i++)
			s.button(LEFT + i * (third + 4), VH - 98, third, tr("jingle." + parts[i])
				.append(jingles[i] == 0 ? "" : " (" + jingles[i] + ")"));
		int by = VH - 74;
		int fifth = (W - 16) / 5;
		boolean any = selected >= 0;
		s.button(LEFT, by, fifth, tr("add_rule"));
		s.button(LEFT + fifth + 4, by, fifth, tr("edit"), any);
		s.button(LEFT + 2 * (fifth + 4), by, fifth, tr("toggle"), any);
		s.button(LEFT + 3 * (fifth + 4), by, fifth / 2 - 2, Component.literal("↑"), any && selected > 0);
		s.button(LEFT + 3 * (fifth + 4) + fifth / 2 + 2, by, fifth / 2 - 2, Component.literal("↓"),
			any && selected < rules.size() - 1);
		s.button(LEFT + 4 * (fifth + 4), by, fifth, tr("delete"), any);
		int quarter = (W - 12) / 4;
		s.button(LEFT, by + 24, quarter, tr("functions"));
		s.button(LEFT + quarter + 4, by + 24, quarter, tr("builtins"));
		s.button(LEFT + 2 * (quarter + 4), by + 24, quarter, tr("examples"));
		s.button(LEFT + 3 * (quarter + 4), by + 24, quarter, tr("sounds"));
		s.button(LEFT, by + 48, third, tr("copy"), any);
		s.button(LEFT + third + 4, by + 48, third, tr("paste"));
		s.button(LEFT + 2 * (third + 4), by + 48, third, tr("close"));
		return s;
	}

	/**
	 * {@link RuleEditScreen}: the trigger and steps of an announcement. {@code selected} is the selected line (or
	 * -1), {@code extent} how many lines below it are selected too.
	 */
	public static Screen rule(Rule rule, int selected, int extent) {
		Screen s = new Screen(tr("rule"));
		int y = TOP + 16;
		s.button(LEFT, y, W - 128, Component.translatable(rule.trigger.type.translationKey()));
		if (rule.trigger.type.hasAmount())
			s.widgets.add(new Field(LEFT + W - 124, y + 1, 50, Component.literal(String.valueOf(rule.trigger.amount)),
				false));
		s.button(LEFT + W - 70, y, 70, tr("unit." + rule.trigger.unit.name().toLowerCase()));
		s.button(LEFT, y + 26, W / 2 - 2, tr("conditions_button", rule.conditions.list.size()));
		s.button(LEFT + W / 2 + 2, y + 26, W / 2 - 2, tr("try"));
		s.text(LEFT, TOP + 16 + 52, tr("steps"), 0xAAAAAA);
		y += 60;

		List<Row> rows = new ArrayList<>();
		for (StepTree.Row row : StepTree.flatten(rule.steps))
			rows.add((g, font, x, ry, w) -> {
				int depth = Math.min(row.depth, 10);
				for (int d = 0; d < depth; d++)
					g.fill(x + 4 + d * INDENT, ry - 1, x + 5 + d * INDENT, ry + 9, 0x40FFFFFF);
				g.drawString(font, font.plainSubstrByWidth(row.text().getString(), w - 6 - depth * INDENT),
					x + 3 + depth * INDENT, ry + 1, row.color());
			});
		Set<Integer> marked = new HashSet<>();
		for (int i = 0; selected >= 0 && i <= extent; i++)
			marked.add(selected + i);
		s.widgets.add(new ListBox(LEFT, y + 12, W, VH - 84 - y - 12, 12, 12, rows, selected, marked));
		if (rule.steps.isEmpty())
			s.centered(y + 30, tr("no_steps"), 0x888888);

		int by = VH - 54;
		boolean any = selected >= 0;
		int third = (W - 8) / 3;
		s.button(LEFT, by - 24, third, tr("copy"), any);
		s.button(LEFT + third + 4, by - 24, third, tr("cut"), any);
		s.button(LEFT + 2 * (third + 4), by - 24, third, tr("paste"));
		int quarter = (W - 12) / 4;
		s.button(LEFT, by, quarter, tr("add_step"));
		s.button(LEFT + quarter + 4, by, quarter, tr("edit"), any);
		s.button(LEFT + 2 * (quarter + 4), by, quarter / 2 - 2, Component.literal("↑"), any);
		s.button(LEFT + 2 * (quarter + 4) + quarter / 2 + 2, by, quarter / 2 - 2, Component.literal("↓"), any);
		s.button(LEFT + 3 * (quarter + 4), by, quarter, tr("delete"), any);
		return s.backDone(tr("save"));
	}

	/** {@link ValuePickerScreen}: your own text and game values, the picked one described. */
	public static Screen values(Variable picked) {
		Screen s = new Screen(tr("pick_value"));
		s.widgets.add(new Field(LEFT, TOP + 16, W, tr("search"), true));
		List<ValueChoice.Option> options = new ArrayList<>();
		options.add(new ValueChoice.Option(ValueRef.Kind.LITERAL, "", tr("text"), ValueChoice.Group.TEXT, null));
		for (Variable v : Variable.values())
			if (!v.deprecated())
				options.add(new ValueChoice.Option(ValueRef.Kind.VARIABLE, v.key,
					Component.literal("[").append(Component.translatable(v.translationKey())).append("]"),
					ValueChoice.Group.GAME, v));
		List<Row> rows = new ArrayList<>();
		int selected = -1;
		ValueChoice.Option chosen = null;
		ValueChoice.Group group = null;
		for (ValueChoice.Option o : options) {
			if (o.group() != group) {
				group = o.group();
				rows.add(heading(Component.translatable(group.translationKey())));
			}
			if (o.variable() == picked) {
				selected = rows.size();
				chosen = o;
			}
			rows.add((g, font, x, y, w) -> g.drawString(font, font.plainSubstrByWidth(o.label().getString(), w - 10),
				x + 8, y + 2, o.color()));
		}
		int listW = 120;
		s.widgets.add(new ListBox(LEFT, TOP + 40, listW, VH - 40 - (TOP + 40), 14, 10, rows, selected, Set.of()));
		if (chosen != null)
			s.widgets.add(new Paragraph(LEFT + listW + 8, TOP + 42, W - listW - 8,
				List.of(chosen.label(), chosen.description(),
					tr("value_type", tr(picked.number ? "param.number" : "param.text"))),
				List.of(chosen.color(), 0xFFFFFF, 0xAAAAAA)));
		return s.backDone(Component.translatable("railways_unlimited.sounds.choose"));
	}

	/** {@link FunctionsScreen}: the world's shared functions. */
	public static Screen functions(List<AnnouncementFunction> functions, int selected) {
		Screen s = new Screen(tr("functions_title"));
		s.centered(TOP + 14, tr("functions_help"), 0x888888);
		List<Row> rows = new ArrayList<>();
		for (AnnouncementFunction f : functions)
			rows.add((g, font, x, y, w) -> {
				String text = "ƒ " + RuleText.function(f).getString() + "   "
					+ tr("step_count", f.body.size()).getString();
				g.drawString(font, font.plainSubstrByWidth(text, w - 6), x + 3, y + 2, FunctionView.USER_COLOR);
				if (!f.description.isEmpty())
					g.drawString(font, font.plainSubstrByWidth(f.description, w - 14), x + 11, y + 12, 0x888888);
			});
		int listTop = TOP + 30;
		s.widgets.add(new ListBox(LEFT, listTop, W, VH - 86 - listTop, 24, 12, rows, selected, Set.of()));
		int by = VH - 50;
		int quarter = (W - 12) / 4;
		boolean any = selected >= 0;
		s.button(LEFT, by, quarter, tr("add_function"));
		s.button(LEFT + quarter + 4, by, quarter, tr("edit"), any);
		s.button(LEFT + 2 * (quarter + 4), by, quarter, tr("usages"), any);
		s.button(LEFT + 3 * (quarter + 4), by, quarter, tr("delete"), any);
		int third = (W - 8) / 3;
		s.button(LEFT, by + 24, third, tr("copy"), any);
		s.button(LEFT + third + 4, by + 24, third, tr("paste"));
		s.button(LEFT + 2 * (third + 4), by + 24, third, tr("close"));
		return s;
	}

	/** {@link FunctionPickerScreen#browseBuiltins}: the built-in functions, the one with this key described. */
	public static Screen builtins(String key) {
		Screen s = new Screen(tr("builtins_title"));
		s.widgets.add(new Field(LEFT, TOP + 16, W, Component.translatable("railways_unlimited.sounds.search"), true));
		List<Row> rows = new ArrayList<>();
		int selected = -1;
		FunctionView chosen = null;
		Object group = null;
		for (FunctionView f : FunctionView.builtins()) {
			if (f.group() != group) {
				group = f.group();
				rows.add(heading(Component.translatable(f.group().translationKey())));
			}
			if (f.key().equals(key)) {
				selected = rows.size();
				chosen = f;
			}
			rows.add((g, font, x, y, w) -> g.drawString(font, font.plainSubstrByWidth("ƒ " + f.name(), w - 4), x + 2,
				y + 2, f.color()));
		}
		// scrolled so that the chosen one is in view
		int first = Math.max(0, selected - 3);
		int listW = 120;
		s.widgets.add(new ListBox(LEFT, TOP + 40, listW, VH - 40 - (TOP + 40), 14, 10,
			rows.subList(first, rows.size()), selected - first, Set.of()));
		if (chosen != null) {
			List<Component> lines = new ArrayList<>(List.of(chosen.signature(),
				Component.literal(chosen.description())));
			List<Integer> colors = new ArrayList<>(List.of(chosen.color(), 0xFFFFFF));
			if (!chosen.example().isEmpty()) {
				lines.add(tr("example", chosen.example()));
				colors.add(0xAAAAAA);
			}
			s.widgets.add(new Paragraph(LEFT + listW + 8, TOP + 42, W - listW - 8, lines, colors));
		}
		s.button(VW / 2 - 60, VH - 30, 120, tr("back"));
		return s;
	}

	/** One file in the volume screen: its name, volume and whether it is changed but not saved. */
	public record VolumeFile(String name, int volume, boolean edited) {}

	/**
	 * {@link SoundVolumesScreen}: the library by folder, the volume of each file, a slider for the selected one and
	 * "Even out". {@code selected} is the index among {@code files} (or -1).
	 */
	public static Screen volumes(String folder, List<String> subfolders, List<VolumeFile> files, int selected,
		Component status) {
		Screen s = new Screen(Component.translatable("railways_unlimited.sound_volumes.title"));
		s.centered(TOP + 14, Component.translatable("railways_unlimited.sound_volumes.help"), 0x888888);
		s.widgets.add(new Field(LEFT, TOP + 28, W, Component.translatable("railways_unlimited.sounds.search"), true));
		s.text(LEFT, TOP + 50, Component.translatable("railways_unlimited.sounds.folder", "/" + folder), 0xAAAAAA);
		List<Row> rows = new ArrayList<>();
		if (!folder.isEmpty())
			rows.add(folderRow(".."));
		for (String sub : subfolders)
			rows.add(folderRow(sub));
		int first = rows.size();
		for (VolumeFile f : files)
			rows.add((g, font, x, y, w) -> {
				String percent = f.volume + " %" + (f.edited ? " *" : "");
				int pw = font.width(percent);
				g.drawString(font, font.plainSubstrByWidth(f.name, w - pw - 12), x + 2, y + 2, 0xFFFFFF);
				int color = f.edited ? 0x8FD3FF : f.volume == 100 ? 0xAAAAAA : 0xFFD27F;
				g.drawString(font, percent, x + w - pw - 6, y + 2, color);
			});
		int listTop = TOP + 62;
		s.widgets.add(new ListBox(LEFT, listTop, W, VH - 110 - listTop, 14, 12, rows,
			selected < 0 ? -1 : first + selected, Set.of()));
		int y = VH - 102;
		int small = 40;
		int volume = selected < 0 ? 100 : files.get(selected).volume;
		s.widgets.add(new Slider(LEFT, y, W - 2 * (small + 4), volume / 400.0,
			Component.translatable("railways_unlimited.sound_volumes.volume", volume)));
		s.button(LEFT + W - 2 * small - 4, y, small, Component.literal("▶"), selected >= 0);
		s.button(LEFT + W - small, y, small, Component.literal("■"));
		s.button(LEFT, y + 24, W / 2 - 2, Component.translatable("railways_unlimited.sound_volumes.level"),
			selected >= 0);
		s.button(LEFT + W / 2 + 2, y + 24, W / 2 - 2, Component.translatable(
			"railways_unlimited.sound_volumes.level_all"));
		s.centered(VH - 52, status, 0xAAAAAA);
		return s.backDone(tr("save"));
	}

	private static Row folderRow(String name) {
		return (g, font, x, y, w) -> g.drawString(font, font.plainSubstrByWidth("▸ " + name, w - 4), x + 2, y + 2,
			0xF7CB6C);
	}

	private static Row heading(Component text) {
		return (g, font, x, y, w) -> g.drawString(font, font.plainSubstrByWidth(text.getString(), w - 4), x + 2, y + 2,
			0xAAAAAA);
	}

	// ---- drawing ----

	@Override
	public void render(PonderScene scene, PonderUI ui, GuiGraphics graphics, float partialTicks, float fade) {
		if (fade < 0.5f)
			return;
		Font font = Minecraft.getInstance().font;
		// room left by Ponder's title (top left) and buttons (bottom), the caption on the right
		int top = 44;
		int bottom = ui.height - 56;
		int captionW = Math.clamp(ui.width * 3 / 10, 120, 190);
		int areaW = ui.width - captionW - 30;
		float scale = Math.min(areaW / (float) VW, (bottom - top) / (float) VH);
		int panelW = (int) (VW * scale);
		int panelH = (int) (VH * scale);
		int px = 10 + (areaW - panelW) / 2;
		int py = top + (bottom - top - panelH) / 2;

		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 500);
		graphics.fill(px - 2, py - 2, px + panelW + 2, py + panelH + 2, 0xFF000000);
		graphics.enableScissor(px, py, px + panelW, py + panelH);
		graphics.pose().pushPose();
		graphics.pose().translate(px, py, 0);
		graphics.pose().scale(scale, scale, 1);
		drawScreen(graphics, font);
		graphics.pose().popPose();
		graphics.disableScissor();
		graphics.renderOutline(px - 2, py - 2, panelW + 4, panelH + 4, 0xFF555555);
		drawCaption(graphics, font, px + panelW + 14, top, ui.width - 10 - (px + panelW + 14), bottom);
		graphics.pose().popPose();
	}

	private void drawScreen(GuiGraphics g, Font font) {
		// an in-game screen: the world darkened behind it
		g.fillGradient(0, 0, VW, VH, 0xFF262A33, 0xFF16181E);
		g.drawCenteredString(font, screen.title, VW / 2, TOP, 0xFFFFFF);
		Button lit = null;
		for (Widget widget : screen.widgets) {
			switch (widget) {
				case Button b -> {
					boolean hover = b.active && !pointed.isEmpty() && b.label.getString().equals(pointed);
					if (hover)
						lit = b;
					drawButton(g, font, b, hover);
				}
				case Field f -> {
					RenderSystem.enableBlend();
					g.blitSprite(ResourceLocation.withDefaultNamespace("widget/text_field"), f.x, f.y, f.w, 18);
					g.drawString(font, font.plainSubstrByWidth(f.text.getString(), f.w - 8), f.x + 4, f.y + 5,
						f.hint ? 0x555555 : 0xE0E0E0);
				}
				case Text t -> {
					if (t.centered)
						g.drawCenteredString(font, t.text, t.x, t.y, t.color);
					else
						g.drawString(font, t.text, t.x, t.y, t.color);
				}
				case Paragraph p -> {
					int y = p.y;
					for (int i = 0; i < p.lines.size(); i++) {
						g.drawWordWrap(font, p.lines.get(i), p.x, y, p.w, p.colors.get(i));
						y += font.wordWrapHeight(p.lines.get(i), p.w) + 6;
					}
				}
				case ListBox l -> drawList(g, font, l);
				case Slider sl -> {
					RenderSystem.enableBlend();
					boolean hover = !pointed.isEmpty() && sl.label.getString().equals(pointed);
					g.blitSprite(ResourceLocation.withDefaultNamespace(hover ? "widget/slider_highlighted"
						: "widget/slider"), sl.x, sl.y, sl.w, 20);
					int hx = sl.x + (int) (sl.value * (sl.w - 8));
					g.blitSprite(ResourceLocation.withDefaultNamespace(hover ? "widget/slider_handle_highlighted"
						: "widget/slider_handle"), hx, sl.y, 8, 20);
					g.drawCenteredString(font, sl.label, sl.x + sl.w / 2, sl.y + 6, 0xFFFFFF);
					if (hover)
						lit = new Button(hx - 8, sl.y, 16, sl.label, true);
				}
			}
		}
		if (lit != null)
			drawPointer(g, lit.x + lit.w * 2 / 3, lit.y + 12);
	}

	private static void drawButton(GuiGraphics g, Font font, Button b, boolean hover) {
		String sprite = !b.active ? "widget/button_disabled" : hover ? "widget/button_highlighted" : "widget/button";
		RenderSystem.enableBlend();
		g.blitSprite(ResourceLocation.withDefaultNamespace(sprite), b.x, b.y, b.w, 20);
		String text = font.plainSubstrByWidth(b.label.getString(), b.w - 6);
		g.drawCenteredString(font, text, b.x + b.w / 2, b.y + 6, b.active ? 0xFFFFFF : 0xA0A0A0);
	}

	private static void drawList(GuiGraphics g, Font font, ListBox l) {
		RenderSystem.enableBlend();
		g.blit(LIST_BACKGROUND, l.x, l.y, l.x + l.w, l.y + l.h, l.w, l.h, 32, 32);
		g.blit(HEADER, l.x, l.y - 2, 0, 0, l.w, 2, 32, 2);
		g.blit(FOOTER, l.x, l.y + l.h, 0, 0, l.w, 2, 32, 2);
		RenderSystem.disableBlend();
		int rowWidth = l.w - l.rowShrink;
		int rowLeft = l.x + l.w / 2 - rowWidth / 2 + 2;
		for (int i = 0; i < l.rows.size(); i++) {
			int rowTop = l.y + 4 + i * l.itemHeight;
			int rowHeight = l.itemHeight - 4;
			if (rowTop + rowHeight > l.y + l.h)
				break;
			if (l.marked.size() > 1 && l.marked.contains(i))
				g.fill(rowLeft - 2, rowTop - 2, rowLeft + rowWidth - 2, rowTop + rowHeight + 1, 0x40A0C8FF);
			if (i == l.selected) {
				int x0 = l.x + (l.w - rowWidth) / 2;
				int x1 = l.x + (l.w + rowWidth) / 2;
				g.fill(x0, rowTop - 2, x1, rowTop + rowHeight + 2, 0xFFFFFFFF);
				g.fill(x0 + 1, rowTop - 1, x1 - 1, rowTop + rowHeight + 1, 0xFF000000);
			}
			l.rows.get(i).render(g, font, rowLeft, rowTop, rowWidth);
		}
	}

	/** The mouse pointer, with its tip at x, y. */
	private static void drawPointer(GuiGraphics g, int x, int y) {
		String[] shape = {
			"B", "BB", "BWB", "BWWB", "BWWWB", "BWWWWB", "BWWWWWB", "BWWWWWWB", "BWWWWWWWB", "BWWWWWBBBB", "BWWBWWB",
			"BWB BWWB", "BB  BWWB", "B    BWWB", "     BWWB", "      BB"};
		for (int row = 0; row < shape.length; row++)
			for (int col = 0; col < shape[row].length(); col++) {
				char c = shape[row].charAt(col);
				if (c != ' ')
					g.fill(x + col, y + row, x + col + 1, y + row + 1, c == 'B' ? 0xFF000000 : 0xFFFFFFFF);
			}
	}

	private void drawCaption(GuiGraphics g, Font font, int x, int top, int w, int bottom) {
		if (caption.getString().isEmpty())
			return;
		int textW = w - 10;
		int h = font.wordWrapHeight(caption, textW) + 10;
		int y = Math.max(top, (top + bottom) / 2 - h / 2);
		g.fill(x, y, x + w, y + h, 0xF0100F10);
		g.fillGradient(x, y, x + 1, y + h, 0xA0FFFFDD, 0x60FFFFDD);
		g.fillGradient(x + w - 1, y, x + w, y + h, 0xA0FFFFDD, 0x60FFFFDD);
		g.fill(x, y, x + w, y + 1, 0xA0FFFFDD);
		g.fill(x, y + h - 1, x + w, y + h, 0x60FFFFDD);
		g.drawWordWrap(font, caption, x + 5, y + 5, textW, 0xEEEEEE);
	}
}
