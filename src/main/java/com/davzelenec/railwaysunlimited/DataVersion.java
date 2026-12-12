package com.davzelenec.railwaysunlimited;

import java.util.HashSet;
import java.util.Set;

import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;

import net.minecraft.nbt.CompoundTag;

/**
 * The version of the form this mod saves its world data in: speakers (their range and stations), speaker groups,
 * train delays and players' track settings. It is saved with each of them ({@value #KEY}, missing = 1), so that a
 * later version can convert older data when reading it. Announcements, jingles and functions also carry their own
 * {@code Format}; see {@link RulesLimits#FORMAT}.
 * <ul>
 * <li>1: the first (0.2.0 and everything before).</li>
 * </ul>
 */
public final class DataVersion {
	public static final int CURRENT = 1;
	public static final String KEY = "RailwaysUnlimitedData";

	/** What was already warned about, so that a world full of speakers does not fill the log. */
	private static final Set<String> warned = new HashSet<>();

	private DataVersion() {}

	public static void write(CompoundTag tag) {
		tag.putInt(KEY, CURRENT);
	}

	/**
	 * The version {@code tag} was saved with. Data from a newer version of the mod (the world was opened with it,
	 * then with this older one) is read as well as it goes, with a warning in the log: what that version added is
	 * lost when the world is saved again.
	 */
	public static int read(CompoundTag tag, String what) {
		int version = tag.contains(KEY) ? tag.getInt(KEY) : 1;
		if (version > CURRENT)
			warnNewer(what, version, CURRENT);
		return version;
	}

	/** Announcements, jingles and functions: warns when their {@code Format} is newer than this version reads. */
	public static void readFormat(CompoundTag tag, String what) {
		int format = tag.contains("Format") ? tag.getInt("Format") : 1;
		if (format > RulesLimits.FORMAT)
			warnNewer(what, format, RulesLimits.FORMAT);
	}

	private static void warnNewer(String what, int version, int current) {
		boolean first;
		synchronized (warned) {
			first = warned.add(what);
		}
		if (first)
			RailwaysUnlimited.LOGGER.warn("The {} of this world were saved by a newer version of Railways Unlimited "
				+ "(version {} of their data, this one reads {}). They are read as well as possible; update the mod "
				+ "to keep everything.", what, version, current);
	}
}
