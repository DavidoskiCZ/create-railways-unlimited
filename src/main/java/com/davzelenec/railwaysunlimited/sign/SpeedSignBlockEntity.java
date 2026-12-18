package com.davzelenec.railwaysunlimited.sign;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.gantry.GantryMount;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.SharedTrackPoint;
import com.davzelenec.railwaysunlimited.signal.SignalAspect;
import com.davzelenec.railwaysunlimited.signal.SignalAspects;
import com.davzelenec.railwaysunlimited.signal.SignalAspect;
import com.davzelenec.railwaysunlimited.signal.SignalAspects;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.simibubi.create.Create;
import com.simibubi.create.api.contraption.transformable.TransformableBlockEntity;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A speed sign: linked to a point on the track like Create's signals, holding the rules it shows and tells trains. */
public class SpeedSignBlockEntity extends SmartBlockEntity implements TransformableBlockEntity, GantryMount.Holder, StackSize.Holder {
	public TrackTargetingBehaviour<SpeedSignPoint> edgePoint;
	private SignRules rules = SignRules.DEFAULT;
	/** Which way the boards of a sign on a post face (degrees, like an entity's yaw); NaN: by its facing. */
	private float yaw = Float.NaN;
	/** Another sign shares the spot on the track for the other way: the track shows a two-way mark. */
	private boolean shared;
	/** A Create signal is at the same point: it draws the arrow in the track (one or both ways), not the sign. */
	private boolean atSignal;
	/** Lit: a box of light dots showing what the sign says to the train coming, instead of boards. */
	private boolean lit;
	/** The colour of the light dots. */
	private DyeColor color = DEFAULT_COLOR;
	/** Light signal heads mounted on the sign: at most one above its boards and one below. */
	private final List<SignalHeads.Mounted> heads = new ArrayList<>();
	/** What the heads above and below show, worked out on the server and sent to the players. */
	private SignalAspect aspectAbove = SignalAspect.DARK, aspectBelow = SignalAspect.DARK;
	/** Where it hangs on the side of a signal gantry, or null. */
	@Nullable
	private GantryMount gantryMount;
	private StackSize size = StackSize.NORMAL;
	/** What a lit sign shows now, from the server. */
	private LitSpeedSigns.Shown shown = LitSpeedSigns.Shown.OFF;

	public static final DyeColor DEFAULT_COLOR = DyeColor.YELLOW;
	/** How often a lit sign looks for trains, in ticks. */
	private static final int LIT_UPDATE = 5;

	public SpeedSignBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public SpeedSignBlockEntity(BlockPos pos, BlockState state) {
		this(RUBlocks.SPEED_SIGN_BLOCK_ENTITY.get(), pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
		behaviours.add(edgePoint = new TrackTargetingBehaviour<>(this, SpeedSignPoint.TYPE));
	}

	/** The side of its spot on the track this sign is: the way its track link points. */
	private boolean front() {
		return edgePoint.getTargetDirection() == Direction.AxisDirection.POSITIVE;
	}

	public boolean isAtSignal() {
		return atSignal;
	}

	public boolean isShared() {
		return shared;
	}

	@Nullable
	@Override
	public StackSize size() {
		return size;
	}

	@Override
	public void setSize(StackSize size) {
		this.size = size;
		notifyUpdate();
	}

	@Override
	public GantryMount gantryMount() {
		return gantryMount;
	}

	@Override
	public void setGantryMount(@Nullable GantryMount mount) {
		// hung on a gantry it is large unless picked otherwise
		if (gantryMount == null && mount != null)
			size = com.davzelenec.railwaysunlimited.sign.StackSize.LARGE;
		gantryMount = mount;
		setChanged();
		notifyUpdate();
		BlockState state = getBlockState();
		if (level != null && !level.isClientSide && state.hasProperty(SpeedSignBlock.GANTRY)
			&& state.getValue(SpeedSignBlock.GANTRY) != (mount != null))
			level.setBlock(worldPosition, state.setValue(SpeedSignBlock.GANTRY, mount != null), Block.UPDATE_ALL);
	}

	/** How tall the boards (or the lit box) are, in pixels, as they are drawn. */
	public float boardsPixels() {
		if (lit)
			return 7;
		float y = 0;
		for (SignRules.Rule rule : rules.rules()) {
			y += 10;
			if (rule.condition() != SignRules.Condition.ALWAYS)
				y += 7.5f;
			y += 1;
		}
		return Math.max(10, y - 1);
	}

	public SignRules getRules() {
		return rules;
	}

	/** New rules from the editor: shown at once and passed on to the track graph, where trains read them. */
	public void setRules(SignRules rules) {
		this.rules = rules;
		SpeedSignPoint point = edgePoint.getEdgePoint();
		if (point != null && level != null && !level.isClientSide) {
			point.setRules(front(), rules);
			Create.RAILWAYS.markTracksDirty();
		}
		notifyUpdate();
	}

	/** Takes the rules, light and colour of another sign (saved the way {@link #write} saves them). */
	public void copyLooks(CompoundTag tag) {
		setRules(SignRules.read(tag.getCompound("SignRules")));
		setLit(tag.getBoolean("Lit"));
		DyeColor color = DyeColor.byName(tag.getString("Color"), null);
		if (color != null)
			setColor(color);
	}

	public boolean isLit() {
		return lit;
	}

	public void setLit(boolean lit) {
		if (this.lit == lit)
			return;
		this.lit = lit;
		shown = LitSpeedSigns.Shown.OFF;
		notifyUpdate();
	}

	public DyeColor getColor() {
		return color;
	}

	public void setColor(DyeColor color) {
		this.color = color;
		notifyUpdate();
	}

	/** What the mounted head above (or below) the boards shows. */
	public SignalAspect headAspect(boolean above) {
		return above ? aspectAbove : aspectBelow;
	}

	/** Shows aspects on the mounted heads without signals behind them (Ponder scenes). */
	public void showAspects(SignalAspect above, SignalAspect below) {
		aspectAbove = above;
		aspectBelow = below;
	}

	public List<SignalHeads.Mounted> getHeads() {
		return heads;
	}

	/** Mounts a light signal head. @return false when there is one at that place already */
	public boolean mount(SignalHeads.Mounted head) {
		if (heads.stream().anyMatch(other -> other.above() == head.above()))
			return false;
		heads.add(head);
		notifyUpdate();
		return true;
	}

	/** Takes all mounted heads off. @return how many there were */
	public int unmountAll() {
		int count = heads.size();
		heads.clear();
		if (count > 0)
			notifyUpdate();
		return count;
	}

	public LitSpeedSigns.Shown getShown() {
		return shown;
	}

	/** The yaw the boards face: across the track towards the trains it is for, or by the block's facing. */
	public float boardYaw() {
		BlockState state = getBlockState();
		if (!Float.isNaN(yaw) && state.getBlock() instanceof SpeedSignBlock && !state.getValue(SpeedSignBlock.WALL))
			return yaw;
		return state.hasProperty(SpeedSignBlock.FACING) ? state.getValue(SpeedSignBlock.FACING).toYRot() : 0;
	}

	public void setYaw(float yaw) {
		this.yaw = Mth.wrapDegrees(yaw);
		notifyUpdate();
	}

	/**
	 * The yaw facing the trains the sign is for, at the exact angle of the track at its point (also on curves), or
	 * null when the track is not there.
	 */
	@Nullable
	public Float trackYaw() {
		return level == null ? null : LightSignalBlock.trackYaw(level, edgePoint);
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null || level.isClientSide)
			return;
		// the graph's copy can come from an older save or a moved sign: the block's rules are the ones shown
		SpeedSignPoint point = edgePoint.getEdgePoint();
		boolean nowShared = point != null && point.bothSides();
		if (nowShared != shared) {
			shared = nowShared;
			notifyUpdate();
		}
		if (level.getGameTime() % 20 == Math.floorMod(worldPosition.hashCode(), 20)) {
			boolean nowAtSignal = point != null && SharedTrackPoint.signalAt(point);
			if (nowAtSignal != atSignal) {
				atSignal = nowAtSignal;
				notifyUpdate();
			}
		}
		// a spot saved before signs could share it does not know this sign yet
		if (point != null && !point.holds(worldPosition, front())) {
			point.blockEntityAdded(this, front());
			Create.RAILWAYS.markTracksDirty();
		}
		if (point != null && !point.getRules(front()).equals(rules)) {
			point.setRules(front(), rules);
			Create.RAILWAYS.markTracksDirty();
		}
		if (!heads.isEmpty() && level instanceof net.minecraft.server.level.ServerLevel
			&& (level.getGameTime() + worldPosition.hashCode()) % SignalHeads.UPDATE == 0) {
			SignalAspect above = SignalAspect.DARK, below = SignalAspect.DARK;
			for (SignalHeads.Mounted head : heads)
				if (head.above())
					above = SignalAspects.of(level, head.signal());
				else
					below = SignalAspects.of(level, head.signal());
			if (above != aspectAbove || below != aspectBelow) {
				aspectAbove = above;
				aspectBelow = below;
				sendData();
			}
		}
		if (lit && level.getServer() != null && level.getGameTime() % LIT_UPDATE == 0) {
			LitSpeedSigns.Shown now = point == null ? LitSpeedSigns.Shown.OFF
				: LitSpeedSigns.shown(level.getServer().getTickCount(), point.getId(), front());
			if (!now.equals(shown)) {
				shown = now;
				sendData();
			}
		}
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.put("SignRules", rules.write());
		GantryMount.write(tag, gantryMount, worldPosition);
		StackSize.write(tag, size);
		if (!Float.isNaN(yaw))
			tag.putFloat("Yaw", yaw);
		if (lit)
			tag.putBoolean("Lit", true);
		if (!heads.isEmpty()) {
			ListTag list = new ListTag();
			for (SignalHeads.Mounted head : heads)
				list.add(head.write(worldPosition));
			tag.put("SignalHeads", list);
		}
		if (color != DEFAULT_COLOR)
			tag.putString("Color", color.getSerializedName());
		if (clientPacket) {
			tag.putBoolean("Shared", shared);
			tag.putBoolean("AtSignal", atSignal);
			tag.putInt("Shown", shown.value());
			tag.putBoolean("Blinking", shown.blinking());
			tag.putInt("AspectAbove", aspectAbove.ordinal());
			tag.putInt("AspectBelow", aspectBelow.ordinal());
		}
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		rules = tag.contains("SignRules", Tag.TAG_COMPOUND) ? SignRules.read(tag.getCompound("SignRules"))
			: SignRules.DEFAULT;
		yaw = tag.contains("Yaw", Tag.TAG_FLOAT) ? Mth.wrapDegrees(tag.getFloat("Yaw")) : Float.NaN;
		lit = tag.getBoolean("Lit");
		gantryMount = GantryMount.load(tag, worldPosition);
		size = StackSize.read(tag);
		heads.clear();
		ListTag list = tag.getList("SignalHeads", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			SignalHeads.Mounted head = SignalHeads.Mounted.read(list.getCompound(i), worldPosition);
			if (head != null && heads.stream().noneMatch(other -> other.above() == head.above()))
				heads.add(head);
		}
		color = DyeColor.byName(tag.getString("Color"), DEFAULT_COLOR);
		if (clientPacket) {
			shared = tag.getBoolean("Shared");
			atSignal = tag.getBoolean("AtSignal");
			shown = new LitSpeedSigns.Shown(tag.getInt("Shown"), tag.getBoolean("Blinking"));
			aspectAbove = SignalAspect.byId(tag.getInt("AspectAbove"));
			aspectBelow = SignalAspect.byId(tag.getInt("AspectBelow"));
		}
	}

	@Override
	protected AABB createRenderBoundingBox() {
		// the boards of a tall sign stand up to its full height, and many rules hang below the top
		return new AABB(Vec3.atLowerCornerOf(worldPosition), Vec3.atLowerCornerOf(edgePoint.getGlobalPosition()))
			.minmax(new AABB(worldPosition).expandTowards(0, SpeedSignBlock.MAX_HEIGHT, 0)).inflate(2);
	}

	@Override
	public void transform(BlockEntity be, StructureTransform transform) {
		edgePoint.transform(be, transform);
	}
}
