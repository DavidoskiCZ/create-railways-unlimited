package com.davzelenec.railwaysunlimited.compat;

import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainInfo;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;

import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;

/**
 * Server option "Track Map: line, destination and delay": on Create Track Map's web map a train driving by
 * schedule is named by its line (Create Railways Navigator's) and destination when hovered, e.g. "S1 → C" (without a
 * line its name: "Train 3 → C"), and drawn green, orange or red by its delay. Other trains stay as they are.
 * <p>
 * The map's server runs on its own threads: the values are worked out on the server thread once a second and only
 * read there. They go to the browser in the map's train data (field "railwaysUnlimited"); the map's script is
 * served with two small changes that use them.
 */
public final class TrackMapTrains {
	public static final String MOD_ID = "createtrackmap";
	private static final String FIELD = "railwaysUnlimited";

	/** What the map shows for one train. */
	private record Info(String label, String delay) {}

	private static final Map<UUID, Info> INFO = new ConcurrentHashMap<>();
	private static volatile boolean active;
	private static boolean warned;

	private TrackMapTrains() {}

	private static boolean wanted() {
		return RUServerConfig.SPEC.isLoaded() && RUServerConfig.TRACK_MAP_TRAINS.get()
			&& ModList.get().isLoaded(MOD_ID);
	}

	/** Once a second on the server thread. */
	public static void tick(MinecraftServer server) {
		if (!wanted()) {
			active = false;
			INFO.clear();
			return;
		}
		int late = RUServerConfig.TRACK_MAP_LATE_SECONDS.get();
		int veryLate = RUServerConfig.TRACK_MAP_VERY_LATE_SECONDS.get();
		Map<UUID, Info> now = new java.util.HashMap<>();
		for (Train train : Create.RAILWAYS.trains.values()) {
			if (train.runtime == null || train.runtime.paused || train.runtime.getSchedule() == null
				|| train.runtime.completed)
				continue;
			Map<Variable, String> line = new EnumMap<>(Variable.class);
			Navigator.putLine(line, train.id, null);
			String destination = TrainInfo.destination(train);
			String name = line.getOrDefault(Variable.LINE, TrainInfo.name(train));
			String label = destination.isBlank() ? null : name + " → " + destination;
			long seconds = TrainDelays.seconds(train);
			String delay = seconds >= veryLate ? "very-late" : seconds >= late ? "late" : "on-time";
			now.put(train.id, new Info(label, delay));
		}
		INFO.keySet().retainAll(now.keySet());
		INFO.putAll(now);
		active = true;
	}

	public static void clear() {
		active = false;
		INFO.clear();
	}

	/** The map's train data (JSON) with our values added to each train we know. */
	public static String addToTrainData(String json) {
		String signs = TrackMapSigns.token();
		if (!active && signs == null || json == null || !json.contains("\"trains\""))
			return json;
		try {
			JsonElement root = JsonParser.parseString(json);
			if (!root.isJsonObject() || !root.getAsJsonObject().has("trains"))
				return json;
			if (signs != null)
				root.getAsJsonObject().addProperty("railwaysUnlimitedSigns", signs);
			if (!active)
				return root.toString();
			JsonArray trains = root.getAsJsonObject().getAsJsonArray("trains");
			for (JsonElement element : trains) {
				JsonObject train = element.getAsJsonObject();
				Info info = INFO.get(UUID.fromString(train.get("id").getAsString()));
				if (info == null)
					continue;
				JsonObject ours = new JsonObject();
				if (info.label() != null)
					ours.addProperty("label", escape(info.label()));
				ours.addProperty("delay", info.delay());
				train.add(FIELD, ours);
			}
			return root.toString();
		} catch (RuntimeException e) {
			return json;
		}
	}

	/** The map draws the name as HTML: station and line names are text. */
	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	/**
	 * The map's script with our label in the hover text and a class for the delay on each car; colours for the
	 * classes added at its end. Unchanged when the option is off or the script is not the one we know.
	 */
	public static byte[] patchScript(byte[] script) {
		boolean signs = TrackMapSigns.wanted();
		if (!wanted() && !signs)
			return script;
		String js = new String(script, StandardCharsets.UTF_8);
		if (wanted())
			js = patchTrains(js);
		if (signs) {
			String hook = "const dmgr = new DataManager()";
			if (js.contains(hook))
				js = js.replace(hook, hook + "; window.railwaysUnlimitedData = dmgr") + TrackMapSigns.script();
			else
				RailwaysUnlimited.LOGGER.warn("Create Track Map's script has changed; speed signs are not drawn");
		}
		return js.getBytes(StandardCharsets.UTF_8);
	}

	private static String patchTrains(String js) {
		String newline = js.contains("\r\n") ? "\r\n" : "\n";
		String label = "(train." + FIELD + " && train." + FIELD + ".label ? train." + FIELD + ".label : train.name)";
		String[][] changes = {
			{ "className: \"train\" + (leadCar === i ? \" lead-car\" : \"\"),",
				"className: \"train\" + (leadCar === i ? \" lead-car\" : \"\") + (train." + FIELD + " ? \" ru-\" + train."
					+ FIELD + ".delay : \"\")," },
			{ "? train.name" + newline, "? " + label + newline },
			{ "`${train.name} <span class=\"car-number\">", "`${" + label + "} <span class=\"car-number\">" },
			{ "const dmgr = new DataManager()",
				"const dmgr = new DataManager(); window.railwaysUnlimitedTrains = dmgr.trainStatusStream" },
		};
		for (String[] change : changes) {
			if (!js.contains(change[0])) {
				if (!warned)
					RailwaysUnlimited.LOGGER.warn("Create Track Map's script has changed; trains are drawn as it does");
				warned = true;
				return js;
			}
			js = js.replace(change[0], change[1]);
		}
		js += "\n;(function () {\n"
			+ "  const style = document.createElement(\"style\")\n"
			+ "  style.textContent = \".train.ru-on-time { stroke: #2ea043 } .train.ru-late { stroke: #f0883e }"
			+ " .train.ru-very-late { stroke: #e5534b }\"\n"
			+ "  document.head.appendChild(style)\n"
			// the map hears about trains only when one moves: a train standing still would keep its colour, so
			// after 2 s without news the trains are fetched and drawn anew
			+ "  let last = Date.now()\n"
			+ "  setInterval(() => {\n"
			+ "    const stream = window.railwaysUnlimitedTrains\n"
			+ "    if (!stream || !stream.onmessage) return\n"
			+ "    if (!stream.railwaysUnlimitedHooked) {\n"
			+ "      stream.addEventListener(\"message\", () => { last = Date.now() })\n"
			+ "      stream.railwaysUnlimitedHooked = true\n"
			+ "    }\n"
			+ "    if (Date.now() - last < 2000) return\n"
			+ "    fetch(\"api/trains\").then((resp) => resp.text()).then((data) => {\n"
			+ "      if (Date.now() - last < 2000) return\n"
			+ "      last = Date.now()\n"
			+ "      stream.onmessage({ data })\n"
			+ "    }).catch(() => {})\n"
			+ "  }, 1000)\n"
			+ "})()\n";
		return js;
	}
}
