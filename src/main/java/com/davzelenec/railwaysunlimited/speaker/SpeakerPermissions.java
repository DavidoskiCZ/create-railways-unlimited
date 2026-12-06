package com.davzelenec.railwaysunlimited.speaker;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Who may change what speakers play (settings, announcements, linked stations, trying announcements out): set by
 * the server admin, anyone by default. In single player the owner always may.
 */
public final class SpeakerPermissions {
	private SpeakerPermissions() {}

	public static boolean canEdit(ServerPlayer player) {
		return check(player, player.server.isSingleplayerOwner(player.getGameProfile()));
	}

	/** {@code owner}: the player runs the single player world (known on the client as well). */
	public static boolean check(Player player, boolean owner) {
		return RUServerConfig.speakerEditing() == RUServerConfig.Editing.ANYONE || owner || player.hasPermissions(2);
	}
}
