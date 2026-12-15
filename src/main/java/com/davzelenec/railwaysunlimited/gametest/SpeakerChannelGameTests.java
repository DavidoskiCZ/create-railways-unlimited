package com.davzelenec.railwaysunlimited.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload.Clip;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.sound.PausableClock;
import com.davzelenec.railwaysunlimited.speaker.sound.SavedQueue;
import com.davzelenec.railwaysunlimited.speaker.sound.SpeakerChannel;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** When the files of an announcement start: pauses, overlaps (negative pauses) and the jingles around it. */
@GameTestHolder(RailwaysUnlimited.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpeakerChannelGameTests {
	private static final String TEMPLATE = "empty_32";
	/** How often the client moves the channel on, in milliseconds (a frame). */
	private static final int STEP = 10;

	private SpeakerChannelGameTests() {}

	/** Files that play for a set time on a made-up clock; the length of some is not known to the channel. */
	private static final class FakeSounds implements SpeakerChannel.Sounds<FakeSounds.Sound> {
		record Sound(String path, long start, long end) {}

		final Map<String, Long> lengths = new HashMap<>();
		/** Files that really play shorter than their length says (stopped early). */
		final Map<String, Long> playsFor = new HashMap<>();
		/** How late the sound engine tells that a file has stopped. */
		long endLag;
		final Set<String> unknownLength = new java.util.HashSet<>();
		final Set<String> missing = new java.util.HashSet<>();
		final List<Sound> started = new ArrayList<>();
		final List<Sound> stopped = new ArrayList<>();
		long now;

		@Override
		@Nullable
		public Sound start(String path, List<Emitter> emitters) {
			if (missing.contains(path))
				return null;
			long length = playsFor.getOrDefault(path, lengths.getOrDefault(path, 1000L));
			Sound sound = new Sound(path, now, now + length + endLag);
			started.add(sound);
			return sound;
		}

		@Override
		public boolean playing(Sound sound) {
			return !stopped.contains(sound) && now < sound.end();
		}

		@Override
		public void stop(Sound sound) {
			stopped.add(sound);
		}

		@Override
		public long lengthMillis(String path) {
			return unknownLength.contains(path) ? -1 : lengths.getOrDefault(path, 1000L);
		}

		long startOf(String path) {
			return started.stream().filter(s -> s.path().equals(path)).mapToLong(Sound::start).findFirst()
				.orElse(-1);
		}

		List<String> order() {
			return started.stream().map(Sound::path).toList();
		}
	}

	/** A clip from files and pauses: a number is a pause in milliseconds. */
	private static Clip clip(Object... items) {
		List<String> paths = new ArrayList<>();
		List<Integer> pauses = new ArrayList<>();
		for (Object item : items) {
			paths.add(item instanceof Integer ? "" : (String) item);
			pauses.add(item instanceof Integer ms ? ms : 0);
		}
		return new Clip(paths, pauses);
	}

	private static void add(SpeakerChannel<?> channel, Clip intro, Clip announcement, Clip separator, Clip outro) {
		channel.add(List.of(), announcement, intro, separator, outro);
	}

	/** Moves the channel on frame by frame until {@code until}; the time it finished, or -1. */
	private static long run(SpeakerChannel<?> channel, FakeSounds sounds, long until) {
		for (; sounds.now <= until; sounds.now += STEP)
			if (!channel.tick(sounds.now))
				return sounds.now;
		return -1;
	}

	private static void expect(GameTestHelper helper, FakeSounds sounds, String path, long start) {
		helper.assertTrue(sounds.startOf(path) == start,
			path + " should start at " + start + " ms, started at " + sounds.startOf(path) + " (" + sounds.started
				+ ")");
	}

	@GameTest(template = TEMPLATE)
	public static void pauseCountsFromTheEndOfTheFile(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", 200, "b"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 5000);
		expect(helper, sounds, "a", 0);
		expect(helper, sounds, "b", 1200);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void filesFollowEachOtherWithoutPause(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		sounds.lengths.put("a", 700L);
		add(channel, Clip.EMPTY, clip("a", "b", "c"), Clip.EMPTY, Clip.EMPTY);
		long end = run(channel, sounds, 5000);
		expect(helper, sounds, "b", 700);
		expect(helper, sounds, "c", 1700);
		helper.assertTrue(end == 2700, "finished when the last file ended: " + end);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void negativePauseOverlapsTheEnd(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", -300, "b", "c"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 5000);
		expect(helper, sounds, "b", 700);
		// both play at once: a is not cut off
		helper.assertTrue(sounds.stopped.isEmpty(), "nothing stopped: " + sounds.stopped);
		// the next file without a pause still waits for the end of b, not of a
		expect(helper, sounds, "c", 1700);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void overlapLongerThanTheFileStartsTogether(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", -5000, "b"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 5000);
		expect(helper, sounds, "a", 0);
		expect(helper, sounds, "b", 0);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void pausesInARowAddUp(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		sounds.lengths.put("b", 2000L);
		add(channel, Clip.EMPTY, clip("a", 500, -200, "b", -200, -100, "c", -100, 400, "d"), Clip.EMPTY,
			Clip.EMPTY);
		run(channel, sounds, 10000);
		// gap 300 after a (0-1000)
		expect(helper, sounds, "b", 1300);
		// overlap 300 with b (1300-3300)
		expect(helper, sounds, "c", 3000);
		// gap 300 after c (3000-4000)
		expect(helper, sounds, "d", 4300);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void unknownLengthWaitsForTheEnd(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		sounds.unknownLength.add("a");
		add(channel, Clip.EMPTY, clip("a", -300, "b"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 5000);
		expect(helper, sounds, "b", 1000);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void overlapReachesAcrossTheJingles(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		sounds.lengths.put("intro", 500L);
		add(channel, clip("intro", -100), clip("a", -300), Clip.EMPTY, clip("outro"));
		long end = run(channel, sounds, 5000);
		expect(helper, sounds, "intro", 0);
		expect(helper, sounds, "a", 400);
		expect(helper, sounds, "outro", 1100);
		helper.assertTrue(end == 2100, "finished when the outro ended: " + end);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void pauseAtTheStartWaits(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip(300, "a"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 5000);
		expect(helper, sounds, "a", 300);

		FakeSounds sounds2 = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel2 = new SpeakerChannel<>(sounds2);
		add(channel2, Clip.EMPTY, clip(-300, "a"), Clip.EMPTY, Clip.EMPTY);
		run(channel2, sounds2, 5000);
		expect(helper, sounds2, "a", 0);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void pauseAtTheEndKeepsTheChannel(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", 500), Clip.EMPTY, Clip.EMPTY);
		long end = run(channel, sounds, 5000);
		helper.assertTrue(end == 1500, "the channel lasts until the pause is over: " + end);

		FakeSounds sounds2 = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel2 = new SpeakerChannel<>(sounds2);
		add(channel2, Clip.EMPTY, clip("a", -500), Clip.EMPTY, Clip.EMPTY);
		long end2 = run(channel2, sounds2, 5000);
		helper.assertTrue(end2 == 1000, "a file still plays to its end after a final overlap: " + end2);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void queuedAnnouncementGetsTheSeparator(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, clip("intro"), clip("a"), clip("sep"), clip("outro"));
		run(channel, sounds, 1500);
		// a plays now (1000-2000): the second one comes after the separator, the outro after both
		add(channel, clip("intro"), clip("b"), clip("sep"), clip("outro"));
		run(channel, sounds, 10000);
		helper.assertTrue(sounds.order().equals(List.of("intro", "a", "sep", "b", "outro")),
			"order: " + sounds.order());

		// with an overlap into the outro, the outro has started when the next one comes: a new run
		FakeSounds sounds2 = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel2 = new SpeakerChannel<>(sounds2);
		add(channel2, Clip.EMPTY, clip("a", -800), clip("sep"), clip("outro"));
		run(channel2, sounds2, 500);
		add(channel2, clip("intro"), clip("b"), clip("sep"), clip("outro"));
		run(channel2, sounds2, 10000);
		helper.assertTrue(sounds2.order().equals(List.of("a", "outro", "intro", "b", "outro")),
			"order: " + sounds2.order());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void stopStopsEveryOverlappingFile(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", -500, "b", "c"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 600);
		channel.stop();
		helper.assertTrue(sounds.stopped.size() == 2, "a and b stopped: " + sounds.stopped);
		helper.assertTrue(!channel.tick(sounds.now), "nothing left");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void pauseIsExactThoughTheEndIsToldLate(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		sounds.endLag = 150;
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", 200, "b", "c", 500), Clip.EMPTY, Clip.EMPTY);
		long end = run(channel, sounds, 10000);
		expect(helper, sounds, "b", 1200);
		expect(helper, sounds, "c", 2200);
		helper.assertTrue(end == 3700, "the channel lasts until the last pause is over: " + end);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void unknownLengthCountsFromTheToldEnd(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		sounds.endLag = 150;
		sounds.unknownLength.add("a");
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", 200, "b"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 10000);
		expect(helper, sounds, "b", 1350);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void fileStoppingEarlyIsNotWaitedFor(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		sounds.playsFor.put("a", 600L);
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", 200, "b"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 10000);
		expect(helper, sounds, "b", 800);

		// an overlap after it starts the next file at once
		FakeSounds sounds2 = new FakeSounds();
		sounds2.playsFor.put("a", 600L);
		SpeakerChannel<FakeSounds.Sound> channel2 = new SpeakerChannel<>(sounds2);
		add(channel2, Clip.EMPTY, clip("a", -300, "b"), Clip.EMPTY, Clip.EMPTY);
		run(channel2, sounds2, 10000);
		expect(helper, sounds2, "b", 600);
		helper.succeed();
	}

	/** The channel saved at {@code at} (through NBT, as the world keeps it), then played on from 0 in a new game. */
	private static FakeSounds savedAndRestored(GameTestHelper helper, SpeakerChannel<FakeSounds.Sound> channel,
		FakeSounds sounds, long at) {
		run(channel, sounds, at);
		SpeakerChannel.Snapshot snapshot = channel.snapshot();
		helper.assertTrue(snapshot != null, "something left to play at " + at);
		var tag = SavedQueue.write(snapshot, SavedQueue::writeEmitter);
		SpeakerChannel.Snapshot read = SavedQueue.read(tag, t -> SavedQueue.readEmitter(t, Emitter.WORLD));
		helper.assertTrue(read != null && read.equals(snapshot), "the same after NBT: " + snapshot + " / " + read);
		FakeSounds again = new FakeSounds();
		again.lengths.putAll(sounds.lengths);
		run(SpeakerChannel.restore(again, read), again, 20_000);
		return again;
	}

	@GameTest(template = TEMPLATE)
	public static void savedQueuePlaysThePlayingFileAgain(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		List<Emitter> speakers = List.of(Emitter.block(new net.minecraft.core.BlockPos(3, -60, 7), 48));
		channel.add(speakers, clip("a", 200, "b", "c"), clip("intro"), Clip.EMPTY, clip("outro"));
		// left at 1500, while a plays (1000-2000)
		FakeSounds again = savedAndRestored(helper, channel, sounds, 1500);
		helper.assertTrue(again.order().equals(List.of("a", "b", "c", "outro")), "order: " + again.order());
		expect(helper, again, "a", 0);
		expect(helper, again, "b", 1200);
		expect(helper, again, "c", 2200);
		expect(helper, again, "outro", 3200);
		var snapshot = channel.snapshot();
		helper.assertTrue(snapshot.parts().getFirst().emitters().equals(speakers), "speakers kept: " + snapshot);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void savedQueueBetweenFilesKeepsThePause(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a", 500, "b"), Clip.EMPTY, Clip.EMPTY);
		// left at 1200: a is over (1000), the 500 ms pause going on
		FakeSounds again = savedAndRestored(helper, channel, sounds, 1200);
		helper.assertTrue(again.order().equals(List.of("b")), "order: " + again.order());
		expect(helper, again, "b", 500);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void savedQueueKeepsTheLastFileOfAFinishedPart(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		add(channel, Clip.EMPTY, clip("a"), Clip.EMPTY, clip(300, "outro"));
		// left at 500: the announcement has no more files, its last one plays, the outro's pause is counted
		FakeSounds again = savedAndRestored(helper, channel, sounds, 500);
		helper.assertTrue(again.order().equals(List.of("a", "outro")), "order: " + again.order());
		expect(helper, again, "outro", 1300);
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void triedAnnouncementIsNotSaved(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		channel.add(List.of(), clip("tried"), Clip.EMPTY, Clip.EMPTY, Clip.EMPTY, false);
		run(channel, sounds, 500);
		helper.assertTrue(channel.snapshot() == null, "a tried one alone: nothing saved, " + channel.snapshot());
		channel.add(List.of(), clip("real"), Clip.EMPTY, Clip.EMPTY, Clip.EMPTY, true);
		FakeSounds again = savedAndRestored(helper, channel, sounds, 600);
		helper.assertTrue(again.order().equals(List.of("real")), "only the real one: " + again.order());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void clockStandsStillWhilePaused(GameTestHelper helper) {
		PausableClock clock = new PausableClock();
		helper.assertTrue(clock.now(10_000, false) == 0, "starts at 0");
		helper.assertTrue(clock.now(10_500, false) == 500, "runs with the game");
		helper.assertTrue(clock.now(10_550, true) == 550, "the time before the pause still counts");
		helper.assertTrue(clock.now(15_000, true) == 550, "stands while paused");
		helper.assertTrue(clock.now(20_000, false) == 550, "the paused time never counts");
		helper.assertTrue(clock.now(20_300, false) == 850, "runs again");
		helper.assertTrue(clock.now(20_200, false) == 850, "a wall clock going back does not turn it back");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void pausedGameHoldsTheQueue(GameTestHelper helper) {
		// a game paused from 1500 to 6500 (wall clock): the channel only moves on while it runs, like the client
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		PausableClock clock = new PausableClock();
		add(channel, clip("intro"), clip("a", 200, "b", -300, "c"), Clip.EMPTY, Clip.EMPTY);
		List<long[]> startsAtWall = new ArrayList<>();
		int started = 0;
		for (long wall = 0; wall <= 20_000; wall += STEP) {
			boolean paused = wall >= 1500 && wall < 6500;
			sounds.now = clock.now(wall, paused);
			if (!paused)
				channel.tick(sounds.now);
			for (; started < sounds.started.size(); started++)
				startsAtWall.add(new long[] { started, wall });
		}
		helper.assertTrue(sounds.order().equals(List.of("intro", "a", "b", "c")), "order: " + sounds.order());
		// in the game's own time nothing changed: intro 0, a 1000, b 2200, c 2900
		expect(helper, sounds, "a", 1000);
		expect(helper, sounds, "b", 2200);
		expect(helper, sounds, "c", 2900);
		// and on the wall clock b and c came 5 s later, after the pause
		helper.assertTrue(startsAtWall.get(2)[1] == 7200 && startsAtWall.get(3)[1] == 7900,
			"b and c after the pause: " + startsAtWall.stream().map(w -> w[1]).toList());
		helper.succeed();
	}

	@GameTest(template = TEMPLATE)
	public static void missingFileIsSkipped(GameTestHelper helper) {
		FakeSounds sounds = new FakeSounds();
		SpeakerChannel<FakeSounds.Sound> channel = new SpeakerChannel<>(sounds);
		sounds.missing.add("b");
		add(channel, Clip.EMPTY, clip("a", -300, "b", "c"), Clip.EMPTY, Clip.EMPTY);
		run(channel, sounds, 5000);
		expect(helper, sounds, "c", 700);
		helper.succeed();
	}
}
