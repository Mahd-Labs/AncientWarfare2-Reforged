package net.shadowmage.ancientwarfare.npc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gametest.ConfigEntryLabelGameTests;
import net.shadowmage.ancientwarfare.core.owner.ITeamViewer;
import net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag;
import net.shadowmage.ancientwarfare.npc.gamedata.RecruitLines;
import net.shadowmage.ancientwarfare.npc.gamedata.RecruitRefusal;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/*
 * The capital hall's Recruit tab, what the server can check of it: the strings (both languages, each within its room),
 * the tab count rule, the capital data per viewer (the unit), the lines the screen writes from each viewer's quote, and
 * the recruit spawner's name and tooltip per unit. The drawn screen needs a client.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitTabGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final String[] UNITS = {NpcRecruits.KNIGHT, NpcRecruits.WARBAND, NpcRecruits.WIZARD, NpcRecruits.SAPPER};

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static JsonObject lang(String code) throws Exception {
		try (InputStream in = RecruitTabGameTests.class.getResourceAsStream("/assets/" + AncientWarfare.MOD_ID + "/lang/" + code + ".json")) {
			check(in != null, "no lang file " + code);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/* key, room in px, then the sample arguments in English and in German (the longest each language shows) */
	private record Row(String key, int room, String[] en, String[] de) {
		static Row of(String key, int room) {
			return new Row(key, room, new String[0], new String[0]);
		}
	}

	private static String[] a(String... s) {
		return s;
	}

	private static final String NAME = "Steve_the_Long16";
	private static final List<Row> ROWS = new ArrayList<>();

	static {
		for (String u : UNITS) {
			ROWS.add(Row.of("entity.ancientwarfarenpc.recruit." + u + ".name", 176));
			ROWS.add(Row.of("guistrings.recruit.profile." + u, 176));
		}
		ROWS.add(Row.of("guistrings.recruit.tab", 200));
		ROWS.add(new Row("guistrings.recruit.heading.soldier", 176, a("Warband"), a("Kriegsschar")));
		ROWS.add(new Row("guistrings.recruit.heading.archer", 176, a("Wizard"), a("Zauberer")));
		ROWS.add(Row.of("guistrings.recruit.cost", 176));
		ROWS.add(Row.of("guistrings.recruit.free", 176));
		ROWS.add(Row.of("guistrings.recruit.pay.inventory", 176));
		ROWS.add(Row.of("guistrings.recruit.pay.then", 176));
		ROWS.add(new Row("guistrings.recruit.pay.of", 176, a(NAME), a(NAME)));
		ROWS.add(Row.of("guistrings.recruit.pay.outside", 250));
		ROWS.add(Row.of("guistrings.recruit.side_info", 176));
		ROWS.add(new Row("guistrings.recruit.pay.at", 176, a("-31234", "-64", "-31234"), a("-31234", "-64", "-31234")));
		ROWS.add(Row.of("guistrings.recruit.pay.none", 176));
		//the NPCs line's drawn room, left of the Recruit button, and the button's own text room
		ROWS.add(new Row("guistrings.recruit.pop", RecruitLines.POP_ROOM, a("1000", "1000"), a("1000", "1000")));
		ROWS.add(Row.of("guistrings.recruit.button", RecruitLines.BUTTON_TEXT_ROOM));
		ROWS.add(new Row("guistrings.recruit.r.done", 184, a("Warband"), a("Kriegsschar")));
		ROWS.add(Row.of("guistrings.recruit.r.dropped", 184));
		ROWS.add(new Row("guistrings.recruit.r.items", 184, a("8 Gunpowder"), a("4 Goldbarren")));
		ROWS.add(new Row("guistrings.recruit.r.pop", 184, a("1000", "1000"), a("1000", "1000")));
		for (String r : new String[] {"side", "unclaimed", "no_unit", "off", "far", "ready"}) {
			ROWS.add(Row.of("guistrings.recruit.r." + r, 184));
		}
		ROWS.add(new Row("guistrings.recruit.r.wrong_unit", 184, a("Warband"), a("Kriegsschar")));
		ROWS.add(new Row("guistrings.capital.recruits_here", 176, a("Warband"), a("Kriegsschar")));
		ROWS.add(new Row("item.ancientwarfare.npc_spawner.recruit", 200, a("Sarkonid"), a("Sarkonid")));
		ROWS.add(new Row("command.aw.recruit.gave", 320, a("64", "Warband", NAME), a("64", "Kriegsschar", NAME)));
		ROWS.add(new Row("command.aw.recruit.unknown", 320, a(NAME), a(NAME)));
		ROWS.add(Row.of("ancientwarfare.configuration.capital_recruits_enabled", 150));
		ROWS.add(Row.of("ancientwarfare.configuration.recruit_costs", 150));
		ROWS.add(Row.of("ancientwarfare.configuration.recruit_pay_from", 150));
		for (String f : new String[] {"empire", "norska", "nogg", "sarkonid"}) {
			ROWS.add(Row.of("guistrings.npc.path_capital." + f, 176));
		}
		//the spawner tooltip's last line (the recruit line's room)
		ROWS.add(Row.of("guistrings.npc.spawner.right_click_to_place", 200));
	}

	private static String fill(String text, String[] args) {
		String out = text;
		for (int i = 0; i < args.length; i++) {
			out = out.replace("%" + (i + 1) + "$s", args[i]);
		}
		for (String arg : args) {
			out = out.replaceFirst("%s", java.util.regex.Matcher.quoteReplacement(arg));
		}
		return out;
	}

	/* G20 and the measured widths: every Recruit tab string in both languages, each within its room with the long samples */
	@GameTest(template = TEMPLATE)
	public static void recruitTabStringsFitInBothLanguages(GameTestHelper helper) throws Exception {
		List<String> problems = new ArrayList<>();
		check(ROWS.size() == 45, "rows " + ROWS.size()); //39 of the spec's table (the heading as one key per class), 4 faction names, the place line
		for (String code : new String[] {"en_us", "de_de"}) {
			JsonObject lang = lang(code);
			for (Row row : ROWS) {
				if (!lang.has(row.key())) {
					problems.add(code + " missing " + row.key());
					continue;
				}
				String shown = fill(lang.get(row.key()).getAsString(), code.equals("en_us") ? row.en() : row.de());
				int w = ConfigEntryLabelGameTests.width(shown);
				if (w > row.room()) {
					problems.add(code + " " + row.key() + " \"" + shown + "\" " + w + " > " + row.room());
				}
			}
		}
		//the promote button writes "Lv" like the rest of the NPC screen
		String promote = lang("en_us").get("guistrings.npc.promote_cost").getAsString();
		if (!promote.equals("Promote · %s Lv")) {
			problems.add("en_us guistrings.npc.promote_cost is \"" + promote + "\"");
		}
		check(problems.isEmpty(), String.join("; ", problems));
		helper.succeed();
	}

	/* the tab count rule and a strip key for every refusal, present in both languages */
	@GameTest(template = TEMPLATE)
	public static void recruitTabCountAndRefusalLines(GameTestHelper helper) throws Exception {
		check(RecruitLines.tabCount(false, "") == 3 && RecruitLines.tabCount(false, "warband") == 3, "normal hall");
		check(RecruitLines.tabCount(true, "") == 4, "capital without a unit (Undead)");
		check(RecruitLines.tabCount(true, "warband") == 5, "capital with a unit");
		JsonObject en = lang("en_us"), de = lang("de_de");
		for (RecruitRefusal r : RecruitRefusal.values()) {
			String key = RecruitLines.refusalKey(r);
			check(en.has(key) && de.has(key), r + " -> " + key + " missing");
			CompoundTag q = new CompoundTag();
			q.putString("refusal", r.name());
			q.putString("unit", "warband");
			Component line = RecruitLines.strip(q);
			check(line.getContents() instanceof TranslatableContents t && t.getKey().equals(key), r + " strip " + line);
		}
		//the status line (strip, hovered button, hovered tab): each refusal's line; a click's result wins while it shows
		for (RecruitRefusal r : RecruitRefusal.values()) {
			CompoundTag q = new CompoundTag();
			q.putString("refusal", r.name());
			q.putString("unit", "warband");
			String rk = RecruitLines.refusalKey(r);
			check(keyOf(RecruitLines.statusLine(q, "", false)).equals(rk), r + " status line " + RecruitLines.statusLine(q, "", false));
			check(keyOf(RecruitLines.statusLine(q, "done", false)).equals(rk), r + " an old result showed");
			check(keyOf(RecruitLines.statusLine(q, "done", true)).equals("guistrings.recruit.r.done"), r + " done did not win");
			check(keyOf(RecruitLines.statusLine(q, "dropped", true)).equals("guistrings.recruit.r.dropped"), r + " dropped did not win");
			check(keyOf(RecruitLines.statusLine(q, "", true)).equals(rk), r + " an empty result hid the line");
		}
		check(keyOf(RecruitLines.statusLine(new CompoundTag(), "", false)).equals("guistrings.recruit.tab"), "before the first quote");
		check(RecruitLines.refusalKey(RecruitRefusal.NONE).equals("guistrings.recruit.r.ready"), "NONE reads ready");
		check(RecruitLines.refusalKey(RecruitRefusal.NOT_CAPITAL).equals("guistrings.recruit.r.no_unit"), "NOT_CAPITAL shares no_unit");
		check(RecruitLines.result("done", "warband") != null && RecruitLines.result("dropped", "warband") != null && RecruitLines.result("", "warband") == null, "results");
		//the heading names the unit's class with its own article: one key per class
		for (String u : UNITS) {
			Component h = RecruitLines.heading(u);
			String hk = RecruitLines.headingKey(u);
			check(h.getContents() instanceof TranslatableContents t && t.getKey().equals(hk) && en.has(hk) && de.has(hk), u + " heading " + h);
		}
		check(en.get("guistrings.recruit.heading.archer").getAsString().equals("%s \u00b7 from an Archer")
				&& RecruitLines.headingKey(NpcRecruits.WIZARD).endsWith(".archer"), "the Wizard's heading: " + en.get("guistrings.recruit.heading.archer"));
		for (String u : UNITS) {
			String f = RecruitLines.factionOf(u);
			check(!f.isEmpty() && en.has("guistrings.npc.path_capital." + f), u + " faction " + f);
		}
		helper.succeed();
	}

	/* the capital data every viewer gets names the unit (the fifth tab, the Capital view's line), claimed or not; none for the Undead */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitTab")
	public static void recruitCapitalDataNamesTheUnit(GameTestHelper helper) {
		ServerPlayer owner = CapitalRecruitGameTests.player(helper, "aw_rtab_owner1", GameType.SURVIVAL);
		ServerPlayer stranger = CapitalRecruitGameTests.player(helper, "aw_rtab_stranger1", GameType.SURVIVAL);
		StructureEntry e = CapitalRecruitGameTests.norska(helper, null);
		try {
			for (ServerPlayer p : new ServerPlayer[] {owner, stranger}) {
				CompoundTag tag = new CompoundTag();
				CapitalTag.write(CapitalRecruitGameTests.hall(helper), p, tag);
				CapitalTag c = CapitalTag.read(tag);
				check("warband".equals(c.unit()) && !c.claimed(), "unclaimed Norska for " + p.getGameProfile().getName() + ": " + tag);
				check(CapitalTag.read(c.toTag()).equals(c), "round trip " + c);
			}
			e.setCapitalOwner(owner.getUUID(), owner.getGameProfile().getName());
			CapitalRecruitGameTests.hall(helper).setOwner(owner);
			for (ServerPlayer p : new ServerPlayer[] {owner, stranger}) {
				CompoundTag tag = new CompoundTag();
				CapitalTag.write(CapitalRecruitGameTests.hall(helper), p, tag);
				check("warband".equals(CapitalTag.read(tag).unit()), "claimed Norska for " + p.getGameProfile().getName() + ": " + tag);
			}
			e.name = "UndeadWalledGraveyard";
			CapitalRecruitGameTests.hall(helper).setCapital("UndeadWalledGraveyard", e.getBB().min, e.getBB().max);
			CompoundTag tag = new CompoundTag();
			CapitalTag.write(CapitalRecruitGameTests.hall(helper), owner, tag);
			check(CapitalTag.read(tag).unit().isEmpty(), "Undead: " + tag);
			helper.succeed();
		}
		finally {
			CapitalRecruitGameTests.retire(e);
		}
	}

	private static String keyOf(Component c) {
		return key(c);
	}

	private static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	/* the lines from each viewer's quote: the owner short of one item, then ready; a teammate as the owner; a friend only the side line */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitTab")
	public static void recruitTabLinesPerViewer(GameTestHelper helper) {
		ServerPlayer owner = CapitalRecruitGameTests.player(helper, "aw_rtab_owner2", GameType.SURVIVAL);
		ServerPlayer mate = CapitalRecruitGameTests.player(helper, "aw_rtab_mate2", GameType.SURVIVAL);
		ServerPlayer friend = CapitalRecruitGameTests.player(helper, "aw_rtab_friend2", GameType.SURVIVAL);
		ITeamViewer viewer = CapitalClaimGameTests.stub(Set.of(owner.getUUID(), mate.getUUID()), Set.of(friend.getUUID()));
		TeamViewerRegistry.registerTeamViewer(viewer);
		StructureEntry e = CapitalRecruitGameTests.norska(helper, owner);
		try {
			List<ItemStack> cost = CapitalRecruitGameTests.warbandCost();
			CapitalRecruitGameTests.give(owner, cost.subList(1, cost.size())); //no axe
			CompoundTag q = CapitalRecruit.quote(CapitalRecruitGameTests.hall(helper), owner);
			Component line = RecruitLines.strip(q);
			check(RecruitLines.sideData(q) && RecruitLines.refusal(q) == RecruitRefusal.ITEMS && key(line).equals("guistrings.recruit.r.items"), "owner short: " + q);
			Object arg = ((TranslatableContents) line.getContents()).getArgs()[0];
			String named = arg instanceof Component c ? c.getString() : String.valueOf(arg);
			check(named.startsWith("1 ") && named.contains(new ItemStack(Items.IRON_AXE).getHoverName().getString()), "first short item: " + named);
			check(RecruitLines.shortOf(RecruitLines.items(q).getCompound(0)) == 1 && RecruitLines.shortOf(RecruitLines.items(q).getCompound(1)) == 0, "short counts " + q);
			CapitalRecruitGameTests.give(owner, List.of(cost.get(0)));
			q = CapitalRecruit.quote(CapitalRecruitGameTests.hall(helper), owner);
			check(RecruitLines.refusal(q) == RecruitRefusal.NONE && key(RecruitLines.strip(q)).equals("guistrings.recruit.r.ready")
					&& "inventory_then_warehouse".equals(q.getString("payFrom")) && !q.contains("warehouse"), "owner ready: " + q);
			CompoundTag m = CapitalRecruit.quote(CapitalRecruitGameTests.hall(helper), mate);
			check(RecruitLines.sideData(m) && RecruitLines.refusal(m) == RecruitRefusal.ITEMS && m.contains("pop"), "teammate: " + m);
			CompoundTag f = CapitalRecruit.quote(CapitalRecruitGameTests.hall(helper), friend);
			check(!RecruitLines.sideData(f) && RecruitLines.refusal(f) == RecruitRefusal.SIDE && key(RecruitLines.strip(f)).equals("guistrings.recruit.r.side")
					&& RecruitLines.shortOf(RecruitLines.items(f).getCompound(0)) == 0, "friend: " + f);
			helper.succeed();
		}
		finally {
			TeamViewerRegistry.unregisterTeamViewer(viewer);
			CapitalRecruitGameTests.retire(e);
		}
	}

	/* G21 and R21: a recruit spawner is named by its unit, its tooltip shows profile and capital; a plain soldier spawner keeps its old name */
	@GameTest(template = TEMPLATE)
	public static void recruitSpawnerNameAndTooltip(GameTestHelper helper) {
		for (String u : UNITS) {
			ItemStack stack = CapitalRecruit.recruitItem(helper.getLevel(), u, 1);
			check(ItemNpcSpawner.getRecruitKind(stack).equals(u), u + " kind on the item: " + ItemNpcSpawner.getRecruitKind(stack));
			check(stack.getItem().getDescriptionId(stack).equals("entity.ancientwarfarenpc.recruit." + u + ".name"), u + " name key " + stack.getItem().getDescriptionId(stack));
			List<Component> lines = new ArrayList<>();
			stack.getItem().appendHoverText(stack, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
			List<String> keys = lines.stream().map(RecruitTabGameTests::key).toList();
			String word = net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities.forKind(u).map(net.shadowmage.ancientwarfare.npc.recruit.RecruitAbility::id).orElse("");
			check(keys.equals(List.of("guistrings.recruit.profile." + u, "item.ancientwarfare.npc_spawner.ability", "guistrings.recruit.ability." + word + ".desc",
					"item.ancientwarfare.npc_spawner.recruit", "guistrings.npc.spawner.right_click_to_place")), u + " tooltip " + keys);
			Object faction = ((TranslatableContents) lines.get(3).getContents()).getArgs()[0];
			check(faction instanceof Component c && key(c).equals("guistrings.npc.path_capital." + RecruitLines.factionOf(u)), u + " faction " + faction);
			NpcBase npc = ItemNpcSpawner.createNpcFromItem(helper.getLevel(), stack);
			check(npc != null && npc.getJobNameKey().equals("entity.ancientwarfarenpc.recruit." + u + ".name"), u + " placed name " + (npc == null ? null : npc.getJobNameKey()));
			npc.discard();
		}
		ItemStack plain = ItemNpcSpawner.getStackForNpcType("combat", "soldier");
		check(ItemNpcSpawner.getRecruitKind(plain).isEmpty() && plain.getItem().getDescriptionId(plain).equals("entity.ancientwarfarenpc.combat.soldier.name"),
				"plain soldier " + plain.getItem().getDescriptionId(plain));
		List<Component> lines = new ArrayList<>();
		plain.getItem().appendHoverText(plain, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
		check(lines.stream().map(RecruitTabGameTests::key).toList().equals(List.of("guistrings.npc.spawner.right_click_to_place")), "plain tooltip " + lines);
		helper.succeed();
	}
}
