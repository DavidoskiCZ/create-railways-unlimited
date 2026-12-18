package com.davzelenec.railwaysunlimited.gantry;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Paying for a gantry from the inventory: what was taken is kept, so taking it down gives the same items back. */
public final class GantryPayment {
	private GantryPayment() {}

	public static int count(Player player, GantryStyle.Material material) {
		Inventory inventory = player.getInventory();
		int count = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (material.accepts().test(stack))
				count += stack.getCount();
		}
		return count;
	}

	public static boolean canPay(Player player, List<GantryStyle.Need> needs) {
		for (GantryStyle.Need need : needs)
			if (count(player, need.material()) < need.count())
				return false;
		return true;
	}

	/** Takes what is needed (check {@link #canPay} first) and says what was taken. */
	public static List<ItemStack> take(Player player, List<GantryStyle.Need> needs) {
		Inventory inventory = player.getInventory();
		List<ItemStack> taken = new ArrayList<>();
		for (GantryStyle.Need need : needs) {
			int amount = need.count();
			for (int i = 0; i < inventory.getContainerSize() && amount > 0; i++) {
				ItemStack stack = inventory.getItem(i);
				if (!need.material().accepts().test(stack))
					continue;
				int n = Math.min(amount, stack.getCount());
				add(taken, stack.copyWithCount(n));
				stack.shrink(n);
				amount -= n;
			}
		}
		return taken;
	}

	/** Adds a stack to a list, onto a stack of the same item where there is room. */
	private static void add(List<ItemStack> list, ItemStack stack) {
		for (ItemStack in : list)
			if (ItemStack.isSameItemSameComponents(in, stack) && in.getCount() < in.getMaxStackSize()) {
				int n = Math.min(stack.getCount(), in.getMaxStackSize() - in.getCount());
				in.grow(n);
				stack.shrink(n);
				if (stack.isEmpty())
					return;
			}
		list.add(stack);
	}
}
