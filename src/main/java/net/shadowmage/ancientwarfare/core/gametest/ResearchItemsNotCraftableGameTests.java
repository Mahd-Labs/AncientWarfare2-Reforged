package net.shadowmage.ancientwarfare.core.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.crafting.AWCraftingManager;
import net.shadowmage.ancientwarfare.core.crafting.ResearchRecipeBase;
import net.shadowmage.ancientwarfare.core.init.AWCoreBlocks;
import net.shadowmage.ancientwarfare.core.init.AWCoreItems;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.shadowmage.ancientwarfare.npc.registry.FactionRegistry;
import net.shadowmage.ancientwarfare.npc.registry.FactionTradeListRegistry;
import net.shadowmage.ancientwarfare.npc.registry.FactionTradeListTemplate;
import net.shadowmage.ancientwarfare.npc.registry.FactionTradeTemplate;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;

/*
 * The research station and the research book have no function in this version: no recipe makes them. The block and
 * the item stay registered, so placed stations, structures and stacks in old worlds keep them. The default trade lists
 * do not offer the book and no loot table of the mod gives it. Faction traders drop a book trade when they are loaded
 * (ResearchBookTradeGameTests). The same holds for the five quills (the researcher's tool). No loot table rolls the
 * research note table or gives a note. The note table itself stays for worlds that name it.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ResearchItemsNotCraftableGameTests {

	@GameTest(template = "core_empty")
	public static void noRecipeMakesResearchStationOrBook(GameTestHelper helper) {
		Item station = AWCoreBlocks.RESEARCH_STATION.get().asItem();
		Item book = AWCoreItems.RESEARCH_BOOK.get();
		List<String> found = new ArrayList<>();
		int checked = 0;
		for (RecipeHolder<?> holder : helper.getLevel().getRecipeManager().getRecipes()) {
			ItemStack out = holder.value().getResultItem(helper.getLevel().registryAccess());
			checked++;
			if (out.is(station) || out.is(book)) {
				found.add(holder.id().toString());
			}
		}
		//the research recipes (also crafted in a normal grid through the fallback recipe) by their own output
		for (ResearchRecipeBase recipe : AWCraftingManager.getRecipes(helper.getLevel())) {
			ItemStack out = recipe.getRecipeOutput();
			if (out.is(station) || out.is(book)) {
				found.add("research recipe for " + out);
			}
		}
		if (!found.isEmpty()) {
			helper.fail("recipes make the research station or book: " + found);
		}
		if (checked < 100) {
			helper.fail("only " + checked + " recipes were read");
		}
		if (station == net.minecraft.world.item.Items.AIR) {
			helper.fail("the research station has no item any more");
		}
		helper.succeed();
	}

	@GameTest(template = "core_empty")
	public static void noTradeListSellsResearchBook(GameTestHelper helper) {
		Item book = AWCoreItems.RESEARCH_BOOK.get();
		List<String> found = new ArrayList<>();
		int[] trades = {0};
		checkTradeLists("defaults", FactionTradeListRegistry.getDefaults(), book, found, trades);
		for (String faction : FactionRegistry.getFactionNames()) {
			checkTradeLists(faction, FactionTradeListRegistry.getFactionDefaults(faction), book, found, trades);
		}
		if (!found.isEmpty()) {
			helper.fail("trade lists sell the research book: " + found);
		}
		if (trades[0] < 50) {
			helper.fail("only " + trades[0] + " trades were read");
		}
		helper.succeed();
	}

	private static List<Item> quills() {
		return List.of(AWCoreItems.WOODEN_QUILL.get(), AWCoreItems.STONE_QUILL.get(), AWCoreItems.IRON_QUILL.get(),
				AWCoreItems.GOLD_QUILL.get(), AWCoreItems.DIAMOND_QUILL.get());
	}

	@GameTest(template = "core_empty")
	public static void noRecipeMakesOrNeedsQuill(GameTestHelper helper) {
		List<Item> quills = quills();
		List<String> found = new ArrayList<>();
		int checked = 0;
		for (RecipeHolder<?> holder : helper.getLevel().getRecipeManager().getRecipes()) {
			ItemStack out = holder.value().getResultItem(helper.getLevel().registryAccess());
			checked++;
			for (Item quill : quills) {
				if (out.is(quill)) {
					found.add(holder.id().toString());
				}
				if (holder.value().getIngredients().stream().anyMatch(i -> i.test(new ItemStack(quill)))) {
					found.add(holder.id() + " takes a quill");
				}
			}
		}
		for (ResearchRecipeBase recipe : AWCraftingManager.getRecipes(helper.getLevel())) {
			ItemStack out = recipe.getRecipeOutput();
			if (quills.stream().anyMatch(out::is)) {
				found.add("research recipe for " + out);
			}
		}
		if (!found.isEmpty()) {
			helper.fail("recipes make or take a quill: " + found);
		}
		if (checked < 100) {
			helper.fail("only " + checked + " recipes were read");
		}
		helper.succeed();
	}

	@GameTest(template = "core_empty")
	public static void noTradeListSellsQuill(GameTestHelper helper) {
		List<String> found = new ArrayList<>();
		int[] trades = {0};
		for (Item quill : quills()) {
			checkTradeLists("defaults", FactionTradeListRegistry.getDefaults(), quill, found, trades);
			for (String faction : FactionRegistry.getFactionNames()) {
				checkTradeLists(faction, FactionTradeListRegistry.getFactionDefaults(faction), quill, found, trades);
			}
		}
		if (!found.isEmpty()) {
			helper.fail("trade lists sell a quill: " + found);
		}
		if (trades[0] < 250) {
			helper.fail("only " + trades[0] + " trades were read");
		}
		helper.succeed();
	}

	private static void checkTradeLists(String owner, Map<String, FactionTradeListTemplate> lists, Item book, List<String> found, int[] trades) {
		for (FactionTradeListTemplate list : lists.values()) {
			for (FactionTradeTemplate trade : list.getTrades()) {
				trades[0]++;
				for (ItemStack out : trade.getOutput()) {
					if (out.is(book)) {
						found.add(owner + "/" + list.getName());
					}
				}
			}
		}
	}

	@GameTest(template = "core_empty")
	public static void noLootTableGivesResearchBookNotesOrQuills(GameTestHelper helper) {
		Map<ResourceLocation, Resource> tables = helper.getLevel().getServer().getResourceManager()
				.listResources("loot_table", id -> id.getNamespace().equals(AncientWarfare.MOD_ID) && id.getPath().endsWith(".json"));
		List<String> found = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		List<String> quillTables = new ArrayList<>();
		boolean archivistRead = false;
		for (Map.Entry<ResourceLocation, Resource> entry : tables.entrySet()) {
			String text;
			try (Reader reader = entry.getValue().openAsReader()) {
				StringBuilder sb = new StringBuilder();
				char[] buf = new char[4096];
				int n;
				while ((n = reader.read(buf)) > 0) {
					sb.append(buf, 0, n);
				}
				text = sb.toString();
			}
			catch (IOException e) {
				helper.fail("could not read " + entry.getKey() + ": " + e.getMessage());
				return;
			}
			if (entry.getKey().getPath().equals("loot_table/chests/archivist.json")) {
				archivistRead = true;
			}
			if (text.contains("ancientwarfare:research_book")) {
				found.add(entry.getKey().toString());
			}
			//the note table itself stays for worlds that name it, no other table rolls it or gives a note
			if (text.contains("ancientwarfare:chests/research_note")
					|| text.contains("ancientwarfare:research_note") && !entry.getKey().getPath().equals("loot_table/chests/research_note.json")) {
				notes.add(entry.getKey().toString());
			}
			for (Item quill : quills()) {
				if (text.contains("\"" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(quill) + "\"")) {
					quillTables.add(entry.getKey().toString());
				}
			}
		}
		if (!found.isEmpty()) {
			helper.fail("loot tables give the research book: " + found);
		}
		if (!notes.isEmpty()) {
			helper.fail("loot tables give research notes: " + notes);
		}
		if (!quillTables.isEmpty()) {
			helper.fail("loot tables give a quill: " + quillTables);
		}
		if (!archivistRead || tables.size() < 100) {
			helper.fail("loot tables not read: " + tables.size() + " found, archivist read " + archivistRead);
		}
		helper.succeed();
	}
}
