package net.shadowmage.ancientwarfare.structure.town;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.gamedata.TownEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.worldgen.Territory;
import net.shadowmage.ancientwarfare.structure.worldgen.TerritoryManager;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenDetailedLogHelper;
import net.shadowmage.ancientwarfare.structure.worldgen.WorldGenTickHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

/*
 * Port notes: 1.12 IWorldGenerator; generate() is called by WorldGenTickHandler for every newly generated chunk.
 */
public class WorldTownGenerator {

	public static final WorldTownGenerator INSTANCE = new WorldTownGenerator();

	private WorldTownGenerator() {
	}

	@SuppressWarnings("squid:S2184") //coordinates are capped by int so they are not going to overflow max int before converted to double
	public void generate(Random random, int chunkX, int chunkZ, Level world) {
		BlockPos cc = world.getSharedSpawnPos();
		double distSq = cc.distToCenterSqr(chunkX * 16, cc.getY(), chunkZ * 16);
		if (AWStructureStatics.withinProtectionRange(distSq)) {
			return;
		}
		if (random.nextFloat() < AWStructureStatics.townGenerationChance) {
			WorldGenTickHandler.INSTANCE.addChunkForTownGeneration(world, chunkX, chunkZ);
		}
	}

	public void attemptGeneration(Level world, int blockX, int blockZ) {
		List<TownTemplate> templates = TownTemplateManager.INSTANCE.getTemplatesValidAtPosition(world, blockX, blockZ);
		if (templates.isEmpty()) {
			return;
		}
		WorldGenDetailedLogHelper.log("Town attempt at x {} z {}: {} town templates are valid for the biome", () -> blockX, () -> blockZ, templates::size);

		TownPlacementValidator.findGenerationPosition(world, blockX, blockZ).ifPresent(area -> {
			WorldGenDetailedLogHelper.log("Town attempt at x {} z {}: found {}", () -> blockX, () -> blockZ, area::toString);
			selectTerritoryTemplate(world, blockX, blockZ, templates, area);
		});
	}

	private void selectTerritoryTemplate(Level world, int blockX, int blockZ, List<TownTemplate> templates, TownBoundingArea area) {
		TerritoryManager.getTerritory(blockX >> 4, blockZ >> 4, world).ifPresent(territory ->
				selectTemplateAndShrinkToMax(world, templates, area, territory));
	}

	private void selectTemplateAndShrinkToMax(Level world, List<TownTemplate> templates, TownBoundingArea area, Territory territory) {
		pickKeepingCapitalGap(world, area, templates, candidates -> TownTemplateManager.INSTANCE.selectTemplateFittingArea(world, area, candidates, territory)).ifPresent(
				template -> {
					generate(world, area, template);
					territory.addClusterValue(template.getClusterValue());
				}
		);
	}

	/*
	 * picks the town template (pick: the territory and size selection) and shrinks the area to its max size; the final
	 * area centre must keep the faction gap of the picked template's faction to every reserved square
	 * (TownMap.keepsCapitalGap). A pick that does not is taken out of the candidates and the selection runs again on the
	 * rest; empty when none is left. The area keeps its size when nothing is picked.
	 */
	public static Optional<TownTemplate> pickKeepingCapitalGap(Level world, TownBoundingArea area, List<TownTemplate> templates, Function<List<TownTemplate>, Optional<TownTemplate>> pick) {
		TownMap towns = AWGameData.INSTANCE.getPerWorldData(world, TownMap.class);
		List<TownTemplate> candidates = new ArrayList<>(templates);
		int maxX = area.chunkMaxX;
		int maxZ = area.chunkMaxZ;
		while (!candidates.isEmpty()) {
			Optional<TownTemplate> picked = pick.apply(candidates);
			if (picked.isEmpty()) {
				return Optional.empty();
			}
			TownTemplate template = picked.get();
			if (area.getChunkWidth() - 1 > template.getMaxSize())//shrink width down to town max size
			{
				area.chunkMaxX = area.chunkMinX + template.getMaxSize();
			}
			if (area.getChunkLength() - 1 > template.getMaxSize())//shrink length down to town max size
			{
				area.chunkMaxZ = area.chunkMinZ + template.getMaxSize();
			}
			if (towns.keepsCapitalGap(area.getCenterX(), area.getCenterZ(), template.getTerritoryName())) {
				return picked;
			}
			WorldGenDetailedLogHelper.log("Town attempt at x {} z {}: {} ({}) is too close to a reserved capital square, picking again", area::getCenterX, area::getCenterZ,
					template::getTownTypeName, template::getTerritoryName);
			area.chunkMaxX = maxX;
			area.chunkMaxZ = maxZ;
			candidates.remove(template);
		}
		return Optional.empty();
	}

	/*
	 * /awtown generate: the operator's town through the same steps as a world generation town after its template was
	 * selected (structure and town entries, queued generation, the territory's cluster value); onBuilt runs on the server
	 * thread when the town's last generation step (lamps, villagers, capital hall) has run
	 */
	public void generateCommanded(Level world, TownBoundingArea area, TownTemplate template, java.util.function.Consumer<TownGenerator> onBuilt) {
		generate(world, area, template, onBuilt);
		TerritoryManager.getTerritory(area.getCenterX() >> 4, area.getCenterZ() >> 4, world).ifPresent(t -> t.addClusterValue(template.getClusterValue()));
	}

	public void generate(Level world, TownBoundingArea area, TownTemplate template) {
		generate(world, area, template, null);
	}

	private void generate(Level world, TownBoundingArea area, TownTemplate template, @javax.annotation.Nullable java.util.function.Consumer<TownGenerator> onBuilt) {
		/*
		 * add the town to the generated structure map, as a -really- large structure entry
		 */
		//TODO figure out how to remove this from here - probably only used for cluster value and for that we need to add something to territory anyway
		StructureMap map = AWGameData.INSTANCE.getPerWorldData(world, StructureMap.class);
		StructureBB bb = new StructureBB(new BlockPos(area.getBlockMinX(), area.getMinY(), area.getBlockMinZ()), new BlockPos(area.getBlockMaxX(), area.getMaxY(), area.getBlockMaxZ()));
		StructureEntry entry = new StructureEntry(bb, template.getTownTypeName(), template.getClusterValue(), area.getCenterX() >> 4, area.getCenterZ() >> 4);
		map.setGeneratedAt(world, area.getCenterX(), area.getCenterZ(), entry, false);
		CapitalHallPlacer.townQueued(entry);

		/*
		 * add the town to generated town map, to eliminate towns generating too close to eachother
		 */
		AWGameData.INSTANCE.getPerWorldData(world, TownMap.class).setGenerated(new TownEntry(bb, template.shouldPreventNaturalHostileSpawns()));

		/*
		 * and finally initialize generation.  The townGenerator will do borders, walls, roads, and add any structures to the world-gen tick handler for generation.
		 */
		//Port notes: 1.12 generated right here; the town now waits until its chunks are loaded (WorldGenTickHandler.addTownForGeneration)
		WorldGenTickHandler.INSTANCE.addTownForGeneration(world, area.getChunkMinX(), area.getChunkMinZ(), area.getChunkMaxX(), area.getChunkMaxZ(),
				() -> {
					TownGenerator gen = new TownGenerator(world, area, template);
					if (onBuilt != null) {
						gen.onBuilt = () -> onBuilt.accept(gen);
					}
					gen.generate();
				});
	}

}
