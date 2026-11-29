package net.shadowmage.ancientwarfare.npc.compat.epicfight;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.EntityType;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.render.ModelNpc;
import net.shadowmage.ancientwarfare.npc.render.RenderNpcBase;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;
import yesman.epicfight.api.client.model.Meshes;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.client.mesh.HumanoidMesh;
import yesman.epicfight.client.renderer.patched.entity.PHumanoidRenderer;

/*
 * Client half of the optional Epic Fight compat (only loaded with Epic Fight, from AncientWarfareNPCClient). The
 * patched renderer draws the NPC's own skin (Epic Fight takes the texture from our renderer) on the slim-arm mesh
 * when our renderer would use the slim model (NpcSkinSettings.renderFemaleModel), else on the wide-arm mesh, and
 * applies the faction NPC's own height and width (RenderNpcFaction.scale). Names, health and task icons are drawn by
 * RenderNpcBase.render after the vanilla render call that Epic Fight replaces, so they stay.
 */
public final class EpicFightCompatClient {
	private EpicFightCompatClient() {}

	public static void init() {
		EpicFightClientEventHooks.Registry.ADD_PATCHED_ENTITY.registerEvent(event -> {
			for (EntityType<?> type : EpicFightCompat.getPatchedTypes()) {
				event.addPatchedEntityRenderer(type, entityType -> new NpcPatchedRenderer(event.getContext(), entityType));
			}
		});
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	public static class NpcPatchedRenderer extends PHumanoidRenderer<NpcBase, EpicFightNpcPatch, ModelNpc<NpcBase>, RenderNpcBase<NpcBase>, HumanoidMesh> {
		public NpcPatchedRenderer(EntityRendererProvider.Context context, EntityType<?> entityType) {
			super(Meshes.BIPED, context, entityType);
		}

		@Override
		public AssetAccessor<HumanoidMesh> getMeshProvider(EpicFightNpcPatch patch) {
			NpcBase npc = patch.getOriginal();
			return npc.getSkinSettings().renderFemaleModel(npc) ? Meshes.ALEX : Meshes.BIPED;
		}

		@Override
		public void mulPoseStack(PoseStack poseStack, Armature armature, NpcBase npc, EpicFightNpcPatch patch, float partialTicks) {
			super.mulPoseStack(poseStack, armature, npc, patch, partialTicks);
			if (npc instanceof NpcFaction faction) {
				poseStack.scale(faction.getWidthModifier(), faction.getRenderSizeModifier(), faction.getWidthModifier());
			}
		}
	}
}
