package com.davzelenec.railwaysunlimited.compat;

import java.time.LocalTime;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.network.RealClockPayload;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Real clock for Create Railways Navigator (server option): the clock DragonLib shows runs with the server's real
 * time of day, one real second per second, while day and night in the world go on as always. The clock is the
 * world's game time (which sleeping and /time set do not move, so Navigator's timetables stay intact) plus an
 * offset; the server keeps the offset so the clock matches its wall clock (after a restart or lag) and tells the
 * players. Holds no DragonLib classes.
 */
public final class RealClock {
	/** Ticks of one real day at 20 ticks per second. */
	public static final long TICKS_PER_DAY = 24L * 60 * 60 * 20;
	/**
	 * Corrections smaller than this (1 s) wait. A correction only moves the clock Navigator shows (all its times at
	 * once); its timetables count ticks, so it sees no delay.
	 */
	private static final long TOLERANCE = 20;
	/** Wall-clock gap between two server ticks that means the game was paused (single player) or stood still. */
	private static final long PAUSE_MILLIS = 1000;
	private static long lastTickMillis;

	private static volatile boolean active;
	private static volatile long offset;

	private RealClock() {}

	public static boolean active() {
		return active;
	}

	/** Ticks added to the world's game time to get the clock (0 = midnight). */
	public static long offset() {
		return offset;
	}

	/** The world time DragonLib should use: the game time with the real clock on (sleeping does not move it). */
	public static long worldTime(net.minecraft.world.level.Level level) {
		return active ? level.getGameTime() : level.getDayTime();
	}

	/**
	 * A day number on the real clock ({@code clockDays}, counted in real days of game time) as the world's vanilla
	 * day: today is the day F3 shows, tomorrow (after the next real midnight) one more.
	 */
	public static double vanillaDays(net.minecraft.world.level.Level level, double clockDays) {
		double today = Math.floor((level.getGameTime() + offset) / (double) TICKS_PER_DAY);
		double whole = Math.floor(clockDays);
		return level.getDayTime() / 24000 + (whole - today) + (clockDays - whole);
	}

	/** Times shown with seconds: the real clock is on and this player chose so (client setting). */
	public static boolean showSeconds() {
		if (!active || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
			return false;
		try {
			return com.davzelenec.railwaysunlimited.config.RUClientConfig.NAVIGATOR_SECONDS.get();
		} catch (IllegalStateException notLoaded) {
			return false;
		}
	}

	/** Second of the (real) day a clock time is at. */
	public static long secondOfDay(double clockTicks) {
		return (long) Math.floor(Math.floorMod((long) Math.floor(clockTicks), TICKS_PER_DAY) / 20.0);
	}

	/** On the client, from the server. */
	public static void set(boolean on, long newOffset) {
		offset = newOffset;
		active = on;
	}

	public static void reset() {
		active = false;
		offset = 0;
	}

	/**
	 * The player leaves a world. On a remote server forget its clock. In single player the world runs in this
	 * game and shares this state; it is still running (Navigator saves while it stops), and switching off here
	 * would show Navigator a time jump of hours, shifting all its timetables. That world switches it off itself
	 * once stopped ({@link #worldStopped}).
	 */
	public static void leaveServer() {
		if (!worldHere)
			reset();
	}

	/** The world run by this game has stopped. */
	public static void worldStopped() {
		worldHere = false;
		reset();
	}

	/** A world runs in this game (single player, or this is the server): it owns the clock state. */
	private static volatile boolean worldHere;

	/**
	 * The world is starting: decide now whether the real clock is on. Navigator starts reading the time as soon as
	 * the server has started, before its first tick; seeing the day time there and the game time later would put
	 * its timetables hours off (trains waiting until a time far ahead).
	 */
	public static void start(MinecraftServer server) {
		worldHere = true;
		lastTickMillis = System.currentTimeMillis();
		set(RUServerConfig.REAL_CLOCK.get() && Navigator.loaded(), wantedOffset(server));
	}

	private static long wantedOffset(MinecraftServer server) {
		return Math.floorMod(LocalTime.now().toSecondOfDay() * 20L - server.overworld().getGameTime(), TICKS_PER_DAY);
	}

	/** Every second on the server: keeps the clock on the wall clock and tells players about corrections. */
	public static void tick(MinecraftServer server) {
		// right after a pause (leaving the menu in single player) catch up at once, otherwise once a second
		long millis = System.currentTimeMillis();
		boolean resumed = millis - lastTickMillis > PAUSE_MILLIS;
		lastTickMillis = millis;
		if (!resumed && server.getTickCount() % 20 != 0)
			return;
		boolean on = RUServerConfig.REAL_CLOCK.get() && Navigator.loaded();
		long wanted = wantedOffset(server);
		long diff = Math.abs(wanted - offset);
		diff = Math.min(diff, TICKS_PER_DAY - diff);
		if (on == active && (!on || diff < TOLERANCE))
			return;
		set(on, wanted);
		PacketDistributor.sendToAllPlayers(new RealClockPayload(on, wanted));
	}

	public static void sendTo(ServerPlayer player) {
		PacketDistributor.sendToPlayer(player, new RealClockPayload(active, offset));
	}
}
