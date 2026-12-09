package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.equipment.clipboard.ClipboardContent;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;
import com.simibubi.create.content.equipment.clipboard.ClipboardOverrides;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Writes a list (the usages of a function) into an empty Create clipboard the player carries, named after it, so the
 * places can be ticked off one by one in the world.
 */
public final class UsagesClipboard {
	/** Entries on one page: they wrap, and a Create clipboard page holds only so many lines. */
	private static final int PER_PAGE = 4;
	private static final int MAX_PAGES = 50;
	public static final int MAX_LINES = PER_PAGE * MAX_PAGES - 1;
	public static final int MAX_LINE = 256;

	private UsagesClipboard() {}

	/** True when written; false when the player has no empty clipboard. */
	public static boolean write(ServerPlayer player, String title, List<String> lines) {
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.is(AllBlocks.CLIPBOARD.asItem()) || !isEmpty(stack))
				continue;
			ItemStack written = stack.split(1);
			written.set(AllDataComponents.CLIPBOARD_CONTENT,
				new ClipboardContent(ClipboardOverrides.ClipboardType.WRITTEN, pages(lines), false));
			written.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(s -> s.withItalic(false)));
			if (stack.isEmpty())
				inventory.setItem(i, written);
			else // a free slot, else dropped from the player (Inventory.add would lose it in creative)
				inventory.placeItemBackInInventory(written);
			return true;
		}
		return false;
	}

	private static boolean isEmpty(ItemStack stack) {
		ClipboardContent content = stack.get(AllDataComponents.CLIPBOARD_CONTENT);
		return content == null || content.pages().stream().allMatch(List::isEmpty);
	}

	private static List<List<ClipboardEntry>> pages(List<String> lines) {
		List<List<ClipboardEntry>> pages = new ArrayList<>();
		List<String> shown = lines.size() > MAX_LINES + 1 ? new ArrayList<>(lines.subList(0, MAX_LINES)) : lines;
		if (shown != lines)
			shown.add("… +" + (lines.size() - MAX_LINES));
		for (int i = 0; i < shown.size(); i += PER_PAGE) {
			List<ClipboardEntry> page = new ArrayList<>();
			for (String line : shown.subList(i, Math.min(i + PER_PAGE, shown.size())))
				page.add(new ClipboardEntry(false, Component.literal(line)));
			pages.add(page);
		}
		return pages;
	}
}
