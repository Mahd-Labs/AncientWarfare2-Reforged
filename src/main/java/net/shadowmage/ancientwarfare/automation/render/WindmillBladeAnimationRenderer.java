package net.shadowmage.ancientwarfare.automation.render;

import net.minecraft.world.phys.AABB;
import net.shadowmage.ancientwarfare.automation.render.property.AutomationProperties;
import net.shadowmage.ancientwarfare.automation.tile.torque.multiblock.TileWindmillBlade;
import net.shadowmage.ancientwarfare.core.render.property.CoreProperties;
import net.shadowmage.ancientwarfare.core.render.property.IExtendedBlockState;


public class WindmillBladeAnimationRenderer extends BaseAnimationRenderer<TileWindmillBlade> {

	public WindmillBladeAnimationRenderer() {
		super(WindmillBladeRenderer.INSTANCE);
	}

	@Override
	public AABB getRenderBoundingBox(TileWindmillBlade te) {
		return te.getRenderBoundingBox();
	}

	@Override
	protected IExtendedBlockState handleState(TileWindmillBlade blade, float partialTicks, IExtendedBlockState state) {
		state = state.withProperty(AutomationProperties.FORMED, blade.isFormed());
		state = state.withProperty(AutomationProperties.IS_CONTROL, blade.isControl());
		state = state.withProperty(AutomationProperties.HEIGHT, blade.getWindmillSize());
		state = state.withProperty(AutomationProperties.ROTATION, blade.getRotation(partialTicks));
		state = state.withProperty(CoreProperties.UNLISTED_HORIZONTAL_FACING, blade.getDirection());
		state = state.withProperty(AutomationProperties.DYNAMIC, true);

		return state;
	}
}
