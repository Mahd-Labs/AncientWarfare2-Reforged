package net.shadowmage.ancientwarfare.structure.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.world.level.Level;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.command.ISubCommand;
import net.shadowmage.ancientwarfare.core.command.RootCommand;
import net.shadowmage.ancientwarfare.core.command.SimpleSubCommand;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.item.ItemStructureScanner;
import net.shadowmage.ancientwarfare.structure.item.ItemStructureSettings;
import net.shadowmage.ancientwarfare.structure.network.PacketShowBoundingBoxes;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplate;
import net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBuilder;
import net.shadowmage.ancientwarfare.structure.template.load.TemplateLoader;
import net.shadowmage.ancientwarfare.structure.tile.ScannerTracker;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class CommandStructure extends RootCommand {
	//1.12 CommandBase.getListOfStringsMatchingLastWord
	private static List<String> matching(String[] args, String... options) {
		String last = args.length == 0 ? "" : args[args.length - 1];
		List<String> ret = new java.util.ArrayList<>();
		for (String option : options) {
			if (option.regionMatches(true, 0, last, 0, last.length())) {
				ret.add(option);
			}
		}
		return ret;
	}

	public CommandStructure() {
		registerSubCommand(new DeleteCommand());
		registerSubCommand(new BuildCommand());
		registerSubCommand(new SaveCommand());
		registerSubCommand(new SimpleSubCommand("reload",
				(server, sender, args) -> {
					net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager.INSTANCE.clearCachedTemplates();
					net.shadowmage.ancientwarfare.structure.worldgen.TerritoryManager.clearTerritoryCache();
					net.shadowmage.ancientwarfare.structure.template.WorldGenStructureManager.INSTANCE.loadBiomeList(); //reset biome to template cache
					//the players get one name list at the end instead of every template (StructureTemplateManager.beginReload)
					net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.beginReload();
					try {
						TemplateLoader.INSTANCE.reloadAll();
						net.shadowmage.ancientwarfare.structure.util.ContentBinder.bindAll();
					}
					finally {
						net.shadowmage.ancientwarfare.structure.template.StructureTemplateManager.endReload();
					}
					net.shadowmage.ancientwarfare.structure.template.load.TemplateLoader.INSTANCE.registerTownTerritoryBiomes(); //port: 1.12 did this while parsing the town templates
					net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport.INSTANCE.log();
					sender.sendSystemMessage(Component.translatable("command.aw.structure.reloaded"));
				}));
		registerSubCommand(new ReexportCommand());
		registerSubCommand(new MissingCommand());
		registerSubCommand(new SimpleSubCommand("scannerTp", (server, sender, args) -> {
			if (sender.getEntity() instanceof Player) {
				Tuple<net.minecraft.resources.ResourceKey<Level>, BlockPos> pos = ScannerTracker.getScannerPosByName(args[0]);
				ScannerTracker.teleportAboveScannerBlock((Player) sender.getEntity(), pos);
			}

		}) {
			@Override
	public int getMaxArgs() {
				return 1;
			}

			@Override
	public List<String> getTabCompletions(MinecraftServer server, CommandSourceStack sender, String[] args, BlockPos targetPos) {
				return matching(args, ScannerTracker.getTrackedScannerNames().toArray(new String[0]));
			}

			@Override
	public String getUsage(CommandSourceStack sender) {
				return getName() + " <scannerTemplateName>";
			}
		});
		registerSubCommand(new SimpleSubCommand("name", (server, sender, args) -> {
			Optional<StructureEntry> structure = StructureMap.get(sender.getLevel())
					.getStructureAt(sender.getLevel(), BlockPos.containing(sender.getPosition()));

			sender.sendSystemMessage(structure.map(structureEntry -> Component.translatable("command.aw.structure.name", structureEntry.getName()))
					.orElseGet(() -> Component.translatable("command.aw.structure.no_structure")));
		}));
		registerSubCommand(new SimpleSubCommand("showBoundingBoxes", (server, sender, args) -> {
			if (sender.getEntity() instanceof ServerPlayer) {
				ServerPlayer player = (ServerPlayer) sender.getEntity();
				NetworkHandler.sendToPlayer(player, new PacketShowBoundingBoxes(true));
			}
		}));
		registerSubCommand(new SimpleSubCommand("hideBoundingBoxes", (server, sender, args) -> {
			if (sender.getEntity() instanceof ServerPlayer) {
				ServerPlayer player = (ServerPlayer) sender.getEntity();
				NetworkHandler.sendToPlayer(player, new PacketShowBoundingBoxes(false));
			}
		}));
		registerSubCommand(new StatsCommand());
		if (Boolean.getBoolean("aw.debugWorldGen")) {
			registerSubCommand(new WorldGenAtCommand());
		}
	}

	/*
	 * test runs only (the JVM started with -Daw.debugWorldGen=true, never registered otherwise): runs the world
	 * generation path for one template at a chosen spot, so the same site can be built before and after a change.
	 * Prints the overlap check (neighbourWithinReach) and validatePlacement. A site world generation would not build
	 * (a neighbour within reach, or validatePlacement false) is REFUSED unless the sixth word is force. Otherwise it builds
	 * with StructureBuilderWorldGen (the validator's world-gen preparation, the structure, postGeneration) through the
	 * placement queue.
	 * The spawn y is used as given (world generation's getAdjustedSpawnY is not applied).
	 */
	private static class WorldGenAtCommand implements ISubCommand {
		@Override
		public String getName() {
			return "worldgenat";
		}

		@Override
		public void execute(MinecraftServer server, CommandSourceStack sender, String[] subArgs) throws CommandSyntaxException {
			if (subArgs.length < 4) {
				throw ISubCommand.wrongUsage(getUsage(sender));
			}
			Optional<StructureTemplate> template = StructureTemplateManager.getTemplate(subArgs[0]);
			if (template.isEmpty()) {
				sender.sendSystemMessage(Component.literal("No template " + subArgs[0]));
				return;
			}
			BlockPos pos = new BlockPos(Integer.parseInt(subArgs[1]), Integer.parseInt(subArgs[2]), Integer.parseInt(subArgs[3]));
			Direction face = subArgs.length > 4 && Direction.byName(subArgs[4]) != null ? Direction.byName(subArgs[4]) : Direction.SOUTH;
			net.minecraft.server.level.ServerLevel level = sender.getLevel();
			net.shadowmage.ancientwarfare.structure.template.build.StructureBB bb = new net.shadowmage.ancientwarfare.structure.template.build.StructureBB(pos, face, template.get().getSize(), template.get().getOffset());
			boolean neighbour = net.shadowmage.ancientwarfare.structure.worldgen.WorldStructureGenerator.neighbourWithinReach(level, pos, bb, template.get());
			boolean valid = template.get().getValidationSettings().validatePlacement(level, pos.getX(), pos.getY(), pos.getZ(), face, template.get(), bb);
			boolean force = subArgs.length > 5 && subArgs[5].equals("force");
			if (neighbour || !valid) {
				if (!force) {
					sender.sendSystemMessage(Component.literal("worldgenat " + subArgs[0] + " bb " + bb + ": neighbour within reach " + neighbour + ", validatePlacement " + valid
							+ ". REFUSED: world generation would not build here. Add force as the sixth word to build it anyway."));
					return;
				}
				sender.sendSystemMessage(Component.literal("worldgenat " + subArgs[0] + " bb " + bb + ": neighbour within reach " + neighbour + ", validatePlacement " + valid
						+ ". FORCED: world generation would not build here. Building."));
			} else {
				sender.sendSystemMessage(Component.literal("worldgenat " + subArgs[0] + " bb " + bb + ": neighbour within reach " + neighbour + ", validatePlacement " + valid + ". Building."));
			}
			net.shadowmage.ancientwarfare.structure.template.build.StructurePlacementQueue.INSTANCE.build(
					new net.shadowmage.ancientwarfare.structure.template.build.StructureBuilderWorldGen(level, template.get(), face, pos), null,
					() -> sender.sendSystemMessage(Component.literal("worldgenat " + subArgs[0] + " built at " + pos)));
		}

		@Override
		public int getMaxArgs() {
			return 6;
		}

		@Override
		public String getUsage(CommandSourceStack sender) {
			return getName() + " <templateName> <x> <y> <z> [north:east:south:west]";
		}
	}

	@Override
	public String getName() {
		return "awstructure";
	}

	@Override
	public String getUsage(CommandSourceStack var1) {
		return "command.aw.structure.usage";
	}

	private static class SaveCommand implements ISubCommand {
		@Override
	public String getName() {
			return "save";
		}

		@Override
	public void execute(MinecraftServer server, CommandSourceStack sender, String[] subArgs) {
			if (sender.getEntity() instanceof LivingEntity) {
				ItemStack stack = ((LivingEntity) sender.getEntity()).getMainHandItem();
				if (!stack.isEmpty()) {
					ItemStructureSettings settings = ItemStructureSettings.getSettingsFor(stack);
					if (settings.hasPos1() && settings.hasPos2() && settings.hasBuildKey() && (settings.hasName() || subArgs.length > 0)) {
						scanStructure(sender, subArgs, stack, settings);
					} else {
						sender.sendSystemMessage(Component.translatable("command.aw.structure.incomplete_data"));
					}
				}
			}
		}

		private void scanStructure(CommandSourceStack sender, String[] subArgs, ItemStack stack, ItemStructureSettings settings) {
			String name = settings.hasName() ? settings.name() : subArgs[0];
			ItemStructureScanner.setStructureName(stack, name);
			if (ItemStructureScanner.scanStructure(sender.getLevel(), stack)) {
				sender.sendSystemMessage(Component.translatable("command.aw.structure.exported", subArgs[0]));
			}
		}

		@Override
	public int getMaxArgs() {
			return 1;
		}

		@Override
	public String getUsage(CommandSourceStack sender) {
			return getName() + " [templateName]";
		}
	}

	private static class BuildCommand implements ISubCommand {
		@Override
	public String getName() {
			return "build";
		}

		@Override
	public void execute(MinecraftServer server, CommandSourceStack sender, String[] subArgs) throws CommandSyntaxException {
			if (subArgs.length < 4) {
				throw ISubCommand.wrongUsage(getUsage(sender));
			}

			int x = Integer.parseInt(subArgs[1]);
			int y = Integer.parseInt(subArgs[2]);
			int z = Integer.parseInt(subArgs[3]);
			Direction face = Direction.SOUTH;
			if (subArgs.length > 4) {
				Direction faceArg = Direction.byName(subArgs[4]);
				if (faceArg != null) {
					face = faceArg;
				}
			}
			Optional<StructureTemplate> template = StructureTemplateManager.getTemplate(subArgs[0]);
			if (template.isPresent()) {
				StructureBuilder builder = new StructureBuilder(sender.getLevel(), template.get(), face, new BlockPos(x, y, z));
				//budgeted_placement (improvement, not baseline): queued, the message comes when the structure is complete;
				//with the switch off instantConstruction and the message at once
				String name = subArgs[0];
				net.shadowmage.ancientwarfare.structure.template.build.StructurePlacementQueue.INSTANCE.build(builder, null,
						() -> sender.sendSystemMessage(Component.translatable("command.aw.structure.built", name, x, y, z)));
			} else {
				sender.sendSystemMessage(Component.translatable("command.aw.structure.not_found", subArgs[0]));
			}
		}

		@Override
	public int getMaxArgs() {
			return 5;
		}

		@Override
	public String getUsage(CommandSourceStack sender) {
			return getName() + " <templateName> <x> <y> <z> [north:east:south:west]";
		}

		@Override
	public List<String> getTabCompletions(MinecraftServer server, CommandSourceStack sender, String[] args, BlockPos targetPos) {
			return args.length > 4 ? matching(args, "north", "east", "south", "west") : Collections.emptyList();
		}
	}

	private static class DeleteCommand implements ISubCommand {
		@Override
	public String getName() {
			return "delete";
		}

		@Override
	public void execute(MinecraftServer server, CommandSourceStack sender, String[] subArgs) throws CommandSyntaxException {
			if (subArgs.length < 1) {
				throw ISubCommand.wrongUsage(getUsage(sender));
			}
			String name = subArgs[0];
			boolean flag = StructureTemplateManager.removeTemplate(name);
			if (flag)//check if var2.len>=3, pull string of end...if string==true, try delete template file for name
			{
				Component txt = Component.translatable("command.aw.structure.template_removed", name);
				sender.sendSystemMessage(txt);
				if (subArgs.length > 1) {
					boolean shouldDelete = subArgs[1].equalsIgnoreCase("true");
					if (shouldDelete) {
						if (deleteTemplateFile(name)) {
							txt = Component.translatable("command.aw.structure.file_deleted", name);
						} else {
							txt = Component.translatable("command.aw.structure.file_not_found", name);
						}
						sender.sendSystemMessage(txt);
					}
				}
			} else//send template not found message
			{
				sender.sendSystemMessage(Component.translatable("command.aw.structure.not_found", name));
			}
		}

		private boolean deleteTemplateFile(String name) {
			String path = TemplateLoader.INCLUDE_DIRECTORY + name + "." + AWStructureStatics.templateExtension;
			File file = new File(path);
			if (file.exists()) {
				try {
					Files.delete(file.toPath());
				}
				catch (IOException e) {
					AncientWarfareStructure.LOG.error("Unable to delete file ", e);
				}
				return true;
			}
			return false;
		}

		@Override
	public int getMaxArgs() {
			return 2;
		}

		@Override
	public String getUsage(CommandSourceStack sender) {
			return getName() + " <templateName> [true to remove the aws file]";
		}
	}

	private static class ReexportCommand implements ISubCommand {
		@Override
	public String getName() {
			return "scannersReexport";
		}

		@Override
	public void execute(MinecraftServer server, CommandSourceStack sender, String[] args) {
			if (sender.getEntity() instanceof Player) {
				boolean reloadMainSettings = false;
				if (args.length == 1) {
					reloadMainSettings = Boolean.parseBoolean(args[0]);
				}
				ScannerTracker.reexportAll((Player) sender.getEntity(), reloadMainSettings);
			}
		}

		@Override
	public int getMaxArgs() {
			return 1;
		}

		@Override
	public String getUsage(CommandSourceStack sender) {
			return getName() + " [true to reload main settings]";
		}
	}

	/*
	 * /awstructure missing [biomes] [id]: the biome names of templates that do not exist in this game, what each was
	 * substituted by or why it was skipped, and the templates that name it (the "biomes" word leaves room for blocks
	 * and items later)
	 */
	private static class MissingCommand implements ISubCommand {
		private static final String[] KINDS = {"biomes", "blocks", "items", "entities", "templates"};

		@Override
		public String getName() {
			return "missing";
		}

		private static void say(CommandSourceStack sender, String text) {
			sender.sendSystemMessage(Component.literal(text));
		}

		@Nullable
		private static net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind contentKind(String word) {
			for (net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind kind : net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.values()) {
				if (kind.section.equalsIgnoreCase(word)) {
					return kind;
				}
			}
			return null;
		}

		@Override
		public void execute(MinecraftServer server, CommandSourceStack sender, String[] args) {
			net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport biomes = net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport.INSTANCE;
			net.shadowmage.ancientwarfare.structure.util.ContentReport content = net.shadowmage.ancientwarfare.structure.util.ContentReport.INSTANCE;
			String kindWord = args.length > 0 && java.util.Arrays.stream(KINDS).anyMatch(k -> k.equalsIgnoreCase(args[0])) ? args[0].toLowerCase(java.util.Locale.ROOT) : null;
			int first = kindWord == null ? 0 : 1;
			if ("templates".equals(kindWord)) {
				showTemplates(sender, args.length > 1 ? args[1] : null);
				return;
			}
			if (args.length > first) {
				showOne(sender, kindWord, args[first], biomes, content);
				return;
			}
			if (kindWord == null) {
				say(sender, biomes.entries().size() + " biome names, " + content.count(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.BLOCK) + " blocks, "
						+ content.count(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.ITEM) + " items and " + content.count(net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.ENTITY)
						+ " entities do not exist in this game"
						+ (net.shadowmage.ancientwarfare.structure.util.ModsTemplates.statuses().isEmpty() ? "" : "; " + net.shadowmage.ancientwarfare.structure.util.ModsTemplates.admittedCount() + " of " + net.shadowmage.ancientwarfare.structure.util.ModsTemplates.statuses().size() + " templates of absent mods admitted")
						+ ". Lists: /awstructure missing biomes|blocks|items|entities|templates.");
				return;
			}
			net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind kind = contentKind(kindWord);
			if (kind == null) {
				if (biomes.entries().isEmpty()) {
					say(sender, "Every biome name in the structure templates exists in this game.");
					return;
				}
				say(sender, biomes.entries().size() + " biome names do not exist in this game: " + biomes.substituted() + " substituted, " + biomes.skipped() + " skipped.");
				biomes.entries().forEach((name, entry) -> say(sender, name + ": " + net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport.describe(entry.result()) + " (" + entry.templates().size() + " templates)"));
				return;
			}
			java.util.Map<String, net.shadowmage.ancientwarfare.structure.util.ContentReport.Entry> entries = content.entries(kind);
			if (entries.isEmpty()) {
				say(sender, "Every " + kind.section + " id in the structure templates exists in this game.");
				return;
			}
			long substituted = entries.values().stream().filter(e -> e.result().source() != net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.SKIPPED && e.result().source() != net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.EXACT).count();
			say(sender, entries.size() + " " + kind.section + " ids do not exist in this game: " + substituted + " substituted, " + (entries.size() - substituted) + " skipped.");
			entries.forEach((id, entry) -> say(sender, id + ": " + net.shadowmage.ancientwarfare.structure.util.ContentReport.describe(entry) + " (" + entry.templates().size() + " templates)"));
		}

		/*
		 * P5: the templates whose mods= line names an absent mod, admitted or why each stayed out
		 */
		private static void showTemplates(CommandSourceStack sender, @Nullable String name) {
			java.util.Map<String, net.shadowmage.ancientwarfare.structure.util.ModsTemplates.Status> all = net.shadowmage.ancientwarfare.structure.util.ModsTemplates.statuses();
			if (name != null) {
				net.shadowmage.ancientwarfare.structure.util.ModsTemplates.Status status = all.get(name);
				say(sender, status == null ? name + " is not a template of an absent mod." : describeTemplate(name, status));
				return;
			}
			if (all.isEmpty()) {
				say(sender, "No template names a mod that is absent.");
				return;
			}
			long admitted = all.values().stream().filter(net.shadowmage.ancientwarfare.structure.util.ModsTemplates.Status::admitted).count();
			say(sender, all.size() + " templates name a mod that is absent: " + admitted + " admitted (every id at tier 1 or 2), " + (all.size() - admitted) + " kept out.");
			all.forEach((n, status) -> say(sender, describeTemplate(n, status)));
		}

		private static String describeTemplate(String name, net.shadowmage.ancientwarfare.structure.util.ModsTemplates.Status status) {
			return name + " (mods " + String.join(",", status.absentMods()) + "): " + (status.admitted() ? "admitted, " : "kept out, ") + status.why();
		}

		private static void showOne(CommandSourceStack sender, @Nullable String kindWord, String id, net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport biomes, net.shadowmage.ancientwarfare.structure.util.ContentReport content) {
			boolean found = false;
			if (kindWord == null || kindWord.equals("biomes")) {
				net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport.Entry entry = biomes.get(id);
				if (entry != null) {
					say(sender, "biome " + id + ": " + net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport.describe(entry.result()));
					say(sender, entry.templates().size() + " templates: " + String.join(", ", entry.templates()));
					found = true;
				}
			}
			for (net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind kind : net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind.values()) {
				if (kindWord != null && !kindWord.equals(kind.section)) {
					continue;
				}
				net.shadowmage.ancientwarfare.structure.util.ContentReport.Entry entry = content.get(kind, id);
				if (entry != null) {
					say(sender, kind.section + " " + id + ": " + net.shadowmage.ancientwarfare.structure.util.ContentReport.describe(entry));
					say(sender, entry.templates().size() + " templates: " + String.join(", ", entry.templates()));
					found = true;
				}
			}
			if (!found) {
				if (kindWord == null || kindWord.equals("biomes")) {
					say(sender, "\"" + id + "\" is not missing from any template. As a biome name it gives: " + String.join(", ", net.shadowmage.ancientwarfare.structure.util.LegacyBiomes.translate(id)));
				} else {
					net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind kind = contentKind(kindWord);
					net.shadowmage.ancientwarfare.structure.util.ContentResolver.Result result = net.shadowmage.ancientwarfare.structure.util.ContentResolver.resolve(kind, id);
					say(sender, "\"" + id + "\" is not missing from any template. As " + kind.section + " it would give: "
							+ (result.source() == net.shadowmage.ancientwarfare.structure.util.ContentResolver.Source.SKIPPED ? "nothing, " + result.reason() : result.id() + " (" + result.source().name().toLowerCase(java.util.Locale.ROOT) + ")"));
				}
			}
		}

		@Override
		public int getMaxArgs() {
			return 2;
		}

		@Override
		public List<String> getTabCompletions(MinecraftServer server, CommandSourceStack sender, String[] args, BlockPos targetPos) {
			if (args.length <= 1) {
				return matching(args, KINDS);
			}
			net.shadowmage.ancientwarfare.structure.registry.ContentMap.Kind kind = contentKind(args[0]);
			java.util.Set<String> names = kind == null ? net.shadowmage.ancientwarfare.structure.util.MissingBiomeReport.INSTANCE.entries().keySet() : net.shadowmage.ancientwarfare.structure.util.ContentReport.INSTANCE.entries(kind).keySet();
			return matching(args, names.toArray(new String[0]));
		}

		@Override
		public String getUsage(CommandSourceStack sender) {
			return getName() + " [biomes|blocks|items|entities] [id]";
		}
	}

	@Override
	public int getRequiredPermissionLevel() {
		return 2;
	}
}
