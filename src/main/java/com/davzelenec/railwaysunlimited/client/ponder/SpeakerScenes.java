package com.davzelenec.railwaysunlimited.client.ponder;

import com.davzelenec.railwaysunlimited.RUBlocks;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ponder scenes of the speaker. Texts are in the lang files ({@code railways_unlimited.ponder.speaker.*}). */
public final class SpeakerScenes {
	private SpeakerScenes() {}

	public static void linking(SceneBuilder scene, SceneBuildingUtil util) {
		scene.title("speaker", "Station Speakers");
		scene.configureBasePlate(0, 0, 11);
		scene.scaleSceneView(0.8f);
		scene.showBasePlate();

		BlockPos station = util.grid().at(5, 1, 1);
		BlockPos first = util.grid().at(3, 2, 7);
		BlockPos second = util.grid().at(7, 2, 7);
		Selection track = util.select().fromTo(0, 1, 1, 10, 1, 3);
		Selection platform = util.select().fromTo(0, 1, 5, 10, 3, 8).substract(util.select().position(first))
			.substract(util.select().position(second));
		ItemStack speaker = new ItemStack(RUBlocks.SPEAKER_ITEM.get());

		scene.idle(10);
		scene.world().showSection(track, Direction.DOWN);
		scene.idle(10);
		scene.world().showSection(platform, Direction.DOWN);
		scene.idle(20);

		scene.overlay().showText(80)
			.text("Speakers play announcements at stations and on trains, put together from your own recordings")
			.independent(20);
		scene.idle(90);

		// pick the station with the speaker in hand
		scene.overlay().showControls(util.vector().topOf(station), Pointing.DOWN, 50).rightClick().withItem(speaker);
		scene.idle(7);
		scene.overlay().showOutlineWithText(util.select().position(station), 70)
			.colored(PonderPalette.GREEN)
			.text("With a speaker in hand, click the station blocks it should announce for")
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		// place it
		scene.world().showSection(util.select().position(first), Direction.SOUTH);
		scene.idle(10);
		scene.overlay().showBigLine(PonderPalette.GREEN, util.vector().centerOf(first),
			util.vector().centerOf(station), 70);
		scene.overlay().showText(70)
			.text("Then place it nearby, on any side of a block")
			.pointAt(util.vector().blockSurface(first, Direction.NORTH))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(80);

		// range
		scene.overlay().showControls(util.vector().blockSurface(first, Direction.NORTH), Pointing.DOWN, 40)
			.rightClick();
		scene.idle(7);
		scene.overlay().showText(80)
			.text("Clicking it opens its settings: how far it is heard, the platform, and the announcements")
			.pointAt(util.vector().blockSurface(first, Direction.NORTH))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(90);

		Vec3 center = util.vector().centerOf(first);
		AABB full = new AABB(center, center).inflate(2.5, 0.05, 2.5).move(0, -0.45, 0);
		AABB edge = new AABB(center, center).inflate(4.5, 0.05, 4.5).move(0, -0.45, 0);
		scene.overlay().chaseBoundingBoxOutline(PonderPalette.GREEN, "full", full, 90);
		scene.overlay().chaseBoundingBoxOutline(PonderPalette.BLUE, "edge", edge, 90);
		scene.overlay().showText(80)
			.text("Announcements are heard at full volume close to it and fade out towards the edge of its range")
			.independent(20);
		scene.idle(100);

		// a group
		scene.world().showSection(util.select().position(second), Direction.SOUTH);
		scene.idle(10);
		scene.overlay().showBigLine(PonderPalette.GREEN, util.vector().centerOf(second),
			util.vector().centerOf(station), 80);
		scene.overlay().showText(90)
			.text("Speakers linked to the same stations share their announcements: more of them widen the area where they are heard, each player hears them once")
			.pointAt(util.vector().blockSurface(second, Direction.NORTH))
			.placeNearTarget()
			.attachKeyFrame();
		scene.idle(100);

		// playing
		for (int i = 0; i < 3; i++) {
			scene.effects().emitParticles(util.vector().blockSurface(first, Direction.NORTH),
				scene.effects().simpleParticleEmitter(ParticleTypes.NOTE, new Vec3(0, 0.1, 0)), 1, 1);
			scene.effects().emitParticles(util.vector().blockSurface(second, Direction.NORTH),
				scene.effects().simpleParticleEmitter(ParticleTypes.NOTE, new Vec3(0, 0.1, 0)), 1, 1);
			scene.idle(10);
		}
		scene.overlay().showText(90)
			.text("They announce trains approaching, departing, passing through or running late, or play every few seconds")
			.independent(20)
			.attachKeyFrame();
		scene.idle(100);

		scene.overlay().showText(90)
			.text("The recordings are .ogg, .wav or .mp3 files in the server's config/railways_unlimited/sounds folder; players download them when they join")
			.independent(20);
		scene.idle(100);
		scene.markAsFinished();
	}
}
