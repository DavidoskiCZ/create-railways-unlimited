package com.davzelenec.railwaysunlimited.client.rules;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.EditReplyPayload;
import com.davzelenec.railwaysunlimited.network.FunctionEditPayload;
import com.davzelenec.railwaysunlimited.network.RulesEditPayload;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;

import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.network.PacketDistributor;

/** Changes sent from the editors to the server, and what to do with each answer. */
public final class EditRequests {
	private static final Map<Integer, Consumer<EditReplyPayload>> pending = new HashMap<>();
	private static int next = 1;

	private EditRequests() {}

	/** A change to a speaker group's announcements or jingles, {@code op} as {@code RulesEditing} reads it. */
	static void rules(SpeakerRef ref, CompoundTag op, @Nullable Consumer<EditReplyPayload> onReply) {
		PacketDistributor.sendToServer(new RulesEditPayload(ref, register(onReply), op));
	}

	static void function(CompoundTag op, @Nullable Consumer<EditReplyPayload> onReply) {
		PacketDistributor.sendToServer(new FunctionEditPayload(register(onReply), op));
	}

	static CompoundTag op(String name) {
		CompoundTag op = new CompoundTag();
		op.putString("Op", name);
		return op;
	}

	private static int register(@Nullable Consumer<EditReplyPayload> onReply) {
		if (onReply == null)
			return 0;
		int request = next++;
		pending.put(request, onReply);
		return request;
	}

	public static void answered(EditReplyPayload reply) {
		Consumer<EditReplyPayload> onReply = pending.remove(reply.request());
		if (onReply != null)
			onReply.accept(reply);
	}

	public static void reset() {
		pending.clear();
	}
}
