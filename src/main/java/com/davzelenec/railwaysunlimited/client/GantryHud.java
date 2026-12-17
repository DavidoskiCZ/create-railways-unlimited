package com.davzelenec.railwaysunlimited.client;

import java.util.List;

import com.davzelenec.railwaysunlimited.gantry.GantryLayout;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * While a signal gantry is shown in the world: its width and height above the hotbar, and under them what it costs
 * as item slots with counts (red where the inventory has too few, not in creative).
 */
public final class GantryHud {
	public static final LayeredDraw.Layer LAYER = GantryHud::render;

	private GantryHud() {}

	private static void render(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		GantryLayout layout = GantryClient.shownLayout();
		if (layout == null || mc.player == null || mc.level == null || mc.options.hideGui)
			return;
		GantryLayout.Cost cost = GantryClient.shownCost();
		if (cost == null)
			return;
		Font font = mc.font;
		int width = graphics.guiWidth(), height = graphics.guiHeight();
		Component size = Component.translatable("railways_unlimited.signal_gantry.size",
			(int) Math.round(layout.span()), layout.height());
		int slotsY = height - 59 - 34;
		graphics.drawString(font, size, (width - font.width(size)) / 2, slotsY - 11, 0xFFFFFF, true);

		List<ItemStack> items = List.of(new ItemStack(AllBlocks.METAL_GIRDER.get()),
			new ItemStack(AllItems.IRON_SHEET.get()));
		int[] counts = { cost.girders(), cost.sheets() };
		int x = (width - items.size() * 20 + 2) / 2;
		for (int i = 0; i < items.size(); i++, x += 20) {
			slot(graphics, x, slotsY);
			graphics.renderItem(items.get(i), x + 1, slotsY + 1);
			boolean enough = mc.player.isCreative() || mc.player.getInventory().countItem(items.get(i).getItem())
				>= counts[i];
			String count = String.valueOf(counts[i]);
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, 200);
			graphics.drawString(font, count, x + 18 - font.width(count), slotsY + 10, enough ? 0xFFFFFF : 0xFF5555,
				true);
			graphics.pose().popPose();
		}
	}

	/** An inventory slot: grey, dark at the top and left, light at the bottom and right. */
	private static void slot(GuiGraphics graphics, int x, int y) {
		graphics.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
		graphics.fill(x, y, x + 17, y + 1, 0xFF373737);
		graphics.fill(x, y, x + 1, y + 17, 0xFF373737);
		graphics.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
		graphics.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
	}
}
