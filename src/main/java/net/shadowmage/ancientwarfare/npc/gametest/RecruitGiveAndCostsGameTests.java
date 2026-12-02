package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.command.CommandRecruit;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost;
import net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.CostItem;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit;
import net.shadowmage.ancientwarfare.npc.item.ItemNpcSpawner;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/*
 * /awrecruit give hands over the asked count (several stacks past the spawner's stack limit, at the feet when the
 * inventory is full) and says that count; a recruit_costs entry with one bad item part is dropped as a whole.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitGiveAndCostsGameTests {
	private static final String TEMPLATE = "npc_empty";

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	/* a command source that keeps the success lines */
	private static CommandSourceStack source(GameTestHelper helper, List<Component> lines) {
		CommandSource sink = new CommandSource() {
			@Override
			public void sendSystemMessage(Component component) {
				lines.add(component);
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		return new CommandSourceStack(sink, Vec3.ZERO, Vec2.ZERO, helper.getLevel(), 4, "aw_gametest", Component.literal("aw_gametest"),
				helper.getLevel().getServer(), null);
	}

	private static int spawnersIn(ServerPlayer p) {
		int n = 0;
		for (ItemStack s : p.getInventory().items) {
			if (s.getItem() instanceof ItemNpcSpawner) {
				n += s.getCount();
			}
		}
		return n;
	}

	/* the count in the "gave" line (its first argument) */
	private static String gaveCount(List<Component> lines) {
		for (Component c : lines) {
			if (c.getContents() instanceof TranslatableContents t && t.getKey().equals("command.aw.recruit.gave")) {
				return String.valueOf(t.getArgs()[0]);
			}
		}
		return "none";
	}

	/* 64 asked: 64 in the inventory in stacks of the item's limit, all like the hall's item, and the line says 64 */
	@GameTest(template = TEMPLATE)
	public static void recruitGive64InStacks(GameTestHelper helper) throws Exception {
		ServerPlayer p = CapitalRecruitGameTests.player(helper, "aw_rgive_64", GameType.SURVIVAL);
		List<Component> lines = new ArrayList<>();
		check(CommandRecruit.give(source(helper, lines), List.of(p), "knight", 64) == 1, "give failed");
		ItemStack one = CapitalRecruit.recruitItem(helper.getLevel(), NpcRecruits.KNIGHT, 1);
		int stacks = 0;
		for (ItemStack s : p.getInventory().items) {
			if (s.getItem() instanceof ItemNpcSpawner) {
				stacks++;
				check(ItemStack.isSameItemSameComponents(s, one), "not the hall's item: " + s);
			}
		}
		int limit = one.getMaxStackSize();
		check(spawnersIn(p) == 64 && stacks == (64 + limit - 1) / limit, "got " + spawnersIn(p) + " in " + stacks + " stacks (limit " + limit + ")");
		check(gaveCount(lines).equals("64"), "the line says " + gaveCount(lines) + ": " + lines);
		helper.succeed();
	}

	/* a full inventory: all 64 lie at the player's feet, and the line still says what was handed over */
	@GameTest(template = TEMPLATE)
	public static void recruitGiveFullInventory(GameTestHelper helper) throws Exception {
		ServerPlayer p = CapitalRecruitGameTests.player(helper, "aw_rgive_full", GameType.SURVIVAL);
		for (int i = 0; i < p.getInventory().items.size(); i++) {
			p.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
		}
		List<Component> lines = new ArrayList<>();
		check(CommandRecruit.give(source(helper, lines), List.of(p), "wizard", 64) == 1, "give failed");
		int dropped = 0;
		for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2))) {
			if (e.getItem().getItem() instanceof ItemNpcSpawner) {
				dropped += e.getItem().getCount();
			}
		}
		check(spawnersIn(p) == 0 && dropped == 64, "inventory " + spawnersIn(p) + ", dropped " + dropped);
		check(gaveCount(lines).equals("64"), "the line says " + gaveCount(lines) + ": " + lines);
		helper.succeed();
	}

	/* keeps the WARN lines of the mod's log while it is attached */
	private static final class Warnings extends AbstractAppender {
		final List<String> lines = new ArrayList<>();

		Warnings() {
			super("aw_gametest_warnings", null, null, true, Property.EMPTY_ARRAY);
		}

		@Override
		public synchronized void append(LogEvent event) {
			if (event.getLevel() == org.apache.logging.log4j.Level.WARN) {
				lines.add(event.getMessage().getFormattedMessage());
			}
		}
	}

	/* an entry with one bad part is dropped whole (one WARN), the unit costs its default; promotion still keeps the good parts */
	@GameTest(template = TEMPLATE, batch = "capitalRecruitCostsBadPart") //own batch: it sets the recruit_costs static
	public static void recruitCostsBadPartDropsTheEntry(GameTestHelper helper) {
		List<String> was = AWNPCStatics.recruitCosts;
		org.apache.logging.log4j.core.Logger log = (org.apache.logging.log4j.core.Logger) AncientWarfare.LOG;
		//addAppender gives the mod's logger a config of its own (not additive) when it has none; removeAppender leaves that
		//config without appenders, which silences the mod's log for the rest of the run: it is taken away again in finally
		boolean ownConfigBefore = log.getContext().getConfiguration().getLoggers().containsKey(log.getName());
		Warnings warnings = new Warnings();
		warnings.start();
		log.addAppender(warnings);
		try {
			Map<String, List<CostItem>> defaults = NpcPromotionCost.parse(AWNPCStatics.RECRUIT_COSTS_DEFAULT, "t", NpcRecruits.KINDS::contains, "unit", CapitalRecruit.MAX_KINDS);
			String bad = "knight=1*minecraft:iron_sword,4*minecraft:gold_ingto";
			AWNPCStatics.recruitCosts = List.of(bad, "warband=2*minecraft:dirt");
			List<CostItem> knight = CapitalRecruit.costOf(NpcRecruits.KNIGHT);
			check(knight.equals(defaults.get(NpcRecruits.KNIGHT)), "knight did not use its default: " + knight);
			List<CostItem> warband = CapitalRecruit.costOf(NpcRecruits.WARBAND);
			check(warband.size() == 1 && warband.get(0).item() == Items.DIRT && warband.get(0).count() == 2, "a good entry was not kept: " + warband);
			long aboutBad;
			synchronized (warnings) {
				aboutBad = warnings.lines.stream().filter(l -> l.contains("gold_ingto")).count();
			}
			check(aboutBad == 1, aboutBad + " WARN lines about the bad entry: " + warnings.lines);
			//promotion's own lists keep today's rule: the bad part is skipped, the rest kept
			Map<String, List<CostItem>> promo = NpcPromotionCost.parse(List.of("soldier=1*minecraft:iron_sword,4*minecraft:gold_ingto"), "t");
			check(promo.get("soldier") != null && promo.get("soldier").size() == 1 && promo.get("soldier").get(0).item() == Items.IRON_SWORD, "promotion parse changed: " + promo);
		}
		finally {
			log.removeAppender(warnings);
			if (!ownConfigBefore) {
				log.getContext().getConfiguration().removeLogger(log.getName());
				log.getContext().updateLoggers();
			}
			warnings.stop();
			AWNPCStatics.recruitCosts = was;
		}
		//the mod's log reaches an appender again (its own config has one, or it hands its lines on to the parent)
		org.apache.logging.log4j.core.config.LoggerConfig after = log.getContext().getConfiguration().getLoggerConfig(log.getName());
		check(after.isAdditive() || !after.getAppenders().isEmpty(), "the mod's log is left silent: config " + after.getName() + ", additive " + after.isAdditive() + ", appenders " + after.getAppenders().keySet());
		helper.succeed();
	}
}
