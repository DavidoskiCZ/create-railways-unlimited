package com.davzelenec.railwaysunlimited.client.ponder;

import java.util.List;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SignRules.Action;
import com.davzelenec.railwaysunlimited.sign.SignRules.Condition;
import com.davzelenec.railwaysunlimited.sign.SignRules.Rule;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.StackSize;
import com.simibubi.create.AllItems;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ponder scene of the speed sign. Texts are in the lang files ({@code railways_unlimited.ponder.speed_sign.*}). */
public final class SpeedSignScenes {
	private SpeedSignScenes() {}

	public static void sign(SceneBuilder scene, SceneBuildingUtil util) {
		scene.title("speed_sign", "Speed Signs");
		scene.configureBasePlate(0, 0, 9);
		scene.scaleSceneView(0.9f);
		scene.showBasePlate();

		BlockPos post = util.grid().at(3, 1, 5);
		BlockPos trackSpot = util.grid().at(3, 1, 3);
		BlockPos wall = util.grid().at(6, 3, 6);
		Selection track = util.select().fromTo(0, 1, 3, 8, 1, 3);
		Selection postSign = util.select().fromTo(3, 1, 5, 3, 3, 5);
		Selection column = util.select().fromTo(7, 1, 6, 7, 3, 6);
		ItemStack sign = new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get());
		Vec3 board = util.vector().of(3.5, 3.6, 5.5);

		scene.idle(10);
		scene.world().showSection(track, Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Speed signs tell trains how fast they may go")
			.independent(20);
		scene.idle(80);

		// linking to the track
		scene.overlay().showControls(util.vector().topOf(trackSpot), Pointing.DOWN, 50).rightClick().withItem(sign);
		scene.idle(7);
		scene.overlay().showOutlineWithText(util.select().position(trackSpot), 70)
			.colored(PonderPalette.GREEN)
			.text("First click the track with the sign, like with a signal: the spot and the direction it is for")
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		// on a post
		scene.world().showSection(postSign, Direction.DOWN);
		scene.idle(10);
		Vec3 base = util.vector().of(3.5, 1, 5.5);
		AABB column3 = new AABB(base, base).inflate(0.15, 0, 0.15).expandTowards(0, 3, 0);
		scene.overlay().chaseBoundingBoxOutline(PonderPalette.WHITE, "height", column3, 70);
		scene.overlay().showText(70)
			.text("Placed on top of a block it stands on a post at the angle of the track. Look up along the post and click to pick its height")
			.pointAt(board)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		// hanging
		scene.world().showSection(column, Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(wall), Direction.EAST);
		scene.idle(10);
		scene.overlay().showText(60)
			.text("Placed against the side of a block it hangs from it")
			.pointAt(util.vector().blockSurface(wall, Direction.WEST))
			.placeNearTarget();
		scene.idle(70);

		// the editor
		scene.overlay().showControls(board, Pointing.DOWN, 40).rightClick();
		scene.idle(7);
		scene.overlay().showText(70)
			.text("Click a sign to set its rules, up to four: \"when [condition] → limit the speed to X km/h\" or \"→ cancel all limits\"")
			.pointAt(board)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);
		scene.overlay().showText(60)
			.text("A new sign cancels all limits: a black stripe")
			.pointAt(board)
			.placeNearTarget();
		scene.idle(70);

		rules(scene, util, post, new Rule(Condition.ALWAYS, Action.limit(60)));
		scene.overlay().showText(70)
			.text("\"Always → limit to 60\": any whole km/h from 10 to 300. Every rule gets a yellow board")
			.pointAt(board)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		rules(scene, util, post, new Rule(Condition.ALWAYS, Action.limit(60)), new Rule(Condition.RAIN, Action.limit(40)));
		scene.overlay().showText(90)
			.text("A condition adds a plate under its board: rain, thunderstorm, day, night, passenger or freight train, or to the branch at the next switch")
			.pointAt(board)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(80)
			.text("A rule whose condition holds beats \"always\": here 40 in the rain, 60 otherwise. If no rule applies, the sign says nothing")
			.pointAt(board)
			.placeNearTarget();
		scene.idle(90);
		scene.overlay().showText(70)
			.text("The arrows move a rule up or down, ✕ removes it; Copy and Paste carry the rules to other signs")
			.independent(20);
		scene.idle(80);

		// what trains do
		scene.overlay().showText(90)
			.text("Trains driven by a schedule brake before a lower limit. A higher limit or a cancel holds once their rear has passed the sign")
			.independent(20)
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(80)
			.text("A train driven by hand brakes down to the limit, shown on its speed gauge. Stopping at a station ends all limits")
			.independent(20);
		scene.idle(90);
		scene.overlay().showText(80)
			.text("Two signs for opposite directions can share one spot of the track; travel times in the timetable count with the signs")
			.independent(20);
		scene.idle(90);

		// the wrench picks the size
		scene.overlay().showText(130)
			.text("A wrench click makes a sign larger, again smaller and once more normal, with what is on its post. Hung on a signal gantry it starts large")
			.pointAt(board)
			.placeNearTarget()
			.attachKeyFrame();
		for (StackSize size : new StackSize[] { StackSize.LARGE, StackSize.SMALL, StackSize.NORMAL }) {
			scene.overlay().showControls(board.add(0, 1, 0), Pointing.DOWN, 25).rightClick()
				.withItem(AllItems.WRENCH.asStack());
			scene.idle(8);
			scene.world().modifyBlockEntity(post, SpeedSignBlockEntity.class, be -> be.setSize(size));
			scene.idle(35);
		}
		scene.markAsFinished();
	}

	private static void rules(SceneBuilder scene, SceneBuildingUtil util, BlockPos pos, Rule... rules) {
		SignRules signRules = new SignRules(List.of(rules));
		scene.world().modifyBlockEntityNBT(util.select().position(pos),
			SpeedSignBlockEntity.class, nbt -> nbt.put("SignRules", signRules.write()));
	}
}
