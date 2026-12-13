package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.event.EventHandler;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureEntry;
import net.shadowmage.ancientwarfare.structure.gamedata.StructureMap;
import net.shadowmage.ancientwarfare.structure.init.AWStructureBlocks;
import net.shadowmage.ancientwarfare.structure.template.build.StructureBB;
import net.shadowmage.ancientwarfare.structure.tile.TileProtectionFlag;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/*
 * A structure with several protection flags: the chest lock and the dig slow-down must not depend on which flag's
 * chunk loaded last (each load records that flag as the structure's flag). The area stays protected against a player
 * until every flag of the structure is claimed by him or his side.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ProtectionFlagsGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final BlockPos FLAG_A = new BlockPos(4, 2, 4);
	private static final BlockPos FLAG_B = new BlockPos(11, 2, 11);
	private static final BlockPos CHEST = new BlockPos(7, 2, 7);
	private static final BlockPos WALL = new BlockPos(7, 2, 10);

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private record Town(StructureEntry entry, TileProtectionFlag a, TileProtectionFlag b) {
	}

	/* a survival player standing in the test area */
	static final class Watching extends FakePlayer {
		Watching(GameTestHelper helper, String name) {
			super(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
			Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 8)));
			moveTo(at.x, at.y, at.z, 0, 0);
		}

		final java.util.List<net.minecraft.network.chat.Component> bar = new java.util.ArrayList<>();

		@Override
		public void displayClientMessage(net.minecraft.network.chat.Component message, boolean overlay) {
			if (overlay) {
				bar.add(message);
			}
		}

		/* the English fallbacks of the last action bar line and its siblings, for clients without the keys */
		String lastFallbacks() {
			return bar.isEmpty() ? "" : fallbacks(bar.get(bar.size() - 1));
		}

		/* the last action bar line as key(args) + sibling keys, e.g. "a(1) b(2)" */
		String lastBar() {
			return bar.isEmpty() ? "" : describe(bar.get(bar.size() - 1));
		}
	}

	private static String fallbacks(net.minecraft.network.chat.Component c) {
		StringBuilder b = new StringBuilder();
		if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
			b.append(t.getFallback());
		}
		for (net.minecraft.network.chat.Component sib : c.getSiblings()) {
			b.append('|').append(fallbacks(sib));
		}
		return b.toString();
	}

	private static String describe(net.minecraft.network.chat.Component c) {
		StringBuilder b = new StringBuilder();
		if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
			b.append(t.getKey()).append('(');
			for (int i = 0; i < t.getArgs().length; i++) {
				b.append(i > 0 ? "," : "").append(t.getArgs()[i] instanceof net.minecraft.network.chat.Component a ? a.getString() : String.valueOf(t.getArgs()[i]));
			}
			b.append(')');
		}
		for (net.minecraft.network.chat.Component sib : c.getSiblings()) {
			b.append(' ').append(describe(sib));
		}
		return b.toString();
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/* a structure entry over the test area (x 2-13, y 2-topY, z 2-13) in the level's structure map */
	private static StructureEntry areaEntry(GameTestHelper helper, String name, int value, int topY) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos max = helper.absolutePos(new BlockPos(13, topY, 13));
		StructureEntry e = new StructureEntry(new StructureBB(min, max), name, value, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), e, false);
		return e;
	}

	private static TileProtectionFlag flag(GameTestHelper helper, BlockPos rel) {
		helper.setBlock(rel, AWStructureBlocks.PROTECTION_FLAG.get());
		if (!(helper.getBlockEntity(rel) instanceof TileProtectionFlag tile)) {
			throw new GameTestAssertException("no protection flag tile at " + rel);
		}
		return tile;
	}

	private static Town town(GameTestHelper helper, String name) {
		floor(helper);
		StructureEntry e = areaEntry(helper, name, 120, 6);
		TileProtectionFlag a = flag(helper, FLAG_A);
		TileProtectionFlag b = flag(helper, FLAG_B);
		helper.setBlock(CHEST, Blocks.CHEST);
		helper.getBlockEntity(CHEST).getPersistentData().putBoolean(EventHandler.GENERATED_INVENTORY_TAG, true);
		helper.setBlock(WALL, Blocks.STONE);
		return new Town(e, a, b);
	}

	/* the flag tiles come back in this order, as when their chunks load after a restart; the last one is recorded */
	private static void load(TileProtectionFlag first, TileProtectionFlag last) {
		first.clearRemoved();
		last.clearRemoved();
	}

	private static boolean chestLocked(GameTestHelper helper, Watching player) {
		BlockPos pos = helper.absolutePos(CHEST);
		PlayerInteractEvent.RightClickBlock evt = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
		NeoForge.EVENT_BUS.post(evt);
		return evt.isCanceled();
	}

	private static boolean digSlowed(GameTestHelper helper, Watching player) {
		BlockPos pos = helper.absolutePos(WALL);
		PlayerEvent.BreakSpeed evt = new PlayerEvent.BreakSpeed(player, helper.getLevel().getBlockState(pos), 1F, pos);
		NeoForge.EVENT_BUS.post(evt);
		return evt.getNewSpeed() < 0.5F;
	}

	private static String state(GameTestHelper helper, Town t, Watching player) {
		return "recorded flag " + t.entry().getProtectionFlagPos() + ", chest locked " + chestLocked(helper, player) + ", dig slowed " + digSlowed(helper, player);
	}

	/* one flag claimed, one not: locked for the claimer whichever flag loaded last */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void oneOfTwoClaimedStaysProtectedInEitherLoadOrder(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_half");
		Watching owner = new Watching(helper, "aw_pf_half_owner");
		t.a().onActivatedBy(owner);
		check(t.a().isPlayerOwned() && !t.b().isPlayerOwned(), "setup: only flag A should be claimed");
		load(t.b(), t.a());
		boolean lockedClaimedLast = chestLocked(helper, owner);
		boolean slowedClaimedLast = digSlowed(helper, owner);
		String claimedLast = state(helper, t, owner);
		load(t.a(), t.b());
		boolean lockedUnclaimedLast = chestLocked(helper, owner);
		boolean slowedUnclaimedLast = digSlowed(helper, owner);
		String unclaimedLast = state(helper, t, owner);
		check(lockedClaimedLast && slowedClaimedLast && lockedUnclaimedLast && slowedUnclaimedLast,
				"flag B is unclaimed, the town must stay protected in both load orders. claimed flag loaded last: " + claimedLast
						+ ". unclaimed flag loaded last: " + unclaimedLast);
		helper.succeed();
	}

	/* every flag claimed: open for the claimer and still closed to a stranger, in both load orders */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void allClaimedOpensForClaimerOnlyInEitherLoadOrder(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_full");
		Watching owner = new Watching(helper, "aw_pf_full_owner");
		Watching stranger = new Watching(helper, "aw_pf_full_stranger");
		t.a().onActivatedBy(owner);
		t.b().onActivatedBy(owner);
		check(t.a().isPlayerOwned() && t.b().isPlayerOwned(), "setup: both flags should be claimed");
		for (int order = 0; order < 2; order++) {
			if (order == 0) {
				load(t.b(), t.a());
			} else {
				load(t.a(), t.b());
			}
			check(!chestLocked(helper, owner) && !digSlowed(helper, owner), "order " + order + ", claimer: " + state(helper, t, owner));
			check(chestLocked(helper, stranger) && digSlowed(helper, stranger), "order " + order + ", stranger: " + state(helper, t, stranger));
		}
		helper.succeed();
	}

	/* no flag claimed: protected against anyone in both load orders */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void unclaimedTownProtectedInEitherLoadOrder(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_none");
		Watching player = new Watching(helper, "aw_pf_none_player");
		load(t.b(), t.a());
		check(chestLocked(helper, player) && digSlowed(helper, player), "A loaded last: " + state(helper, t, player));
		load(t.a(), t.b());
		check(chestLocked(helper, player) && digSlowed(helper, player), "B loaded last: " + state(helper, t, player));
		helper.succeed();
	}

	/* a flag broken by its claimer's side leaves the structure: the remaining claimed flag opens it */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void brokenFlagNoLongerCounts(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_broken");
		Watching owner = new Watching(helper, "aw_pf_broken_owner");
		t.a().onActivatedBy(owner);
		check(chestLocked(helper, owner), "flag B unclaimed: " + state(helper, t, owner));
		helper.setBlock(FLAG_B, Blocks.AIR);
		check(!chestLocked(helper, owner) && !digSlowed(helper, owner), "flag B broken, only the claimed flag A is left: " + state(helper, t, owner));
		helper.succeed();
	}

	/* the claims of all flags are saved with the structure: a saved and reloaded entry gives the same answer */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void flagClaimsSurviveSaveAndLoad(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_saved");
		Watching owner = new Watching(helper, "aw_pf_saved_owner");
		t.a().onActivatedBy(owner);
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		t.entry().writeToNBT(tag);
		StructureEntry loaded = new StructureEntry();
		loaded.readFromNBT(tag);
		check(loaded.getFlagOwners().size() == 2, "saved flags: " + tag.get("flags"));
		long claimed = loaded.getFlagOwners().stream().filter(o -> o.isOwnerOrSameTeamOrFriend(owner)).count();
		check(claimed == 1, "one of the two saved flags should be the owner's: " + tag.get("flags"));
		StructureEntry old = new StructureEntry();
		net.minecraft.nbt.CompoundTag oldTag = tag.copy();
		oldTag.remove("flags");
		old.readFromNBT(oldTag);
		check(!old.hasFlagRecord(), "an entry saved before the record loads with none");
		helper.succeed();
	}

	private static final BlockPos HALL = new BlockPos(4, 2, 12);

	private static StructureEntry capital(GameTestHelper helper) {
		floor(helper);
		BlockPos min = helper.absolutePos(new BlockPos(0, 2, 0));
		BlockPos max = helper.absolutePos(new BlockPos(15, 8, 15));
		StructureEntry town = new StructureEntry(new StructureBB(min, max), "EmpireWalledCity", 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), town, false);
		net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer.putHall(helper.getLevel(), town, helper.absolutePos(HALL));
		check(town.getCapitalHallPos() != null, "setup: the capital has no hall");
		flag(helper, FLAG_B);
		helper.setBlock(CHEST, Blocks.CHEST);
		helper.getBlockEntity(CHEST).getPersistentData().putBoolean(EventHandler.GENERATED_INVENTORY_TAG, true);
		helper.setBlock(WALL, Blocks.STONE);
		return town;
	}

	private static String capitalState(GameTestHelper helper, StructureEntry town, Watching player) {
		return "hall holder " + town.getCapitalOwnerName() + ", chest locked " + chestLocked(helper, player) + ", dig slowed " + digSlowed(helper, player);
	}

	/* a capital with its hall unclaimed: protected against everyone, even with no flag claimed by anyone */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlagsCapital")
	public static void capitalHallUnclaimedProtects(GameTestHelper helper) {
		StructureEntry town = capital(helper);
		try {
			Watching player = new Watching(helper, "aw_pf_cap_free");
			check(chestLocked(helper, player) && digSlowed(helper, player), capitalState(helper, town, player));
		}
		finally {
			CapitalClaimGameTests.retire(town);
		}
		helper.succeed();
	}

	/* a capital whose hall the player's side holds: open to him without claiming its flags, still protected against others */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlagsCapital")
	public static void capitalHallHolderNeedsNoFlags(GameTestHelper helper) {
		StructureEntry town = capital(helper);
		try {
			Watching holder = new Watching(helper, "aw_pf_cap_holder");
			Watching stranger = new Watching(helper, "aw_pf_cap_stranger");
			town.setCapitalOwner(holder.getUUID(), holder.getGameProfile().getName());
			check(!chestLocked(helper, holder) && !digSlowed(helper, holder), "hall holder, flag unclaimed: " + capitalState(helper, town, holder));
			check(chestLocked(helper, stranger) && digSlowed(helper, stranger), "stranger: " + capitalState(helper, town, stranger));
		}
		finally {
			CapitalClaimGameTests.retire(town);
		}
		helper.succeed();
	}

	/* the hall holder's allies and friends (not teammates) keep the access the holder's flags gave them */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlagsCapitalAlly")
	public static void capitalHallHolderFriendOpens(GameTestHelper helper) {
		Watching holder = new Watching(helper, "aw_pf_cap_h2");
		Watching friend = new Watching(helper, "aw_pf_cap_friend");
		Watching stranger = new Watching(helper, "aw_pf_cap_s2");
		net.shadowmage.ancientwarfare.core.owner.ITeamViewer viewer = CapitalClaimGameTests.stub(java.util.Set.of(holder.getUUID()), java.util.Set.of(friend.getUUID()));
		net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry.registerTeamViewer(viewer);
		StructureEntry town = capital(helper);
		try {
			town.setCapitalOwner(holder.getUUID(), holder.getGameProfile().getName());
			check(!chestLocked(helper, friend) && !digSlowed(helper, friend), "friend of the hall holder: " + capitalState(helper, town, friend));
			check(friend.bar.isEmpty(), "friend of the hall holder got a line: " + friend.lastBar());
			check(chestLocked(helper, stranger) && digSlowed(helper, stranger), "stranger: " + capitalState(helper, town, stranger));
		}
		finally {
			net.shadowmage.ancientwarfare.core.owner.TeamViewerRegistry.unregisterTeamViewer(viewer);
			CapitalClaimGameTests.retire(town);
		}
		helper.succeed();
	}

	/*
	 * flags claimed before the town had its hall, the hall then given to another holder: the claimer keeps the town
	 * while he holds every flag of it, and loses it when one flag is not his
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlagsCapital")
	public static void capitalFlagClaimerKeepsTownWithEveryFlag(GameTestHelper helper) {
		floor(helper);
		BlockPos min = helper.absolutePos(new BlockPos(0, 2, 0));
		BlockPos max = helper.absolutePos(new BlockPos(15, 8, 15));
		StructureEntry town = new StructureEntry(new StructureBB(min, max), "EmpireWalledCity", 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(helper.getLevel()).setGeneratedAt(helper.getLevel(), min.getX(), min.getZ(), town, false);
		try {
			Watching claimer = new Watching(helper, "aw_pf_cap_claimer");
			Watching holder = new Watching(helper, "aw_pf_cap_h3");
			Watching stranger = new Watching(helper, "aw_pf_cap_s3");
			TileProtectionFlag a = flag(helper, FLAG_A);
			TileProtectionFlag b = flag(helper, FLAG_B);
			a.onActivatedBy(claimer);
			b.onActivatedBy(claimer);
			check(a.isPlayerOwned() && b.isPlayerOwned(), "setup: the claimer should hold both flags before the hall");
			helper.setBlock(CHEST, Blocks.CHEST);
			helper.getBlockEntity(CHEST).getPersistentData().putBoolean(EventHandler.GENERATED_INVENTORY_TAG, true);
			helper.setBlock(WALL, Blocks.STONE);
			town.setCapitalOwner(holder.getUUID(), holder.getGameProfile().getName());
			net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer.putHall(helper.getLevel(), town, helper.absolutePos(HALL));
			check(!chestLocked(helper, claimer) && !digSlowed(helper, claimer), "claimer of every flag: " + capitalState(helper, town, claimer));
			check(!chestLocked(helper, holder) && !digSlowed(helper, holder), "hall holder: " + capitalState(helper, town, holder));
			check(chestLocked(helper, stranger) && digSlowed(helper, stranger), "stranger: " + capitalState(helper, town, stranger));
			flag(helper, new BlockPos(11, 2, 4));
			check(chestLocked(helper, claimer) && digSlowed(helper, claimer), "claimer, one flag not his: " + capitalState(helper, town, claimer));
			check(!chestLocked(helper, holder), "hall holder after a new flag: " + capitalState(helper, town, holder));
		}
		finally {
			CapitalClaimGameTests.retire(town);
		}
		helper.succeed();
	}

	/* an entry without a flag record (an older world before its flags loaded): the flags in the loaded chunks decide */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void withoutRecordTheLoadedFlagsDecide(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_norecord");
		Watching owner = new Watching(helper, "aw_pf_norecord_owner");
		Watching stranger = new Watching(helper, "aw_pf_norecord_stranger");
		t.a().onActivatedBy(owner);
		dropRecord(t.entry());
		check(!t.entry().hasFlagRecord(), "setup: the record should be empty");
		check(chestLocked(helper, owner) && digSlowed(helper, owner), "flag B unclaimed, no record: " + state(helper, t, owner));
		t.b().onActivatedBy(owner);
		dropRecord(t.entry());
		check(!chestLocked(helper, owner) && !digSlowed(helper, owner), "both claimed, no record: " + state(helper, t, owner));
		check(chestLocked(helper, stranger) && digSlowed(helper, stranger), "stranger, no record: " + state(helper, t, stranger));
		helper.succeed();
	}

	private static void dropRecord(StructureEntry e) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		e.writeToNBT(tag);
		tag.remove("flags");
		e.readFromNBT(tag);
	}

	/*
	 * Each way a capital gets its hall or holder sends the entry: the client's copy then gives the same answers as the
	 * server for the hall holder and a stranger.
	 */
	@GameTest(template = TEMPLATE, timeoutTicks = 60, batch = "protectionFlagsSync")
	public static void hallPathsSendTheEntry(GameTestHelper helper) {
		floor(helper);
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		BlockPos min = helper.absolutePos(new BlockPos(0, 2, 0));
		BlockPos max = helper.absolutePos(new BlockPos(15, 8, 15));
		StructureEntry town = new StructureEntry(new StructureBB(min, max), "EmpireWalledCity", 300, min.getX() >> 4, min.getZ() >> 4);
		StructureMap.get(level).setGeneratedAt(level, min.getX(), min.getZ(), town, false);
		Watching holder = new Watching(helper, "aw_pf_sync_holder");
		Watching stranger = new Watching(helper, "aw_pf_sync_stranger");
		java.util.List<StructureEntry> sent = new java.util.ArrayList<>();
		java.util.List<String> problems = new java.util.ArrayList<>();
		try {
			flag(helper, FLAG_B).onActivatedBy(holder);
			check(town.getConquered() && town.getCapitalHallPos() == null, "setup: conquered through its flag, no hall yet");
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.allSentForTests = pkt -> {
				if (pkt instanceof net.shadowmage.ancientwarfare.structure.network.PacketStructureEntry p && p.getEntry().getBB().min.equals(town.getBB().min)) {
					sent.add(p.getEntry());
				}
			};
			String[] paths = {"ensureHall (old world, hall claimed for the flag holder)", "putHall", "CommandCapital.placeAt"};
			for (int i = 0; i < paths.length; i++) {
				sent.clear();
				boolean done = switch (i) {
					case 0 -> net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer.ensureHall(level, town);
					case 1 -> {
						net.shadowmage.ancientwarfare.structure.town.CapitalHallPlacer.putHall(level, town, helper.absolutePos(HALL));
						yield true;
					}
					default -> net.shadowmage.ancientwarfare.structure.command.CommandCapital.placeAt(level, helper.absolutePos(new BlockPos(12, 2, 4))).ok();
				};
				if (!done) {
					problems.add(paths[i] + ": no hall placed");
					continue;
				}
				if (sent.isEmpty()) {
					problems.add(paths[i] + ": no entry sent");
					continue;
				}
				StructureEntry client = sent.get(sent.size() - 1);
				if (!java.util.Objects.equals(client.getCapitalHallPos(), town.getCapitalHallPos()) || !java.util.Objects.equals(client.getCapitalOwner(), town.getCapitalOwner())) {
					problems.add(paths[i] + ": client hall " + client.getCapitalHallPos() + " holder " + client.getCapitalOwner() + ", server " + town.getCapitalHallPos() + " " + town.getCapitalOwner());
				}
				for (Watching p : java.util.List.of(holder, stranger)) {
					boolean server = net.shadowmage.ancientwarfare.structure.StructureHooks.protectsAgainst(level, town, p);
					boolean clientSide = net.shadowmage.ancientwarfare.structure.StructureHooks.protectsAgainst(level, client, p);
					if (server != clientSide || net.shadowmage.ancientwarfare.structure.StructureHooks.hasProtection(level, town) != net.shadowmage.ancientwarfare.structure.StructureHooks.hasProtection(level, client)) {
						problems.add(paths[i] + ": " + p.getGameProfile().getName() + " server protects " + server + ", client " + clientSide);
					}
				}
			}
			check(holder.getUUID().equals(town.getCapitalOwner()), "ensureHall should give the hall to the flag holder, got " + town.getCapitalOwnerName());
		}
		finally {
			net.shadowmage.ancientwarfare.core.network.NetworkHandler.allSentForTests = null;
			CapitalClaimGameTests.retire(town);
		}
		check(problems.isEmpty(), String.join("; ", problems));
		helper.succeed();
	}

	/* the server tells a player kept out of a locked container how to get in: flags left, or the capital hall */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void lockedClickSaysFlagsLeft(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_msg");
		Watching owner = new Watching(helper, "aw_pf_msg_owner");
		Watching stranger = new Watching(helper, "aw_pf_msg_stranger");
		t.a().onActivatedBy(owner);
		owner.bar.clear();
		check(chestLocked(helper, owner), "setup: locked for the owner");
		check(owner.lastBar().equals("gui.ancientwarfarenpc.locked_claim_flags(1)"), "owner, one flag left: '" + owner.lastBar() + "'");
		check(owner.lastFallbacks().equals("Claim every flag of this place to open this. %s left."), "fallback: '" + owner.lastFallbacks() + "'");
		check(chestLocked(helper, stranger), "setup: locked for the stranger");
		check(stranger.lastBar().equals("gui.ancientwarfarenpc.locked_claim_flags(2)"), "stranger, two flags left: '" + stranger.lastBar() + "'");
		helper.succeed();
	}

	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlagsCapital")
	public static void lockedClickInCapitalSaysHall(GameTestHelper helper) {
		StructureEntry town = capital(helper);
		try {
			Watching player = new Watching(helper, "aw_pf_msg_cap");
			check(chestLocked(helper, player), "setup: locked");
			check(player.lastBar().equals("gui.ancientwarfarenpc.locked_claim_hall()"), "capital with its hall: '" + player.lastBar() + "'");
			check(player.lastFallbacks().equals("Claim this town at its capital hall to open this."), "fallback: '" + player.lastFallbacks() + "'");
			//held by someone not friendly to him: the line names the holder instead of asking him to claim the hall
			Watching holder = new Watching(helper, "aw_pf_msg_cap_holder");
			town.setCapitalOwner(holder.getUUID(), holder.getGameProfile().getName());
			player.bar.clear();
			check(chestLocked(helper, player), "held by a stranger: locked");
			check(player.lastBar().equals("guistrings.capital.taken(aw_pf_msg_cap_holder)") && player.lastFallbacks().equals("This capital belongs to %s."),
					"held by a stranger: '" + player.lastBar() + "' fallback '" + player.lastFallbacks() + "'");
			//the holder himself (and anyone friendly to him) is let in: no line
			holder.bar.clear();
			check(!chestLocked(helper, holder) && holder.bar.isEmpty(), "holder: locked " + chestLocked(helper, holder) + ", lines " + holder.bar);
		}
		finally {
			CapitalClaimGameTests.retire(town);
		}
		helper.succeed();
	}

	/* claiming a flag conquers the place and says how many flags are left before its chests open */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void flagClaimSaysFlagsLeft(GameTestHelper helper) {
		Town t = town(helper, "aw_pf_claimmsg");
		Watching owner = new Watching(helper, "aw_pf_claimmsg_owner");
		t.a().onActivatedBy(owner);
		String first = owner.lastBar();
		t.b().onActivatedBy(owner);
		String second = owner.lastBar();
		String firstFallbacks = owner.bar.size() >= 2 ? fallbacks(owner.bar.get(owner.bar.size() - 2)) : "";
		check(first.equals("gui.ancientwarfarestructure.structure_conquered(aw_pf_claimmsg) gui.ancientwarfarestructure.flags_left(1)"), "first of two flags: '" + first + "'");
		check(firstFallbacks.endsWith("|. Flags left before its chests open: %s"), "appended part fallback: '" + firstFallbacks + "'");
		check(second.equals("gui.ancientwarfarestructure.structure_conquered(aw_pf_claimmsg)"), "last flag: '" + second + "'");
		helper.succeed();
	}

	/* the claim line uses the spaced display name, "CovenPumpkinCrypt" -> "Coven Pumpkin Crypt" */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void flagClaimNamesStructureWithSpaces(GameTestHelper helper) {
		Town t = town(helper, "AwPfSpacedCrypt");
		Watching owner = new Watching(helper, "aw_pf_spaced_owner");
		t.a().onActivatedBy(owner);
		t.b().onActivatedBy(owner);
		String last = owner.lastBar();
		check(last.equals("gui.ancientwarfarestructure.structure_conquered(Aw Pf Spaced Crypt)"), "spaced name: '" + last + "'");
		helper.succeed();
	}

	/* a flag in no structure: the click says there is nothing to conquer instead of nothing */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void flagInNoStructureSaysSo(GameTestHelper helper) {
		floor(helper);
		TileProtectionFlag a = flag(helper, FLAG_A);
		Watching player = new Watching(helper, "aw_pf_nostruct");
		a.onActivatedBy(player);
		check(player.lastBar().equals("gui.ancientwarfarestructure.flag_no_structure()"), "no structure: '" + player.lastBar() + "'");
		check(!a.isPlayerOwned(), "the flag was taken");
		helper.succeed();
	}

	/* a box reaching into chunks that are not loaded is refused with a line, not silently */
	@GameTest(template = TEMPLATE, timeoutTicks = 40, batch = "protectionFlags")
	public static void claimWithUnloadedPartSaysSo(GameTestHelper helper) {
		BlockPos min = helper.absolutePos(new BlockPos(2, 2, 2));
		StructureBB far = new StructureBB(min, min.offset(0, 0, 4000));
		check(!helper.getLevel().isLoaded(min.offset(0, 0, 4000)), "setup: the far end is loaded");
		Watching player = new Watching(helper, "aw_pf_unloaded");
		boolean conquered = net.shadowmage.ancientwarfare.structure.util.ConquerHelper.checkBBConquered(player, far);
		check(!conquered, "a box with an unloaded part counted as clear");
		check(player.lastBar().equals("gui.ancientwarfarestructure.structure_not_loaded()"), "not loaded: '" + player.lastBar() + "'");
		helper.succeed();
	}
}
