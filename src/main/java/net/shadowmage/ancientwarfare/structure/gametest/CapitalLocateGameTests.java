package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.gamedata.AWGameData;
import net.shadowmage.ancientwarfare.structure.command.CommandCapital;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.gamedata.TownMap;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalPlanner;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegions;
import net.shadowmage.ancientwarfare.structure.town.capital.CapitalRegionsData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/*
 * Guaranteed capitals: /awcapital locate, with and without a faction. It answers from the saved plans only. Each test
 * uses its own far super-regions, in its own batch, and removes its plans after.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class CapitalLocateGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static int superBlocks(ServerLevel level) {
		return CapitalRegionsData.get(level).regionChunks(AWStructureStatics.capitalRegionSize) * CapitalPlanner.REGIONS_PER_SIDE * 16;
	}

	/* a point near the north-west corner of a super-region (outside every window, so never a centre) */
	private static Vec3 corner(ServerLevel level, int sx, int sz) {
		return new Vec3(sx * superBlocks(level) + 8.5, 70, sz * superBlocks(level) + 8.5);
	}

	/* the translation key of a line (a failure line comes wrapped in an empty red component) */
	private static String key(Component c) {
		if (!(c.getContents() instanceof TranslatableContents) && c.getSiblings().size() == 1) {
			c = c.getSiblings().get(0);
		}
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static Object[] args(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getArgs() : new Object[0];
	}

	/* the state key inside an "at" or "none" line */
	private static String stateKey(Component c) {
		Object[] a = args(c);
		return a.length == 0 || !(a[a.length - 1] instanceof Component s) ? "" : key(s);
	}

	private static String show(List<Component> lines) {
		List<String> out = new ArrayList<>();
		for (Component c : lines) {
			StringBuilder b = new StringBuilder(key(c));
			for (Object a : args(c)) {
				b.append(' ').append(a instanceof Component ac ? key(ac) : String.valueOf(a));
			}
			out.add(b.toString());
		}
		return String.join(" | ", out);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new GameTestAssertException(message);
		}
	}

	private static void stop(String[] verdict, String message) {
		verdict[0] = message;
		throw new GameTestAssertException(message);
	}

	private static boolean loaded(ServerLevel level, int x, int z) {
		return level.hasChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
	}

	/*
	 * 12: "/awcapital locate norska" (here the smallest planned faction) prints the planned position, and the state
	 * changes from planned to built after the build. The command loads no chunk: the centre chunk is not loaded after the
	 * first answer.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_locate_build", timeoutTicks = 12000)
	public static void locateShowsPlannedThenBuilt(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 76;
		int sz = 40;
		if (!CapitalRegions.applies(level) || !AWStructureStatics.enableWorldGen) {
			helper.fail("the test needs capital regions, town and world generation on, in the overworld");
		}
		if (CapitalRegionsData.get(level).plan(sx, sz) != null) {
			helper.fail("the super-region " + sx + " " + sz + " is planned already");
		}
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, true);
		level.getChunk(sx * superBlocks(level) / 16, sz * superBlocks(level) / 16); //the corner chunk starts the plan
		Vec3 caller = corner(level, sx, sz);
		CapitalPlanner.Entry[] target = new CapitalPlanner.Entry[1];
		String[] verdict = new String[1];
		helper.succeedWhen(() -> {
			if (verdict[0] != null) {
				throw new GameTestAssertException(verdict[0]);
			}
			CapitalPlanner.Plan plan = CapitalRegionsData.get(level).plan(sx, sz);
			if (plan == null) {
				throw new GameTestAssertException("the super-region is not planned yet");
			}
			boolean done = false;
			try {
				if (target[0] == null) {
					CapitalPlanner.Entry e = plan.entries().stream().filter(p -> p.state() == CapitalPlanner.State.PLANNED)
							.min(Comparator.comparingInt(p -> p.faction().minSizeChunks())).orElse(null);
					if (e == null) {
						done = true;
						stop(verdict, "no faction was planned");
					}
					if (loaded(level, e.x(), e.z())) {
						done = true;
						stop(verdict, "the centre chunk was loaded before the command");
					}
					CommandCapital.Locate answer = CommandCapital.locate(level, caller, e.faction().name());
					String shown = show(answer.lines());
					Object[] a = answer.lines().isEmpty() ? new Object[0] : args(answer.lines().get(0));
					if (!answer.ok() || answer.lines().size() != 1 || !key(answer.lines().get(0)).equals("guistrings.capital.cmd.locate.at")
							|| !stateKey(answer.lines().get(0)).equals("guistrings.capital.cmd.locate.state.planned")
							|| !String.valueOf(a[1]).equals(String.valueOf(e.x())) || !String.valueOf(a[2]).equals(String.valueOf(e.z()))) {
						done = true;
						stop(verdict, "planned " + e.faction().name() + " at " + e.x() + " " + e.z() + ": " + shown);
					}
					long dist = Math.round(Math.sqrt((e.x() - caller.x) * (e.x() - caller.x) + (e.z() - caller.z) * (e.z() - caller.z)));
					if (!String.valueOf(a[3]).equals(String.valueOf(dist))) {
						done = true;
						stop(verdict, "distance " + a[3] + ", expected " + dist);
					}
					if (loaded(level, e.x(), e.z())) {
						done = true;
						stop(verdict, "the command loaded the centre chunk");
					}
					target[0] = e;
					level.getChunk(Math.floorDiv(e.x(), 16), Math.floorDiv(e.z(), 16)); //the centre chunk, new: the build
					throw new GameTestAssertException("the centre chunk was generated, the build waits");
				}
				CapitalPlanner.Entry e = target[0];
				CapitalPlanner.Entry now = plan.of(e.faction().name());
				if (now.state() == CapitalPlanner.State.PLANNED) {
					throw new GameTestAssertException("the " + e.faction().name() + " capital has not started");
				}
				done = true;
				if (now.state() != CapitalPlanner.State.BUILT) {
					stop(verdict, "the " + e.faction().name() + " entry is " + now.state() + ", not BUILT");
				}
				CommandCapital.Locate answer = CommandCapital.locate(level, caller, e.faction().name());
				if (!answer.ok() || answer.lines().size() != 1 || !stateKey(answer.lines().get(0)).equals("guistrings.capital.cmd.locate.state.built")
						|| !String.valueOf(args(answer.lines().get(0))[1]).equals(String.valueOf(e.x()))) {
					stop(verdict, "built " + e.faction().name() + ": " + show(answer.lines()));
				}
			}
			finally {
				if (done) {
					cleanUp(level, sx, sz);
				}
			}
		});
	}

	private static void cleanUp(ServerLevel level, int sx, int sz) {
		CapitalRegions.INSTANCE.testSuperRegion(sx, sz, false);
		CapitalRegionsData data = CapitalRegionsData.get(level);
		CapitalPlanner.Plan plan = data.plan(sx, sz);
		if (plan != null) {
			for (CapitalPlanner.Entry e : plan.entries()) {
				if (e.state() == CapitalPlanner.State.PLANNED || e.state() == CapitalPlanner.State.BUILT) {
					AWGameData.INSTANCE.getPerWorldData(level, TownMap.class).removeReservation(CapitalRegions.reservation(level, e));
				}
			}
			data.removePlan(sx, sz);
		}
	}

	private static CapitalPlanner.Entry entry(String faction, CapitalPlanner.State state, int x, int z) {
		CapitalPlanner.Faction f = CapitalRegions.factions().stream().filter(p -> p.name().equals(faction)).findFirst().orElseThrow();
		boolean placed = state == CapitalPlanner.State.PLANNED || state == CapitalPlanner.State.BUILT || state == CapitalPlanner.State.REFUSED;
		return new CapitalPlanner.Entry(f, state, x, z, placed ? CapitalPlanner.Tier.HOME : null, placed ? 0 : -1, placed ? 0 : -1);
	}

	/*
	 * 12 (every state): a saved plan with one faction in each state, read in one tick and removed in the same tick (no
	 * build or retry acts on it). Without a faction: the header and five lines. With a faction: the nearest in the
	 * neighbour plans. No plan: says so, and starts none. Unknown faction. Key off. Run through the dispatcher from a
	 * console source (no entity). No chunk is loaded by any of it.
	 */
	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "capital_locate_states")
	public static void locateTellsEveryState(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int sx = 80;
		int sz = 46;
		int nx = sx + 1; //the neighbour with a nearer norska
		int ex = 84; //no plan anywhere near
		int ez = 52;
		CapitalRegionsData data = CapitalRegionsData.get(level);
		check(data.plan(sx, sz) == null && data.plan(nx, sz) == null && data.plan(ex, ez) == null, "a test super-region is planned already");
		int b = superBlocks(level);
		int regionChunks = data.regionChunks(AWStructureStatics.capitalRegionSize);
		int bx = sx * b;
		int bz = sz * b;
		boolean enabled = AWStructureStatics.capitalRegionsEnabled;
		try {
			data.putPlan(new CapitalPlanner.Plan(sx, sz, regionChunks, List.of(
					entry("empire", CapitalPlanner.State.PLANNED, bx + 1000, bz + 1000),
					entry("norska", CapitalPlanner.State.BUILT, bx + 3000, bz + 1000),
					entry("nogg", CapitalPlanner.State.REFUSED, bx + 5000, bz + 1000),
					entry("sarkonid", CapitalPlanner.State.FAILED, 0, 0),
					entry("undead", CapitalPlanner.State.NO_BIOME, 0, 0))));
			data.putPlan(new CapitalPlanner.Plan(nx, sz, regionChunks, List.of(entry("norska", CapitalPlanner.State.EXISTING, nx * b + 1000, bz + 1000))));
			int[][] centres = { { bx + 1000, bz + 1000 }, { bx + 3000, bz + 1000 }, { bx + 5000, bz + 1000 }, { nx * b + 1000, bz + 1000 } };
			for (int[] c : centres) {
				check(!loaded(level, c[0], c[1]), "a centre chunk was loaded before the command: " + c[0] + " " + c[1]);
			}
			Vec3 caller = new Vec3(bx + 3000, 70, bz + 1000); //at the norska capital

			//without a faction: the five lines of the caller's super-region
			CommandCapital.Locate all = CommandCapital.locate(level, caller, null);
			String shown = show(all.lines());
			check(all.ok() && all.lines().size() == 6, "list: " + shown);
			check(key(all.lines().get(0)).equals("guistrings.capital.cmd.locate.header"), "list header: " + shown);
			String[] states = { "planned", "built", "refused", "failed", "no_biome" };
			String[] keys = { "at", "at", "at", "none", "none" };
			for (int i = 0; i < 5; i++) {
				Component line = all.lines().get(i + 1);
				check(key(line).equals("guistrings.capital.cmd.locate." + keys[i]) && stateKey(line).equals("guistrings.capital.cmd.locate.state." + states[i]), "list line " + (i + 1) + ": " + shown);
			}
			Object[] empire = args(all.lines().get(1));
			check(String.valueOf(empire[1]).equals(String.valueOf(bx + 1000)) && String.valueOf(empire[3]).equals("2000"), "empire line: " + shown);
			check(String.valueOf(args(all.lines().get(3))[1]).equals(String.valueOf(bx + 5000)), "refused keeps its position: " + shown);

			//with a faction: the nearest of the nine plans
			CommandCapital.Locate norska = CommandCapital.locate(level, new Vec3(nx * b + 900, 70, bz + 1000), "norska");
			check(norska.ok() && norska.lines().size() == 1 && stateKey(norska.lines().get(0)).equals("guistrings.capital.cmd.locate.state.existing")
					&& String.valueOf(args(norska.lines().get(0))[3]).equals("100"), "nearest norska from the neighbour: " + show(norska.lines()));
			norska = CommandCapital.locate(level, caller, "norska");
			check(stateKey(norska.lines().get(0)).equals("guistrings.capital.cmd.locate.state.built") && String.valueOf(args(norska.lines().get(0))[3]).equals("0"),
					"nearest norska at the caller: " + show(norska.lines()));
			CommandCapital.Locate sark = CommandCapital.locate(level, caller, "sarkonid");
			check(sark.ok() && key(sark.lines().get(0)).equals("guistrings.capital.cmd.locate.none") && stateKey(sark.lines().get(0)).equals("guistrings.capital.cmd.locate.state.failed"),
					"sarkonid: " + show(sark.lines()));
			CommandCapital.Locate undead = CommandCapital.locate(level, caller, "undead");
			check(stateKey(undead.lines().get(0)).equals("guistrings.capital.cmd.locate.state.no_biome"), "undead: " + show(undead.lines()));
			CommandCapital.Locate unknown = CommandCapital.locate(level, caller, "goblin");
			check(!unknown.ok() && key(unknown.lines().get(0)).equals("guistrings.capital.cmd.locate.unknown_faction"), "unknown: " + show(unknown.lines()));

			//no plan: says so and starts none
			Vec3 far = corner(level, ex, ez);
			for (String f : new String[] { null, "empire" }) {
				CommandCapital.Locate none = CommandCapital.locate(level, far, f);
				check(none.ok() && key(none.lines().get(0)).equals("guistrings.capital.cmd.locate.no_plan")
						&& String.valueOf(args(none.lines().get(0))[0]).equals(String.valueOf(ex)), "no plan (" + f + "): " + show(none.lines()));
			}
			check(data.plan(ex, ez) == null, "the command started a plan");
			check(!loaded(level, (int) far.x, (int) far.z), "the command loaded the caller's chunk");

			//through the dispatcher from a console source (no entity, operator level)
			List<Component> said = new ArrayList<>();
			CommandSource console = new CommandSource() {
				@Override
				public void sendSystemMessage(Component component) {
					said.add(component);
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
			CommandSourceStack source = new CommandSourceStack(console, caller, Vec2.ZERO, level, 4, "Server", Component.literal("Server"), level.getServer(), null);
			level.getServer().getCommands().performPrefixedCommand(source, "awcapital locate");
			check(said.size() == 6 && key(said.get(2)).equals("guistrings.capital.cmd.locate.at"), "console list: " + show(said));
			said.clear();
			level.getServer().getCommands().performPrefixedCommand(source, "awcapital locate nogg");
			check(said.size() == 1 && stateKey(said.get(0)).equals("guistrings.capital.cmd.locate.state.refused"), "console nogg: " + show(said));
			said.clear();
			level.getServer().getCommands().performPrefixedCommand(source.withPermission(0), "awcapital locate");
			check(said.stream().noneMatch(c -> key(c).startsWith("guistrings.capital.cmd.locate")), "level 0 got an answer: " + show(said));

			//another dimension: refused with a line saying so
			ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
			if (nether != null) {
				said.clear();
				level.getServer().getCommands().performPrefixedCommand(source.withLevel(nether), "awcapital locate norska");
				check(said.size() == 1 && key(said.get(0)).equals("guistrings.capital.cmd.locate.overworld_only"), "from the nether: " + show(said));
			}

			//key off: says the feature is off
			AWStructureStatics.capitalRegionsEnabled = false;
			CommandCapital.Locate off = CommandCapital.locate(level, caller, null);
			check(!off.ok() && off.lines().size() == 1 && key(off.lines().get(0)).equals("guistrings.capital.cmd.locate.off"), "off: " + show(off.lines()));
			off = CommandCapital.locate(level, caller, "norska");
			check(!off.ok() && key(off.lines().get(0)).equals("guistrings.capital.cmd.locate.off"), "off with a faction: " + show(off.lines()));
			AWStructureStatics.capitalRegionsEnabled = enabled;

			for (int[] c : centres) {
				check(!loaded(level, c[0], c[1]), "the command loaded a centre chunk: " + c[0] + " " + c[1]);
			}
		}
		finally {
			AWStructureStatics.capitalRegionsEnabled = enabled;
			data.removePlan(sx, sz);
			data.removePlan(nx, sz);
		}
		helper.succeed();
	}
}
