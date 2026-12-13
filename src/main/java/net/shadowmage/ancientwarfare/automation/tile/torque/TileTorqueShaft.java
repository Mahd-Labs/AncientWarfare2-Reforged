package net.shadowmage.ancientwarfare.automation.tile.torque;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntityType;

import net.minecraft.core.Direction;
import net.shadowmage.ancientwarfare.automation.config.AWAutomationStatics;
import net.shadowmage.ancientwarfare.core.interfaces.ITorque.ITorqueTile;
import net.shadowmage.ancientwarfare.core.interfaces.ITorque.TorqueCell;
import net.shadowmage.ancientwarfare.core.util.BlockTools;
import net.shadowmage.ancientwarfare.core.util.Trig;

import javax.annotation.Nullable;

public abstract class TileTorqueShaft extends TileTorqueSingleCell {

	private TileTorqueShaft prev, next;

	private boolean prevNeighborInvalid = true;
	private boolean nextNeighborInvalid = true;

	public TileTorqueShaft(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
		double max = getMaxTransfer();
		torqueCell = new TorqueCell(max, max, max, getEfficiency());
	}

	protected abstract double getEfficiency();

	protected abstract double getMaxTransfer();

	@Override
	protected void serverNetworkSynch() {
		if (prev() == null) {
			TileTorqueShaft last = this;
			TileTorqueShaft n = next();
			double totalPower = torqueCell.getEnergy();
			double num = 1;
			while (n != null) {
				totalPower += n.torqueCell.getEnergy();
				last = n;
				num++;
				n = n.next;
			}
			double avg = totalPower / num;
			double perc = avg / torqueCell.getMaxEnergy();
			double torqueOut = last.torqueOut;

			int percent = (int) (perc * 100.d);
			int percent2 = (int) ((torqueOut / last.torqueCell.getMaxOutput()) * 100.d);
			//    AWLog.logDebug("shaft net synch, p1, p2: "+percent+" :: "+percent2 + " avg: "+avg+" avgper: "+perc+" lo: "+last.torqueOut);
			percent = Math.max(percent, percent2);
			if (percent != clientDestEnergyState) {
				clientDestEnergyState = percent;
				sendSideRotation(getPrimaryFacing(), percent);
			}
		}
	}

	@Override
	protected void updateRotation() {
		if (prev() == null) {
			if (clientEnergyState > 0) {
				lastRotationDiff = -(AWAutomationStatics.low_rpt * clientEnergyState * 0.01d) * Trig.TORADIANS;
				rotation += lastRotationDiff;
				rotation %= Trig.PI * 2;
			}
			TileTorqueShaft n = next;
			while (n != null) {
				n.rotation = rotation;
				n.lastRotationDiff = lastRotationDiff;
				n = n.next;
			}
		}
	}

	protected void onNeighborCacheInvalidated() {
		invalidateNeighborCache();
		invalidateLocalCache();
	}

	private void invalidateLocalCache() {
		prevNeighborInvalid = true;
		nextNeighborInvalid = true;
		prev = next = null;
	}

	private void invalidateNeighborCache() {
		if (next != null) {
			next.invalidateLocalCache();
		}
		if (prev != null) {
			prev.invalidateLocalCache();
		}
	}

	@Nullable
	public TileTorqueShaft prev() {
		if (prevNeighborInvalid) {
			prevNeighborInvalid = false;
			ITorqueTile input = getTorqueCache()[orientation.getOpposite().ordinal()];
			if (input instanceof TileTorqueShaft && input.getClass() == this.getClass() && input.canOutputTorque(orientation)) {
				if (prev == null) {
					BlockTools.notifyBlockUpdate(this);
				}
				prev = (TileTorqueShaft) input;
				prev.next = this;
			}
		}
		return prev;
	}

	/*
	 * The joined look for the block model: true when a shaft of the same kind sits behind this one and feeds it.
	 * The model asks while a chunk section is meshed, which can run on a worker thread (Sodium, issue 9). So this only
	 * reads, through the getter the model was given, and never touches the link cache or sends a block update the
	 * way prev() does. A neighbour shaft placed or removed re-meshes this section anyway (the block change marks the
	 * sections around it dirty), so the look follows without a notify from here.
	 */
	public boolean hasPreviousShaftIn(BlockGetter access) {
		if (!canInputTorque(orientation.getOpposite())) {
			return false;
		}
		BlockEntity behind = access.getBlockEntity(worldPosition.relative(orientation.getOpposite()));
		return behind instanceof TileTorqueShaft shaft && shaft.getClass() == this.getClass() && shaft.canOutputTorque(orientation);
	}

	@Nullable
	public TileTorqueShaft next() {
		if (nextNeighborInvalid) {
			nextNeighborInvalid = false;
			ITorqueTile output = getTorqueCache()[orientation.ordinal()];
			if (output instanceof TileTorqueShaft && output.getClass() == this.getClass() && output.canInputTorque(orientation.getOpposite())) {
				next = (TileTorqueShaft) output;
				next.prev = this;
			}
		}
		return next;
	}

	@Override
	public float getClientOutputRotation(Direction from, float delta) {
		return getRenderRotation(rotation, lastRotationDiff, delta);
	}

}
