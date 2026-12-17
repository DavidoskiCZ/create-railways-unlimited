package com.davzelenec.railwaysunlimited.client;

import net.minecraft.client.Minecraft;

/** How far signs and signals are drawn: as far as the world is (the render distance), not the usual 64 blocks. */
public final class RenderDistance {
	private RenderDistance() {}

	public static int blocks() {
		return Math.max(64, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16);
	}
}
