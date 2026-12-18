package com.davzelenec.railwaysunlimited.client.ponder;

import java.util.List;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity;
import com.davzelenec.railwaysunlimited.gantry.GantryStyle;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SignRules.Action;
import com.davzelenec.railwaysunlimited.sign.SignRules.Condition;
import com.davzelenec.railwaysunlimited.sign.SignRules.Rule;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SignalAspect;
import com.simibubi.create.AllItems;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ponder scene of the signal gantry. Texts are in the lang files ({@code railways_unlimited.ponder.signal_gantry.*}). */
public final class GantryScenes {
	private GantryScenes() {}

	/** How far the view turns to face the side things hang on. */
	private static final float TURN = 45;

	/** Hanging on the west side: facing west. */
	private static final float YAW = 90;

	/** Where a stack hangs in the block at {@code pos} on the scene's gantry (as GantryMount saves it). */
	private static CompoundTag mountTag(BlockPos pos, BlockPos controller) {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("X", 0.2875);
		tag.putDouble("Y", -0.5);
		tag.putDouble("Z", 0.5);
		tag.putFloat("Yaw", YAW);
		tag.put("Controller", NbtUtils.writeBlockPos(controller.subtract(pos)));
		return tag;
	}

	/** The gantry knows what hangs on it (and draws their carriers). */
	private static void mounted(SceneBuilder scene, SceneBuildingUtil util, BlockPos controller, BlockPos... hanging) {
		long[] offsets = new long[hanging.length];
		for (int i = 0; i < hanging.length; i++)
			offsets[i] = hanging[i].subtract(controller).asLong();
		scene.world().modifyBlockEntityNBT(util.select().position(controller), GantryBlockEntity.class,
			nbt -> nbt.putLongArray("Mounted", offsets));
	}

	public static void gantry(SceneBuilder scene, SceneBuildingUtil util) {
		scene.title("signal_gantry", "Signal Gantries");
		scene.configureBasePlate(0, 0, 9);
		scene.scaleSceneView(0.65f);
		scene.showBasePlate();

		BlockPos controller = util.grid().at(4, 1, 0);
		BlockPos firstSignal = util.grid().at(1, 1, 1);
		BlockPos secondSignal = util.grid().at(1, 1, 7);
		// on the west side of the gantry (towards the viewer), as GantryMounts.spot puts them
		BlockPos light = util.grid().at(3, 5, 2);
		BlockPos over = util.grid().at(3, 5, 6);
		ItemStack gantryItem = new ItemStack(RUBlocks.SIGNAL_GANTRY_ITEM.get());
		ItemStack lightItem = new ItemStack(RUBlocks.LIGHT_SIGNAL_ITEM.get());
		ItemStack signItem = new ItemStack(RUBlocks.SPEED_SIGN_ITEM.get());

		scene.idle(10);
		scene.world().showSection(util.select().fromTo(0, 1, 2, 8, 1, 2), Direction.DOWN);
		scene.idle(3);
		scene.world().showSection(util.select().fromTo(0, 1, 6, 8, 1, 6), Direction.DOWN);
		scene.idle(5);
		scene.world().showSection(util.select().position(firstSignal).add(util.select().position(secondSignal)),
			Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(70)
			.text("Signal gantries carry light signals and speed signs over parallel tracks")
			.independent(20);
		scene.idle(80);

		// picking the outer tracks
		scene.overlay().showControls(util.vector().topOf(4, 1, 2), Pointing.DOWN, 40).rightClick().withItem(gantryItem);
		scene.idle(7);
		scene.overlay().showOutline(PonderPalette.GREEN, "first", util.select().position(4, 1, 2), 80);
		scene.idle(25);
		scene.overlay().showControls(util.vector().topOf(4, 1, 6), Pointing.DOWN, 40).rightClick().withItem(gantryItem);
		scene.idle(7);
		scene.overlay().showOutline(PonderPalette.GREEN, "second", util.select().position(4, 1, 6), 60);
		scene.overlay().showText(80)
			.text("Click one outer track with the Signal Gantry, then the other one. Straight or curved, at any angle, as long as they run side by side")
			.pointAt(util.vector().topOf(4, 1, 6))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		// the preview
		AABB outline = new AABB(4, 1, 0, 5, 5.4, 9);
		scene.overlay().chaseBoundingBoxOutline(PonderPalette.WHITE, "preview", outline, 180);
		scene.overlay().showControls(util.vector().of(4.5, 5.5, 4.5), Pointing.DOWN, 60).scroll().whileCTRL();
		scene.overlay().showText(80)
			.text("It shows in the world before it is built. Ctrl + mouse wheel sets its height, Shift + mouse wheel how far its columns stand from the tracks")
			.pointAt(util.vector().of(4.5, 5.4, 4.5))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);
		scene.overlay().showText(70)
			.text("Alt + mouse wheel picks its style. What it costs shows above the hotbar")
			.pointAt(util.vector().of(4.5, 5.4, 4.5))
			.placeNearTarget();
		scene.idle(80);

		// building
		scene.overlay().showControls(util.vector().topOf(4, 1, 6), Pointing.DOWN, 30).rightClick().withItem(gantryItem);
		scene.idle(7);
		scene.world().showSection(util.select().position(controller), Direction.DOWN);
		scene.idle(15);
		scene.overlay().showText(90)
			.text("Click once more to build it. Each column reaches down to its own ground, so it stands on a slope too, and has a ladder to climb up")
			.pointAt(util.vector().of(4.5, 3, 0.5))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		// styles
		scene.overlay().showText(90)
			.text("Styles: steel, dark steel, wood, brass and copper, each made of its own materials")
			.pointAt(util.vector().of(4.5, 5, 4.5))
			.placeNearTarget()
			.attachKeyFrame();
		for (GantryStyle style : List.of(GantryStyle.DARK_STEEL, GantryStyle.WOOD, GantryStyle.BRASS, GantryStyle.COPPER,
			GantryStyle.STEEL)) {
			scene.idle(18);
			scene.world().modifyBlockEntityNBT(util.select().position(controller), GantryBlockEntity.class,
				nbt -> nbt.putString("Style", style.id));
		}
		scene.idle(20);

		// a light signal on it; the view turns to face the side it hangs on
		scene.rotateCameraY(-TURN);
		scene.idle(20);
		Vec3 deckOverFirst = util.vector().of(4.5, 5, 2.5);
		scene.overlay().showControls(deckOverFirst, Pointing.DOWN, 40).rightClick().withItem(lightItem);
		scene.idle(7);
		mounted(scene, util, controller, light);
		scene.world().showSection(util.select().position(light), Direction.DOWN);
		scene.world().modifyBlockEntity(light, LightSignalBlockEntity.class, be -> be.showAspect(SignalAspect.GREEN));
		scene.idle(5);
		scene.overlay().showOutline(PonderPalette.GREEN, "signal", util.select().position(firstSignal), 70);
		scene.overlay().showText(80)
			.text("Click anywhere on it with a linked light signal: the head hangs on its side over the track of its signal, on the side its trains come from. It hangs there large: a wrench click picks another size")
			.pointAt(util.vector().of(3.3, 5.0, 2.5))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		// a sign under a light
		scene.world().setBlock(over, RUBlocks.LIGHT_SIGNAL.get().defaultBlockState()
			.setValue(SpeedSignBlock.FACING, Direction.WEST)
			.setValue(SpeedSignBlock.GANTRY, true), false);
		scene.world().modifyBlockEntityNBT(util.select().position(over), LightSignalBlockEntity.class, nbt -> {
			nbt.put("Offset", NbtUtils.writeBlockPos(secondSignal.subtract(over)));
			nbt.putFloat("Yaw", YAW);
			nbt.put("GantryMount", mountTag(over, controller));
			nbt.putByte("Size", (byte) 2);
		});
		mounted(scene, util, controller, light, over);
		scene.world().modifyBlockEntity(over, LightSignalBlockEntity.class, be -> be.showAspect(SignalAspect.RED));
		scene.world().showSection(util.select().position(over), Direction.DOWN);
		scene.idle(20);
		// clicked on the girder: the sign goes under the head
		scene.overlay().showControls(util.vector().of(3.5, 4.75, 6.5), Pointing.RIGHT, 40).rightClick()
			.withItem(signItem);
		scene.idle(10);
		scene.world().setBlock(over, RUBlocks.SPEED_SIGN.get().defaultBlockState()
			.setValue(SpeedSignBlock.FACING, Direction.WEST)
			.setValue(SpeedSignBlock.GANTRY, true), false);
		scene.world().modifyBlockEntityNBT(util.select().position(over), SpeedSignBlockEntity.class, nbt -> {
			nbt.put("SignRules", new SignRules(List.of(new Rule(Condition.ALWAYS, Action.limit(80)))).write());
			nbt.putFloat("Yaw", YAW);
			nbt.put("GantryMount", mountTag(over, controller));
			nbt.putByte("Size", (byte) 2);
			CompoundTag track = new CompoundTag();
			track.putInt("X", 0);
			track.putInt("Y", -4);
			track.putInt("Z", 0);
			nbt.put("TargetTrack", track);
			ListTag heads = new ListTag();
			CompoundTag head = new CompoundTag();
			head.put("Offset", NbtUtils.writeBlockPos(secondSignal.subtract(over)));
			head.putBoolean("Above", true);
			heads.add(head);
			nbt.put("SignalHeads", heads);
		});
		scene.world().modifyBlockEntity(over, SpeedSignBlockEntity.class,
			be -> be.showAspects(SignalAspect.RED, SignalAspect.DARK));
		scene.idle(5);
		scene.overlay().showText(90)
			.text("A speed sign hangs there too, over its own track (with no track picked, over the one nearest the click). On a light it goes above the head when the walkway is clicked, below it when the girder is. Nothing hangs below the girder")
			.pointAt(util.vector().of(3.3, 5.2, 6.5))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);
		scene.overlay().showText(70)
			.text("A speed sign or light signal standing where a column goes moves onto the gantry over its track")
			.independent(20);
		scene.idle(80);

		// taking it down
		scene.rotateCameraY(TURN);
		scene.idle(20);
		scene.overlay().showControls(util.vector().blockSurface(controller.above(), Direction.WEST), Pointing.LEFT, 50)
			.rightClick().whileSneaking().withItem(AllItems.WRENCH.asStack());
		scene.idle(7);
		scene.overlay().showText(90)
			.text("Breaking any part takes the whole gantry down with all that hangs on it, and drops what it was made of. Sneak-click it with a wrench to get it all back into the inventory")
			.independent(20)
			.attachKeyFrame();
		scene.idle(100);
		scene.markAsFinished();
	}
}
