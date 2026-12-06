package com.davzelenec.railwaysunlimited.compat.client;

import de.mrjulsen.mcdragonlib.client.ber.BERLabel;
import net.minecraft.network.chat.Component;

/**
 * Station board rows with the real time under the scheduled one instead of beside it (where the longer times
 * leave no room). A late train's row takes two lines and pushes the rows after it down; rows pushed past the
 * board's last line are hidden. Called for each row in order, after Navigator has laid it out.
 */
public final class BoardRows {
	/** Share of the room after the time that the train name gets; the destination the rest. */
	private static final float NAME_SHARE = 0.45f;

	private BoardRows() {}

	/**
	 * Lays out one row; returns how far the rows after it are pushed down. {@code shift}: how far this one is;
	 * {@code width}: the board's.
	 */
	public static float layout(BERLabel time, BERLabel real, BERLabel name, BERLabel platform, BERLabel destination,
		float shift, float lineHeight, float bottom, float width) {
		boolean late = !real.text.get().getString().isEmpty();
		float y = time.y.get() + shift;
		if (late)
			real.x.set(time.x.get());
		// every row alike: the train name right after the time, in a column of a fixed share of the room left
		// (Navigator sized it for the little room beside a real time, and differently for late and on-time rows)
		float platformWidth = platform.preferredWidth.get();
		name.x.set(time.x.get() + time.getRenderedWidth() + 2);
		float free = width - 3 - platformWidth - 3 - name.x.get();
		float nameWidth = Math.max(4, free * NAME_SHARE);
		name.preferredWidth.set(nameWidth);
		destination.x.set(name.x.get() + nameWidth + 2);
		destination.preferredWidth.set(Math.max(1, width - 3 - destination.x.get() - platformWidth - 3));
		for (BERLabel label : new BERLabel[] { time, name, platform, destination })
			label.y.set(y);
		real.y.set(late ? y + lineHeight : y);
		if (y + lineHeight * (late ? 2 : 1) > bottom + 0.01f)
			for (BERLabel label : new BERLabel[] { time, real, name, platform, destination })
				label.text.set(Component.empty());
		return shift + (late ? lineHeight : 0);
	}
}
