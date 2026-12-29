package net.shadowmage.ancientwarfare.structure.template.build;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;

public class StructureBuilderWorldGen extends StructureBuilder {

	public StructureBuilderWorldGen(Level world, StructureTemplate template, Direction face, BlockPos pos) {
		super(world, template, face, pos);
	}

	@Override
	public void instantConstruction() {
		template.getValidationSettings().preGenerationWorldGen(world, buildOrigin, getBuildFace(), template, bb);
		super.instantConstruction();
		template.getValidationSettings().postGeneration(world, buildOrigin, bb, template);
	}

	//budgeted placement (StructureBuilder.constructUntil): the same steps as instantConstruction above, resumable
	@Override
	protected ResumableSteps beforeConstructionSteps() {
		return template.getValidationSettings().preGenerationSteps(world, buildOrigin, getBuildFace(), template, bb);
	}

	@Override
	protected ResumableSteps afterConstructionSteps() {
		return template.getValidationSettings().postGenerationSteps(world, buildOrigin, bb, template);
	}

	//budgeted placement: the chunk ticket of the build also covers the trees the validator clears around the structure,
	//the blend border (at most 8) and the slope cut (at most 5 rings at the default overhead limit, see StructureValidatorGround)
	//A block changed at the outermost place tells its neighbours, and those may look further: the terrain plan reads one
	//block outside, a redstone signal (other mods ask for one on every change) two or three. A chunk that is not there
	//would be generated on the server thread, so NEIGHBOUR_REACH more blocks are held
	public static final int NEIGHBOUR_REACH = 3;

	@Override
	public int getChunkMargin() {
		return Math.max(super.getChunkMargin(), 10) + NEIGHBOUR_REACH;
	}

}
