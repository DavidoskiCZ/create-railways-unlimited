package com.davzelenec.railwaysunlimited.client.ponder;

import java.util.List;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SignRules.Action;
import com.davzelenec.railwaysunlimited.sign.SignRules.Condition;
import com.davzelenec.railwaysunlimited.sign.SignRules.Rule;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.davzelenec.railwaysunlimited.sign.StackSize;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SignalAspect;

import com.simibubi.create.AllItems;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ponder scenes of the light signal: on its own, and together with a speed sign. Texts are in the lang files
 * ({@code railways_unlimited.ponder.light_signal.*}, {@code railways_unlimited.ponder.light_signal_with_sign.*}).
 */
public final class LightSignalScenes {
	private LightSignalScenes() {}

	public static void signal(SceneBuilder scene, SceneBuildingUtil util) {
		scene.title("light_signal", "Light Signals");
		scene.configureBasePlate(0, 0, 9);
		scene.scaleSceneView(0.9f);
		scene.showBasePlate();

		BlockPos signal = util.grid().at(6, 1, 1);
		BlockPos post = util.grid().at(3, 1, 5);
		BlockPos wall = util.grid().at(6, 3, 6);
		Selection track = util.select().fromTo(0, 1, 3, 8, 1, 3);
		Selection postHead = util.select().fromTo(3, 1, 5, 3, 3, 5);
		Selection column = util.select().fromTo(7, 1, 6, 7, 3, 6);
		ItemStack item = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get());
		Vec3 headTop = util.vector().of(3.5, 3.6, 5.5);

		scene.idle(10);
		scene.world().showSection(track, Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(signal), Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Light signals show what a Create train signal says, with coloured lamps")
			.independent(20);
		scene.idle(80);

		// linking
		scene.overlay().showControls(util.vector().topOf(signal), Pointing.DOWN, 50).rightClick().withItem(item);
		scene.idle(7);
		scene.overlay().showOutlineWithText(util.select().position(signal), 70)
			.colored(PonderPalette.GREEN)
			.text("First click the train signal with the light signal to link them")
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		// on a post
		scene.world().showSection(postHead, Direction.DOWN);
		aspect(scene, post, SignalAspect.GREEN);
		scene.idle(10);
		Vec3 base = util.vector().of(3.5, 1, 5.5);
		AABB mast = new AABB(base, base).inflate(0.15, 0, 0.15).expandTowards(0, 3, 0);
		scene.overlay().chaseBoundingBoxOutline(PonderPalette.WHITE, "height", mast, 70);
		scene.overlay().showText(80)
			.text("Then place it up to 32 blocks away. On top of a block it stands on a post turned to the track; look up along the post and click to pick its height")
			.pointAt(headTop)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		// hanging
		scene.world().showSection(column, Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(wall), Direction.EAST);
		aspect(scene, wall, SignalAspect.GREEN);
		scene.idle(10);
		scene.overlay().showText(70)
			.text("Placed against the side of a block it hangs from it. Any number of heads can follow one signal")
			.pointAt(util.vector().blockSurface(wall, Direction.WEST))
			.placeNearTarget();
		scene.idle(80);

		// what it shows
		Vec3 lamps = util.vector().of(3.5, 3.5, 5.5);
		show(scene, post, wall, SignalAspect.GREEN);
		scene.overlay().showText(60)
			.text("Green: the way ahead is free")
			.pointAt(lamps)
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(70);
		show(scene, post, wall, SignalAspect.RED);
		scene.overlay().showText(60)
			.text("Red: stop, a train is in the section behind the signal")
			.pointAt(lamps)
			.placeNearTarget();
		scene.idle(70);
		show(scene, post, wall, SignalAspect.YELLOW);
		scene.overlay().showText(90)
			.text("Yellow: the next signal on the route of the coming scheduled train shows red. Only the look: for Create's trains it is still green")
			.pointAt(lamps)
			.placeNearTarget();
		scene.idle(100);
		show(scene, post, wall, SignalAspect.YELLOW_BLINK);
		scene.overlay().showText(90)
			.text("Blinking yellow: the route is not known (a train driven by hand, or none) and only some of the ways behind show red")
			.pointAt(lamps)
			.placeNearTarget();
		scene.idle(100);
		show(scene, post, wall, SignalAspect.RED_BLINK);
		scene.overlay().showText(60)
			.text("Blinking red: the train signal is invalid")
			.pointAt(lamps)
			.placeNearTarget();
		scene.idle(70);
		show(scene, post, wall, SignalAspect.DARK);
		scene.overlay().showText(60)
			.text("With no signal linked it stays dark")
			.pointAt(lamps)
			.placeNearTarget();
		scene.idle(70);
		show(scene, post, wall, SignalAspect.GREEN);

		scene.overlay().showText(80)
			.text("Sneak-click anywhere else with the item to forget its signal. Engineer's Goggles outline the signal of the head you look at")
			.independent(20)
			.attachKeyFrame();
		scene.idle(90);

		// the wrench picks the size
		scene.overlay().showText(130)
			.text("Click it with a wrench to make it larger, again for smaller and once more for the normal size. Hung on a signal gantry it starts large")
			.pointAt(lamps)
			.placeNearTarget()
			.attachKeyFrame();
		for (StackSize size : new StackSize[] { StackSize.LARGE, StackSize.SMALL, StackSize.NORMAL }) {
			scene.overlay().showControls(lamps.add(0, 1, 0), Pointing.DOWN, 25).rightClick()
				.withItem(AllItems.WRENCH.asStack());
			scene.idle(8);
			scene.world().modifyBlockEntity(post, LightSignalBlockEntity.class, be -> be.setSize(size));
			scene.idle(35);
		}
		scene.markAsFinished();
	}

	/** A light signal and a speed sign on one post, and hanging under each other. */
	public static void withSign(SceneBuilder scene, SceneBuildingUtil util) {
		scene.title("light_signal_with_sign", "Light Signals with Speed Signs");
		scene.configureBasePlate(0, 0, 7);
		scene.showBasePlate();

		BlockPos signal = util.grid().at(5, 1, 1);
		BlockPos sign = util.grid().at(2, 1, 4);
		BlockPos hangingSign = util.grid().at(5, 3, 5);
		BlockPos hangingHead = util.grid().at(5, 2, 5);
		ItemStack item = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get());

		scene.idle(10);
		scene.world().showSection(util.select().fromTo(0, 1, 2, 6, 1, 2), Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(signal), Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(sign), Direction.DOWN);
		scene.idle(15);

		// a head onto the post of a sign
		Vec3 board = util.vector().of(2.5, 1.6, 4.5);
		scene.overlay().showControls(board.add(0, 0.6, 0), Pointing.DOWN, 50).rightClick().withItem(item);
		scene.idle(10);
		scene.world().setBlock(sign, RUBlocks.SPEED_SIGN.get().defaultBlockState()
			.setValue(SpeedSignBlock.FACING, Direction.WEST).setValue(SpeedSignBlock.HEIGHT, 2), false);
		scene.world().setBlock(sign.above(), RUBlocks.SPEED_SIGN_POST.get().defaultBlockState()
			.setValue(SpeedSignPostBlock.FACING, Direction.WEST).setValue(SpeedSignPostBlock.TOP, true), false);
		scene.world().modifyBlockEntityNBT(util.select().position(sign), SpeedSignBlockEntity.class, nbt -> {
			nbt.put("SignRules", new SignRules(List.of(new Rule(Condition.ALWAYS, Action.limit(60)))).write());
			nbt.putFloat("Yaw", 125);
			ListTag heads = new ListTag();
			CompoundTag head = new CompoundTag();
			head.put("Offset", NbtUtils.writeBlockPos(signal.subtract(sign)));
			head.putBoolean("Above", true);
			heads.add(head);
			nbt.put("SignalHeads", heads);
		});
		heads(scene, sign, SignalAspect.GREEN, SignalAspect.DARK);
		scene.idle(5);
		scene.overlay().showText(90)
			.text("Click the post of a speed sign with a linked light signal: the head goes onto it, above the boards or below them by where you click")
			.pointAt(util.vector().of(2.5, 2.6, 4.5))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(70)
			.text("The other way round works too: click the post of a light signal with a speed sign")
			.pointAt(board)
			.placeNearTarget();
		scene.idle(80);
		scene.overlay().showOutlineWithText(util.select().position(signal), 80)
			.colored(PonderPalette.GREEN)
			.text("The sign then uses the very spot of the track of the signal, with no track to click")
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);
		heads(scene, sign, SignalAspect.YELLOW, SignalAspect.DARK);
		scene.idle(20);

		// hanging
		scene.world().showSection(util.select().fromTo(6, 1, 5, 6, 3, 5), Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(hangingSign), Direction.EAST);
		scene.idle(10);
		scene.overlay().showControls(util.vector().blockSurface(hangingSign, Direction.DOWN), Pointing.UP, 40)
			.rightClick().withItem(item);
		scene.idle(7);
		scene.world().showSection(util.select().position(hangingHead), Direction.DOWN);
		scene.world().modifyBlockEntity(hangingHead, LightSignalBlockEntity.class,
			be -> be.showAspect(SignalAspect.GREEN));
		scene.overlay().showText(70)
			.text("Hanging ones go under each other: click the bottom of one with the other")
			.pointAt(util.vector().blockSurface(hangingHead, Direction.WEST))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);
		scene.overlay().showText(70)
			.text("On a signal gantry they hang on its side over their track, the sign above or below the light")
			.independent(20);
		scene.idle(80);
		scene.markAsFinished();
	}

	private static void aspect(SceneBuilder scene, BlockPos pos, SignalAspect aspect) {
		scene.world().modifyBlockEntity(pos, LightSignalBlockEntity.class, be -> be.showAspect(aspect));
	}

	private static void show(SceneBuilder scene, BlockPos post, BlockPos wall, SignalAspect aspect) {
		aspect(scene, post, aspect);
		aspect(scene, wall, aspect);
	}

	private static void heads(SceneBuilder scene, BlockPos sign, SignalAspect above, SignalAspect below) {
		scene.world().modifyBlockEntity(sign, SpeedSignBlockEntity.class, be -> be.showAspects(above, below));
	}
}
