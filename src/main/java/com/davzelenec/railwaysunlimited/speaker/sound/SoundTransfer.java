package com.davzelenec.railwaysunlimited.speaker.sound;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.davzelenec.railwaysunlimited.network.SoundChunkPayload;
import com.davzelenec.railwaysunlimited.network.SoundIndexPayload;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Sends requested sound files to players in small chunks, a few per tick, so joining with many new sounds does not
 * stall the server or the player's connection.
 */
public final class SoundTransfer {
	public static final int CHUNK_BYTES = 32 * 1024;
	/** About 1.3 MB/s per player. */
	private static final int CHUNKS_PER_TICK = 2;

	private static final class Pending {
		final SoundEntry entry;
		byte[] data;
		int offset;

		Pending(SoundEntry entry) {
			this.entry = entry;
		}
	}

	private static final Map<UUID, Deque<Pending>> queues = new HashMap<>();

	private SoundTransfer() {}

	public static void sendIndex(ServerPlayer player) {
		PacketDistributor.sendToPlayer(player, new SoundIndexPayload(ServerSoundLibrary.entries()));
	}

	public static void sendIndexToAll(MinecraftServer server) {
		synchronized (queues) {
			queues.clear();
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers())
			sendIndex(player);
	}

	/** Queues the files a player is missing; unknown hashes are ignored. */
	public static void request(ServerPlayer player, List<String> hashes) {
		synchronized (queues) {
			Deque<Pending> queue = queues.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
			Set<String> queued = new HashSet<>();
			for (Pending pending : queue)
				queued.add(pending.entry.hash());
			for (String hash : hashes) {
				SoundEntry entry = ServerSoundLibrary.byHash(hash);
				if (entry != null && queued.add(hash))
					queue.add(new Pending(entry));
			}
		}
	}

	public static void forget(UUID player) {
		synchronized (queues) {
			queues.remove(player);
		}
	}

	public static void tick(MinecraftServer server) {
		synchronized (queues) {
			if (queues.isEmpty())
				return;
			queues.entrySet().removeIf(e -> {
				ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
				if (player == null)
					return true;
				send(player, e.getValue());
				return e.getValue().isEmpty();
			});
		}
	}

	private static void send(ServerPlayer player, Deque<Pending> queue) {
		for (int sent = 0; sent < CHUNKS_PER_TICK && !queue.isEmpty(); ) {
			Pending pending = queue.peek();
			if (pending.data == null) {
				pending.data = ServerSoundLibrary.read(pending.entry);
				if (pending.data == null) { // changed on disk since the scan: wait for a reload
					queue.poll();
					continue;
				}
			}
			int end = Math.min(pending.data.length, pending.offset + CHUNK_BYTES);
			PacketDistributor.sendToPlayer(player, new SoundChunkPayload(pending.entry.hash(), pending.offset,
				(int) pending.entry.size(), Arrays.copyOfRange(pending.data, pending.offset, end)));
			pending.offset = end;
			sent++;
			if (end >= pending.data.length)
				queue.poll();
		}
	}
}
