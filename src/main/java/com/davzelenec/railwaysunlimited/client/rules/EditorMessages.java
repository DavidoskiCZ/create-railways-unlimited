package com.davzelenec.railwaysunlimited.client.rules;

import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.network.chat.Component;

/** The latest message for the announcement editor, shown for a few seconds at the top of its screens. */
public final class EditorMessages {
	private static final long SHOW_MILLIS = 5000;
	@Nullable
	private static Component message;
	private static boolean error;
	private static long shownAt;

	private EditorMessages() {}

	public static void show(String key, String arg, boolean isError) {
		show(arg.isEmpty() ? Component.translatable(key) : Component.translatable(key, arg), isError);
	}

	public static void show(Component text, boolean isError) {
		message = text;
		error = isError;
		shownAt = Util.getMillis();
	}

	@Nullable
	static Component current() {
		return message != null && Util.getMillis() - shownAt < SHOW_MILLIS ? message : null;
	}

	static boolean isError() {
		return error;
	}

	/** Draws the current message, if any, as a box over whatever is at {@code y}. */
	public static void render(net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.gui.Font font,
		int x, int y, int width) {
		Component text = current();
		if (text == null)
			return;
		var lines = font.split(text, width - 8);
		int h = lines.size() * 10 + 6;
		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 400);
		graphics.fill(x, y, x + width, y + h, error ? 0xF0401010 : 0xF0103010);
		graphics.renderOutline(x, y, width, h, error ? 0xFFFF6060 : 0xFF60C060);
		for (int i = 0; i < lines.size(); i++)
			graphics.drawCenteredString(font, lines.get(i), x + width / 2, y + 4 + i * 10,
				error ? 0xFFB0B0 : 0xC0FFC0);
		graphics.pose().popPose();
	}

	public static void reset() {
		message = null;
	}
}
