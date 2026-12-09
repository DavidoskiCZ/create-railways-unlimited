package com.davzelenec.railwaysunlimited.client.rules;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;

/**
 * Steps, announcements and functions on the system clipboard, as text: "railways_unlimited:steps {...}" with the
 * data in SNBT. So they can be pasted in another speaker, world or server, or sent to someone. What is pasted is
 * read like anything from the network: with the usual limits.
 */
final class CodeClipboard {
	enum Kind {
		STEPS("steps"), ANNOUNCEMENT("announcement"), FUNCTION("function");

		final String key;

		Kind(String key) {
			this.key = key;
		}
	}

	/** What was on the clipboard, or why it cannot be pasted ({@code error} not null). */
	record Content(@Nullable Kind kind, CompoundTag data, @Nullable Component error) {}

	private static final String PREFIX = "railways_unlimited:";
	/** Longer text is not even parsed. */
	private static final int MAX_LENGTH = 512 * 1024;

	private CodeClipboard() {}

	static void copySteps(List<Step> steps) {
		CompoundTag data = new CompoundTag();
		data.put("Steps", Step.writeSteps(steps));
		put(Kind.STEPS, data);
	}

	static void copyRule(Rule rule) {
		put(Kind.ANNOUNCEMENT, rule.write());
	}

	static void copyFunction(AnnouncementFunction function) {
		put(Kind.FUNCTION, function.write());
	}

	private static void put(Kind kind, CompoundTag data) {
		data.putInt("Format", RulesLimits.FORMAT);
		Minecraft.getInstance().keyboardHandler.setClipboard(PREFIX + kind.key + " " + data);
	}

	/** Reads the clipboard. */
	static Content read() {
		String text = Minecraft.getInstance().keyboardHandler.getClipboard().strip();
		if (!text.startsWith(PREFIX) || text.length() > MAX_LENGTH)
			return error("railways_unlimited.rules.clipboard.nothing");
		int space = text.indexOf(' ');
		if (space < 0)
			return error("railways_unlimited.rules.clipboard.nothing");
		String key = text.substring(PREFIX.length(), space);
		Kind kind = null;
		for (Kind k : Kind.values())
			if (k.key.equals(key))
				kind = k;
		if (kind == null)
			return error("railways_unlimited.rules.clipboard.nothing");
		CompoundTag data;
		try {
			data = TagParser.parseTag(text.substring(space + 1));
		} catch (Exception e) {
			return error("railways_unlimited.rules.clipboard.broken");
		}
		if (data.getInt("Format") > RulesLimits.FORMAT)
			return error("railways_unlimited.rules.clipboard.newer");
		return new Content(kind, data, null);
	}

	/** The steps on the clipboard: copied steps, or the steps of a copied announcement or function body. */
	static List<Step> steps(Content content) {
		return switch (content.kind()) {
			case STEPS -> Step.readSteps(content.data().getList("Steps", Tag.TAG_COMPOUND), 0);
			case ANNOUNCEMENT -> Rule.read(content.data()).steps;
			case FUNCTION -> AnnouncementFunction.read(content.data()).body;
			case null -> List.of();
		};
	}

	private static Content error(String key) {
		return new Content(null, new CompoundTag(), Component.translatable(key));
	}
}
