package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;

/** The server's shared announcement functions as last received, and whether this player may change them. */
public final class ClientFunctions {
	private static List<AnnouncementFunction> functions = List.of();
	private static boolean canEdit;

	private ClientFunctions() {}

	public static List<AnnouncementFunction> functions() {
		return functions;
	}

	public static boolean canEdit() {
		return canEdit;
	}

	public static void receive(List<AnnouncementFunction> newFunctions, boolean editable) {
		functions = List.copyOf(newFunctions);
		canEdit = editable;
	}

	public static void reset() {
		functions = List.of();
		canEdit = false;
	}
}
