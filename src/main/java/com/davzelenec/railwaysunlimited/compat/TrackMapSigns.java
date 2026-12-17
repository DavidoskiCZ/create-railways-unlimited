package com.davzelenec.railwaysunlimited.compat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;

import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * Server option "Track Map: speed signs": Create Track Map's web map draws the speed signs as small icons beside the
 * track, and hovering one tells what it says to each kind of train now and lists its rules.
 * <p>
 * The browser keeps the signs (where they stand, their rules) and the weather and time of day of each world, and
 * works out what the signs say now itself. The signs go with the map's signal data, also in its live stream
 * ({@link #addToSignalData(String)}): the map streams that only when it changed, and a change of the signs counts as
 * one ({@link #newSignsToSend()}), so new signs show up at once, the same way as signals. The weather and time of day
 * ride along in the map's train data ({@link #token()}). Worked out twice a second on the server thread.
 */
public final class TrackMapSigns {
	/** Translations the map's script uses: languages the browser may ask for. */
	private static final String[] LANGUAGES = { "en_us", "cs_cz" };

	private static volatile String signs;
	private static volatile String token;
	/** The signs as last streamed with the map's signal data. */
	private static volatile String sentSigns;

	private TrackMapSigns() {}

	public static boolean wanted() {
		return RUServerConfig.SPEC.isLoaded() && RUServerConfig.TRACK_MAP_SIGNS.get()
			&& ModList.get().isLoaded(TrackMapTrains.MOD_ID);
	}

	/** Twice a second on the server thread. */
	public static void tick(MinecraftServer server) {
		if (!wanted()) {
			clear();
			return;
		}
		JsonArray list = new JsonArray();
		TreeSet<String> dimensions = new TreeSet<>();
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values())
			for (SpeedSignPoint point : graph.getPoints(SpeedSignPoint.TYPE))
				add(graph, point, list, dimensions);
		String json = list.toString();
		StringBuilder world = new StringBuilder();
		for (String dimension : dimensions) {
			ServerLevel level = server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
				net.minecraft.resources.ResourceLocation.parse(dimension)));
			if (level == null)
				continue;
			if (!world.isEmpty())
				world.append(';');
			world.append(dimension).append('=').append(flags(level));
		}
		signs = json;
		token = Integer.toHexString(json.hashCode()) + Integer.toHexString(json.length()) + "|" + world;
	}

	/** r: rain (or snow), t: thunderstorm, n: night; as the signs' conditions see them. */
	static String flags(Level level) {
		StringBuilder flags = new StringBuilder();
		if (SignRules.Condition.RAIN.holds(level, null))
			flags.append('r');
		if (SignRules.Condition.THUNDER.holds(level, null))
			flags.append('t');
		if (SignRules.Condition.NIGHT.holds(level, null))
			flags.append('n');
		return flags.toString();
	}

	/** Each side of the point with a sign: where the track and the sign are, which way it faces, its rules. */
	private static void add(TrackGraph graph, SpeedSignPoint point, JsonArray list, TreeSet<String> dimensions) {
		if (point.edgeLocation == null)
			return;
		TrackNode first = graph.locateNode(point.edgeLocation.getFirst());
		TrackNode second = graph.locateNode(point.edgeLocation.getSecond());
		if (first == null || second == null)
			return;
		TrackEdge edge = graph.getConnection(Couple.create(first, second));
		if (edge == null || edge.getLength() <= 0)
			return;
		double t = Math.clamp(point.getLocationOn(edge) / edge.getLength(), 0, 1);
		Vec3 at = edge.getPosition(graph, t);
		Vec3 way = edge.getDirectionAt(t * edge.getLength());
		String dimension = first.getLocation().getDimension().location().toString();
		for (boolean front : new boolean[] { true, false }) {
			BlockPos sign = point.signPos(front);
			if (sign == null)
				continue;
			// the front sign is for trains travelling from the first node towards the second
			double dx = front ? way.x : -way.x, dz = front ? way.z : -way.z;
			JsonObject entry = new JsonObject();
			entry.addProperty("d", dimension);
			entry.addProperty("x", round(at.x));
			entry.addProperty("z", round(at.z));
			entry.addProperty("sx", sign.getX() + 0.5);
			entry.addProperty("sz", sign.getZ() + 0.5);
			entry.addProperty("dx", round(dx));
			entry.addProperty("dz", round(dz));
			JsonArray rules = new JsonArray();
			for (SignRules.Rule rule : point.getRules(front).rules()) {
				JsonObject r = new JsonObject();
				r.addProperty("c", rule.condition().name());
				if (rule.action().limit())
					r.addProperty("s", rule.action().speed());
				rules.add(r);
			}
			entry.add("r", rules);
			list.add(entry);
			dimensions.add(dimension);
		}
	}

	private static double round(double value) {
		return Math.round(value * 100) / 100.0;
	}

	/**
	 * Whether the signs changed since the map last streamed its signal data (then it is to stream it again, with
	 * them). Asked on the map's own thread when it compares the signal data with the last sent.
	 */
	public static boolean newSignsToSend() {
		String now = signs;
		if (now == null || now.equals(sentSigns))
			return false;
		sentSigns = now;
		return true;
	}

	public static void clear() {
		signs = null;
		token = null;
	}

	/** For the map's train data: "signs token|dim=flags;dim=flags", or null when the option is off. */
	@Nullable
	public static String token() {
		return token;
	}

	/** The map's signal data (JSON) with the signs added, when the option is on. */
	public static String addToSignalData(String json) {
		String list = signs;
		if (list == null || json == null)
			return json;
		int end = json.lastIndexOf('}');
		if (end < 0 || !json.trim().startsWith("{"))
			return json;
		return json.substring(0, end) + ",\"railwaysUnlimitedSigns\":" + list + json.substring(end);
	}

	/** Added to the end of the map's script when the option is on. */
	public static String script() {
		JsonObject lang = new JsonObject();
		for (String language : LANGUAGES)
			lang.add(language, translations(language));
		JsonObject plates = new JsonObject();
		for (SignRules.Condition condition : SignRules.Condition.values()) {
			if (condition == SignRules.Condition.ALWAYS)
				continue;
			byte[] png = resource("/assets/" + RailwaysUnlimited.MOD_ID + "/textures/block/speed_sign_plate_"
				+ condition.name().toLowerCase(Locale.ROOT) + ".png");
			if (png != null)
				plates.addProperty(condition.name(), "data:image/png;base64," + Base64.getEncoder().encodeToString(png));
		}
		byte[] js = resource("/assets/" + RailwaysUnlimited.MOD_ID + "/trackmap/signs.js");
		if (js == null)
			return "";
		return asciiOnly("\n;(function (RU_LANG, RU_PLATES) {\n" + new String(js, StandardCharsets.UTF_8) + "\n})(" + lang
			+ ", " + plates + ")\n");
	}

	/**
	 * The map serves its script without a charset, so browsers read it as Latin-1: other characters as unicode escapes
	 * (they stand only in strings and comments).
	 */
	static String asciiOnly(String text) {
		StringBuilder out = new StringBuilder(text.length());
		for (char c : text.toCharArray()) {
			if (c < 128)
				out.append(c);
			else
				out.append(String.format("\\u%04x", (int) c));
		}
		return out.toString();
	}

	/** The map's texts of one language (keys without their prefix). */
	private static JsonObject translations(String language) {
		JsonObject out = new JsonObject();
		byte[] data = resource("/assets/" + RailwaysUnlimited.MOD_ID + "/lang/" + language + ".json");
		if (data == null)
			return out;
		Map<String, String> picked = new TreeMap<>();
		JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject().entrySet()
			.forEach(e -> {
				String key = e.getKey();
				if (key.startsWith("railways_unlimited.trackmap."))
					picked.put(key.substring("railways_unlimited.trackmap.".length()), e.getValue().getAsString());
				else if (key.startsWith("railways_unlimited.speed_sign.condition.") && !key.endsWith(".tooltip")
					&& !key.endsWith(".cycle"))
					picked.put("condition." + key.substring("railways_unlimited.speed_sign.condition.".length()),
						e.getValue().getAsString());
			});
		picked.forEach(out::addProperty);
		return out;
	}

	@Nullable
	private static byte[] resource(String path) {
		try (InputStream stream = TrackMapSigns.class.getResourceAsStream(path)) {
			return stream == null ? null : stream.readAllBytes();
		} catch (IOException e) {
			return null;
		}
	}
}
