package com.davzelenec.railwaysunlimited.client.ponder;

import static com.davzelenec.railwaysunlimited.client.rules.EditorPanel.tr;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.client.rules.EditorPanel;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Condition;
import com.davzelenec.railwaysunlimited.speaker.rules.Conditions;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * Ponder scene of the announcement editor: the speakers it opens from (in a station and on a train), then a drawn
 * likeness of its screens ({@link EditorPanel}) going through an announcement step by step. Texts are in the lang
 * files: {@code railways_unlimited.ponder.editor.text_N} for the world part, {@code .panel_N} for the captions.
 */
public final class EditorScenes {
	private EditorScenes() {}

	private static final int READ = 100;

	public static void editor(SceneBuilder scene, SceneBuildingUtil util) {
		scene.title("editor", "Writing Announcements");
		scene.configureBasePlate(0, 0, 11);
		scene.scaleSceneView(0.75f);
		scene.showBasePlate();
		scene.world().showSection(util.select().fromTo(0, 1, 0, 10, 5, 8), Direction.DOWN);
		scene.idle(15);

		// where the editor opens
		BlockPos stationSpeaker = util.grid().at(3, 2, 7);
		scene.overlay().showControls(util.vector().blockSurface(stationSpeaker, Direction.NORTH), Pointing.DOWN, 50)
			.rightClick();
		scene.overlay().showText(70).text("Click a speaker to edit its announcements. One linked to a station "
			+ "announces trains arriving at, leaving and passing the station").pointAt(util.vector().blockSurface(
			stationSpeaker, Direction.NORTH)).placeNearTarget().attachKeyFrame();
		scene.idle(80);
		BlockPos trainSpeaker = util.grid().at(5, 5, 3);
		scene.overlay().showControls(util.vector().blockSurface(trainSpeaker, Direction.UP), Pointing.DOWN, 50)
			.rightClick();
		scene.overlay().showText(70).text("A speaker built into a train has no stations: it announces for its "
			+ "train, like the next stop or the destination. Both open the same editor").pointAt(util.vector()
			.blockSurface(trainSpeaker, Direction.UP)).placeNearTarget().attachKeyFrame();
		scene.idle(80);
		scene.world().hideSection(util.select().everywhere(), Direction.UP);
		scene.idle(15);

		EditorPanel panel = new EditorPanel();
		Consumer<Consumer<EditorPanel>> on = change -> scene.addInstruction(ps -> change.accept(panel));
		int[] caption = {0};
		Runnable next = () -> {
			int n = ++caption[0];
			scene.addKeyframe();
			on.accept(p -> p.caption(Component.translatable("railways_unlimited.ponder.editor.panel_" + n)));
		};
		int[] noJingles = {0, 0, 0};

		// the list of announcements
		scene.addInstruction(ps -> {
			panel.setFade(1);
			panel.show(EditorPanel.rules(List.of(), -1, true, noJingles));
			ps.addElement(panel);
		});
		next.run();
		on.accept(p -> p.point(tr("add_rule")));
		scene.idle(READ);

		// the trigger
		Rule rule = new Rule();
		next.run();
		on.accept(p -> {
			rule.steps.clear();
			p.show(EditorPanel.rule(rule, -1, 0));
			p.point(Component.translatable(rule.trigger.type.translationKey()));
		});
		scene.idle(READ + 10);

		// steps
		Step.PlayFile gong = new Step.PlayFile();
		gong.path = "gong.ogg";
		Step.Pause pause = new Step.Pause();
		pause.preset = Step.Pause.Preset.MEDIUM;
		Step.PlayByValue station = new Step.PlayByValue();
		station.folder = "stations/";
		station.value = ValueRef.variable(Variable.NEXT_STATION);
		next.run();
		on.accept(p -> p.point(tr("add_step")));
		scene.idle(25);
		List<Step> added = List.of(gong, pause, station);
		for (int i = 0; i < added.size(); i++) {
			List<Step> upTo = added.subList(0, i + 1);
			on.accept(p -> {
				rule.steps.clear();
				rule.steps.addAll(upTo);
				p.show(EditorPanel.rule(rule, rule.steps.size() - 1, 0));
				p.point(tr("add_step"));
			});
			scene.idle(25);
		}
		scene.idle(READ - 75);

		// play by value
		next.run();
		on.accept(p -> {
			p.show(EditorPanel.rule(rule, 2, 0));
			p.point(tr("edit"));
		});
		scene.idle(READ + 20);

		// values
		next.run();
		on.accept(p -> {
			p.show(EditorPanel.values(Variable.NEXT_STATION));
			p.point(Component.translatable("railways_unlimited.sounds.choose"));
		});
		scene.idle(READ + 20);

		// a condition
		Step.If late = new Step.If();
		Condition delayed = new Condition();
		delayed.left = ValueRef.variable(Variable.DELAY_MINUTES);
		delayed.op = Condition.Op.GREATER;
		delayed.right = ValueRef.literal("0");
		late.branches.getFirst().conditions = Conditions.of(delayed);
		Step.PlayFile sorry = new Step.PlayFile();
		sorry.path = "delay/late.ogg";
		Step.PlayByValue minutes = new Step.PlayByValue();
		minutes.folder = "numbers/";
		minutes.value = ValueRef.variable(Variable.DELAY_MINUTES);
		late.branches.getFirst().steps.addAll(List.of(sorry, minutes));
		next.run();
		on.accept(p -> {
			rule.steps.clear();
			rule.steps.addAll(List.of(gong, pause, station, late));
			p.show(EditorPanel.rule(rule, 3, 0));
			p.point(tr("conditions_button", 0));
		});
		scene.idle(READ + 20);

		// try and save
		next.run();
		on.accept(p -> p.point(tr("try")));
		scene.idle(READ);
		next.run();
		on.accept(p -> p.point(tr("save")));
		scene.idle(READ);

		// editing several steps
		next.run();
		on.accept(p -> {
			p.show(EditorPanel.rule(rule, 0, 2));
			p.point(tr("copy"));
		});
		scene.idle(READ + 20);

		// shared functions
		AnnouncementFunction sayNumber = function("say_number", "number", AnnouncementFunction.ParamType.NUMBER);
		AnnouncementFunction announce = function("announce", "station", AnnouncementFunction.ParamType.TEXT);
		next.run();
		on.accept(p -> {
			p.show(EditorPanel.rules(List.of(rule), 0, true, noJingles));
			p.point(tr("functions"));
		});
		scene.idle(50);
		on.accept(p -> {
			p.show(EditorPanel.functions(List.of(sayNumber, announce), 0));
			p.point(tr("edit"));
		});
		scene.idle(READ);

		// built-in functions
		next.run();
		on.accept(p -> p.show(EditorPanel.builtins("digits")));
		scene.idle(READ + 10);

		// jingles
		next.run();
		on.accept(p -> {
			p.show(EditorPanel.rules(List.of(rule), 0, true, new int[] {1, 0, 1}));
			p.point(tr("jingle.intro").append(" (1)"));
		});
		scene.idle(READ);

		// sound volumes
		next.run();
		on.accept(p -> p.point(tr("sounds")));
		scene.idle(50);
		on.accept(p -> {
			p.show(EditorPanel.volumes("", List.of("gongs/", "numbers/", "stations/"), List.of(), -1,
				Component.empty()));
			p.point(Component.empty());
		});
		scene.idle(30);
		List<EditorPanel.VolumeFile> stations = List.of(new EditorPanel.VolumeFile("Hillside.ogg", 100, false),
			new EditorPanel.VolumeFile("Main Station.ogg", 65, false),
			new EditorPanel.VolumeFile("Old Town.ogg", 100, false));
		on.accept(p -> p.show(EditorPanel.volumes("stations/", List.of(), stations, -1, Component.empty())));
		scene.idle(READ - 80);

		next.run();
		int[] slid = {100, 90, 75, 60};
		for (int volume : slid) {
			on.accept(p -> {
				List<EditorPanel.VolumeFile> files = new ArrayList<>(stations);
				files.set(2, new EditorPanel.VolumeFile("Old Town.ogg", volume, volume != 100));
				p.show(EditorPanel.volumes("stations/", List.of(), files, 2, Component.empty()));
				p.point(Component.translatable("railways_unlimited.sound_volumes.volume", volume));
			});
			scene.idle(12);
		}
		on.accept(p -> p.point(Component.literal("▶")));
		scene.idle(READ - 20);

		next.run();
		on.accept(p -> p.point(Component.translatable("railways_unlimited.sound_volumes.level_all")));
		scene.idle(40);
		on.accept(p -> {
			p.show(EditorPanel.volumes("stations/", List.of(), List.of(
				new EditorPanel.VolumeFile("Hillside.ogg", 85, true),
				new EditorPanel.VolumeFile("Main Station.ogg", 120, true),
				new EditorPanel.VolumeFile("Old Town.ogg", 70, true)), 2,
				Component.translatable("railways_unlimited.sound_volumes.leveled", 3)));
			p.point(tr("save"));
		});
		scene.idle(READ);

		// who may edit
		next.run();
		on.accept(p -> p.point(Component.empty()));
		scene.idle(READ);
		scene.markAsFinished();
	}

	/** A shared function for the list, its description from the lang file. */
	private static AnnouncementFunction function(String name, String param, AnnouncementFunction.ParamType type) {
		AnnouncementFunction f = new AnnouncementFunction();
		f.name = name;
		f.description = Component.translatable("railways_unlimited.ponder.editor.function." + name).getString();
		f.params = new ArrayList<>(List.of(new AnnouncementFunction.Param(1, param, type, "")));
		Step.PlayByValue play = new Step.PlayByValue();
		play.folder = name.equals("say_number") ? "numbers/" : "stations/";
		play.value = ValueRef.local(param);
		f.body = new ArrayList<>(List.of(play));
		return f;
	}
}
