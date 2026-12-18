package com.davzelenec.railwaysunlimited.gantry;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * The signal gantry: picked with two clicks on the outer tracks, shown in the world and built with a third click (all
 * the picking happens on the client, see {@code GantryClient}).
 */
public class GantryItem extends Item {
	public GantryItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		for (int i = 1; i <= 4; i++)
			tooltip.add(Component.translatable("railways_unlimited.signal_gantry.tooltip." + i)
				.withStyle(ChatFormatting.GRAY));
	}
}
