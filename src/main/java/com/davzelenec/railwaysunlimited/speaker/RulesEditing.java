package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.EditReplyPayload;
import com.davzelenec.railwaysunlimited.network.EditorMessagePayload;
import com.davzelenec.railwaysunlimited.network.RulesStatePayload;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Changes to announcements, jingles and shared functions, one at a time, as several players may edit the same ones
 * at once. A save carries the version its editor started from ("Base"): when the one stored is different, someone
 * else saved in between, and the player is asked (overwrite, or load theirs) instead of losing their changes.
 * Players with the announcement list open get every change of their group right away.
 */
public final class RulesEditing {
	/** The speaker each player has the announcement list of open. Server thread only. */
	private static final Map<UUID, Watch> watching = new HashMap<>();

	private record Watch(SpeakerRef ref, String channel) {}

	private RulesEditing() {}

	public static void clear() {
		watching.clear();
	}

	public static void forget(UUID player) {
		watching.remove(player);
	}

	/** Applies one change from a player's editor and answers {@code request}. */
	public static void apply(ServerPlayer player, SpeakerRef ref, int request, CompoundTag op) {
		String kind = op.getString("Op");
		if (kind.equals("watch")) {
			SpeakerTarget target = SpeakerTarget.find(player, ref);
			if (target != null) {
				watching.put(player.getUUID(), new Watch(ref, target.channel()));
				sendState(player, ref, target);
			}
			return;
		}
		if (kind.equals("unwatch")) {
			watching.remove(player.getUUID());
			return;
		}
		if (!SpeakerPermissions.canEdit(player)) {
			PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.speaker.no_permission"));
			reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
			return;
		}
		SpeakerTarget target = SpeakerTarget.find(player, ref);
		if (target == null) {
			PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.too_far"));
			reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
			return;
		}
		List<Rule> rules = Rule.copyAll(target.rules());
		Jingles jingles = target.jingles().copy();
		boolean force = op.getBoolean("Force");
		@Nullable CompoundTag base = op.contains("Base") ? op.getCompound("Base") : null;
		switch (kind) {
			case "save_rule" -> {
				Rule rule = Rule.read(op.getCompound("Rule"));
				int index = Rule.indexOf(rules, rule.id);
				if (index < 0) {
					if (base != null && !force) {
						reply(player, request, EditReplyPayload.DELETED, new CompoundTag());
						return;
					}
					if (rules.size() >= RulesLimits.MAX_RULES) {
						PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.too_many"));
						reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
						return;
					}
					rules.add(rule);
				} else {
					Rule stored = rules.get(index);
					if (base != null && !force && !stored.content().equals(base)) {
						reply(player, request, EditReplyPayload.CONFLICT, stored.write());
						return;
					}
					rule.enabled = stored.enabled; // switched in the list, not in the editor
					rules.set(index, rule);
				}
			}
			case "save_jingle" -> {
				Jingles.Part part = part(op.getString("Part"));
				if (part == null)
					return;
				CompoundTag stored = steps(jingles.get(part));
				if (base != null && !force && !stored.equals(base)) {
					reply(player, request, EditReplyPayload.CONFLICT, stored);
					return;
				}
				jingles.set(part, Step.readSteps(op.getCompound("Steps").getList("Steps", Tag.TAG_COMPOUND), 0));
			}
			case "delete_rule" -> rules.removeIf(rule -> rule.id == op.getLong("Id"));
			case "enable_rule" -> {
				int index = Rule.indexOf(rules, op.getLong("Id"));
				if (index >= 0)
					rules.get(index).enabled = op.getBoolean("Enabled");
			}
			case "move_rule" -> {
				int index = Rule.indexOf(rules, op.getLong("Id"));
				int to = index + Integer.signum(op.getInt("Delta"));
				if (index >= 0 && to >= 0 && to < rules.size())
					rules.add(to, rules.remove(index));
			}
			default -> {
				return;
			}
		}
		target.saveRules(player, rules, jingles);
		SpeakerTarget.changed(player, target);
		changed(player.server, target.channel());
		reply(player, request, EditReplyPayload.OK, new CompoundTag());
	}

	/** Applies one change to the shared functions and answers {@code request}. */
	public static void applyFunction(ServerPlayer player, int request, CompoundTag op) {
		FunctionLibrary library = FunctionLibrary.get(player.server);
		if (!FunctionLibrary.canEdit(player)) {
			PacketDistributor.sendToPlayer(player,
				EditorMessagePayload.error("railways_unlimited.rules.functions_no_permission"));
			library.sendTo(player);
			reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
			return;
		}
		if (op.getString("Op").equals("usages")) {
			int index = AnnouncementFunction.indexOf(library.functions(), op.getLong("Id"));
			CompoundTag result = new CompoundTag();
			if (index >= 0) {
				int from = op.contains("From") ? op.getInt("From") : -1;
				result.put("Usages", FunctionUsages.find(player.server, library.functions().get(index), from));
			}
			reply(player, request, EditReplyPayload.OK, result);
			return;
		}
		if (op.getString("Op").equals("usages_clipboard")) {
			String title = op.getString("Title");
			ListTag given = op.getList("Lines", Tag.TAG_STRING);
			List<String> lines = new ArrayList<>();
			for (int i = 0; i < Math.min(given.size(), UsagesClipboard.MAX_LINES + 1); i++) {
				String line = given.getString(i);
				lines.add(line.length() > UsagesClipboard.MAX_LINE ? line.substring(0, UsagesClipboard.MAX_LINE) : line);
			}
			boolean written = UsagesClipboard.write(player,
				title.length() > UsagesClipboard.MAX_LINE ? title.substring(0, UsagesClipboard.MAX_LINE) : title, lines);
			PacketDistributor.sendToPlayer(player, new EditorMessagePayload(written
				? "railways_unlimited.rules.usages.written" : "railways_unlimited.rules.usages.no_clipboard", "",
				!written));
			reply(player, request, written ? EditReplyPayload.OK : EditReplyPayload.FAILED, new CompoundTag());
			return;
		}
		List<AnnouncementFunction> functions = new ArrayList<>();
		for (AnnouncementFunction f : library.functions())
			functions.add(f.copy());
		switch (op.getString("Op")) {
			case "save_function" -> {
				AnnouncementFunction function = AnnouncementFunction.read(op.getCompound("Function"));
				AnnouncementFunction.Param misplaced = function.requiredAfterOptional();
				if (misplaced != null) {
					PacketDistributor.sendToPlayer(player, new EditorMessagePayload(
						"railways_unlimited.rules.param_required_after_optional", misplaced.name(), true));
					reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
					return;
				}
				if (!RulesLimits.validName(function.name)) {
					PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.name_invalid"));
					reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
					return;
				}
				for (AnnouncementFunction other : functions)
					if (other.id != function.id && other.name.equals(function.name)) {
						PacketDistributor.sendToPlayer(player, new EditorMessagePayload(
							"railways_unlimited.rules.name_taken", function.name, true));
						reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
						return;
					}
				boolean force = op.getBoolean("Force");
				@Nullable CompoundTag base = op.contains("Base") ? op.getCompound("Base") : null;
				int index = AnnouncementFunction.indexOf(functions, function.id);
				if (index < 0) {
					if (base != null && !force) {
						reply(player, request, EditReplyPayload.DELETED, new CompoundTag());
						return;
					}
					if (functions.size() >= RulesLimits.MAX_FUNCTIONS) {
						PacketDistributor.sendToPlayer(player, EditorMessagePayload.error("railways_unlimited.rules.too_many"));
						reply(player, request, EditReplyPayload.FAILED, new CompoundTag());
						return;
					}
					functions.add(function);
				} else {
					AnnouncementFunction stored = functions.get(index);
					if (base != null && !force && !stored.content().equals(base)) {
						reply(player, request, EditReplyPayload.CONFLICT, stored.write());
						return;
					}
					functions.set(index, function);
				}
			}
			case "delete_function" -> functions.removeIf(f -> f.id == op.getLong("Id"));
			default -> {
				return;
			}
		}
		library.replace(functions, player.server); // sends the library to everyone
		reply(player, request, EditReplyPayload.OK, new CompoundTag());
	}

	/** After the announcements of a group (speaker, train) changed: everyone looking at them gets them. */
	public static void changed(MinecraftServer server, String channel) {
		watching.forEach((uuid, watch) -> {
			if (!watch.channel.equals(channel))
				return;
			ServerPlayer player = server.getPlayerList().getPlayer(uuid);
			SpeakerTarget target = player == null ? null : SpeakerTarget.find(player, watch.ref);
			if (target != null)
				sendState(player, watch.ref, target);
		});
	}

	private static void sendState(ServerPlayer player, SpeakerRef ref, SpeakerTarget target) {
		CompoundTag data = new CompoundTag();
		data.put("Rules", Rule.writeAll(target.rules()));
		data.put("Jingles", target.jingles().write());
		PacketDistributor.sendToPlayer(player, new RulesStatePayload(ref, data));
	}

	private static void reply(ServerPlayer player, int request, int status, CompoundTag current) {
		PacketDistributor.sendToPlayer(player, new EditReplyPayload(request, status, current));
	}

	/** Steps as they are compared and sent: in a tag under "Steps". */
	public static CompoundTag steps(List<Step> steps) {
		CompoundTag tag = new CompoundTag();
		tag.put("Steps", Step.writeSteps(steps));
		return tag;
	}

	@Nullable
	private static Jingles.Part part(String name) {
		for (Jingles.Part part : Jingles.Part.values())
			if (part.name().equals(name))
				return part;
		return null;
	}
}
