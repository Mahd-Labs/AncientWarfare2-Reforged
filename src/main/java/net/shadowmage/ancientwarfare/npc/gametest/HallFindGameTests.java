package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.gametest.GameTestSupport;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.gamedata.FindGlow;
import net.shadowmage.ancientwarfare.npc.gamedata.HallFind;
import net.shadowmage.ancientwarfare.npc.init.AWNPCBlocks;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/*
 * The town hall's NPCs tab, the server side (HallFind, as ContainerTownHall calls it): the list of this hall's NPCs the
 * asker may command, the Find click's checks and rates, and that the server's NPC never glows for a Find.
 * Each test sets up and asks in one call, so the hall's area broadcast cannot move an NPC to another hall in between.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class HallFindGameTests {
	private static final String TEMPLATE = "npc_empty";
	private static final BlockPos HALL = new BlockPos(2, 2, 2);

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(message);
		}
	}

	private static ServerPlayer player(GameTestHelper helper, String name) {
		ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
		BlockPos at = helper.absolutePos(HALL.east());
		p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		return p;
	}

	private static TileTownHall hall(GameTestHelper helper, ServerPlayer owner) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		helper.setBlock(HALL, AWNPCBlocks.TOWN_HALL.get());
		TileTownHall hall = helper.getBlockEntity(HALL);
		hall.setOwner(owner);
		return hall;
	}

	/* a NoAI NPC at rel (x, 2, z), owned by owner, of the hall at hallPos (absolute) */
	private static NpcPlayerOwned npc(GameTestHelper helper, String sub, ServerPlayer owner, BlockPos hallPos, int x, int z, List<NpcPlayerOwned> made) {
		NpcPlayerOwned npc = (NpcPlayerOwned) GameTestSupport.createNpcWithStarterGear(helper.getLevel(), "combat", sub, "");
		check(npc != null, "no combat." + sub);
		npc.setOwner(owner);
		npc.setFoodRemaining(6000);
		npc.setNoAi(true);
		BlockPos at = helper.absolutePos(new BlockPos(x, 2, z));
		npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		npc.handleTownHallBroadcast(hallPos);
		helper.getLevel().addFreshEntity(npc);
		made.add(npc);
		return npc;
	}

	private static void discard(List<NpcPlayerOwned> made) {
		made.forEach(NpcPlayerOwned::discard);
	}

	/* the Find answer's compound, or null for no answer */
	private static CompoundTag find(TileTownHall hall, ServerPlayer p, Tag value) {
		CompoundTag reply = HallFind.find(hall, p, value);
		return reply == null ? null : reply.getCompound("npcFound");
	}

	private static String result(CompoundTag answer) {
		return answer == null ? "no answer" : answer.getString("result");
	}

	private record Scene(TileTownHall hall, ServerPlayer owner, NpcPlayerOwned soldier, NpcPlayerOwned medic, NpcPlayerOwned otherHall,
			NpcPlayerOwned otherOwner, List<NpcPlayerOwned> made) {}

	/* the owner's soldier 10 blocks from the hall, medic 5 off; the owner's NPC of another hall; another owner's NPC of this hall */
	private static Scene scene(GameTestHelper helper, String ownerName) {
		ServerPlayer owner = player(helper, ownerName);
		ServerPlayer stranger = player(helper, ownerName + "_other");
		TileTownHall hall = hall(helper, owner);
		BlockPos hallPos = helper.absolutePos(HALL);
		List<NpcPlayerOwned> made = new ArrayList<>();
		NpcPlayerOwned soldier = npc(helper, "soldier", owner, hallPos, 2, 12, made);
		NpcPlayerOwned medic = npc(helper, "medic", owner, hallPos, 7, 2, made);
		NpcPlayerOwned otherHall = npc(helper, "medic", owner, hallPos.offset(0, 0, 200), 4, 4, made);
		NpcPlayerOwned otherOwner = npc(helper, "medic", stranger, hallPos, 6, 6, made);
		return new Scene(hall, owner, soldier, medic, otherHall, otherOwner, made);
	}

	/* G1: the owner's two NPCs of this hall, medic before soldier (type, then distance), their block positions, no item data */
	@GameTest(template = TEMPLATE)
	public static void hallFindListsOwnNpcsOfThisHall(GameTestHelper helper) {
		Scene s = scene(helper, "aw_find_list");
		try {
			CompoundTag reply = HallFind.list(new HallFind.Asks(), s.hall(), s.owner());
			check(reply != null, "no answer to npcList");
			ListTag rows = reply.getList("npcRows", Tag.TAG_COMPOUND);
			check(rows.size() == 2, "rows: " + rows.size() + " (want 2) " + rows);
			check(reply.getInt("npcCut") == 0, "npcCut " + reply.getInt("npcCut"));
			NpcPlayerOwned[] want = {s.medic(), s.soldier()};
			for (int i = 0; i < 2; i++) {
				CompoundTag row = rows.getCompound(i);
				NpcPlayerOwned npc = want[i];
				check(NbtUtils.loadUUID(row.get("id")).equals(npc.getUUID()), "row " + i + " is not the " + npc.getNpcFullType() + ": " + row);
				BlockPos p = npc.blockPosition();
				check(row.getInt("x") == p.getX() && row.getInt("y") == p.getY() && row.getInt("z") == p.getZ(), "row " + i + " position " + row + " vs " + p);
				check(row.getString("type").equals(npc.getNpcType()) && row.getString("sub").equals(npc.getNpcSubType()) && row.getString("fac").isEmpty()
						&& row.getString("name").isEmpty(), "row " + i + " words " + row);
				check(!row.contains("stack") && row.getAllKeys().size() == 8, "row " + i + " carries more than id, name, type, sub, fac, x, y, z: " + row.getAllKeys());
			}
		} finally {
			discard(s.made());
		}
		helper.succeed();
	}

	/* G2: Find on the medic answers found with its block position */
	@GameTest(template = TEMPLATE)
	public static void hallFindFindsTheMedic(GameTestHelper helper) {
		Scene s = scene(helper, "aw_find_found");
		try {
			CompoundTag answer = find(s.hall(), s.owner(), NbtUtils.createUUID(s.medic().getUUID()));
			check(HallFind.FOUND.equals(result(answer)), "Find on the medic: " + result(answer));
			BlockPos p = s.medic().blockPosition();
			check(answer.getInt("x") == p.getX() && answer.getInt("y") == p.getY() && answer.getInt("z") == p.getZ(), "found at " + answer + " vs " + p);
			check(NbtUtils.loadUUID(answer.get("id")).equals(s.medic().getUUID()), "answer id " + answer);
		} finally {
			discard(s.made());
		}
		helper.succeed();
	}

	/* G3: spoofed ids: a string no answer, random and zombie gone, the other owner's NPC denied (one Find per player, so the
	 * rate does not answer first; a string is not counted as a Find) */
	@GameTest(template = TEMPLATE)
	public static void hallFindRefusesSpoofedIds(GameTestHelper helper) {
		Scene s = scene(helper, "aw_find_spoof");
		Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
		BlockPos z = helper.absolutePos(new BlockPos(10, 2, 10));
		zombie.moveTo(z.getX() + 0.5, z.getY(), z.getZ() + 0.5, 0, 0);
		zombie.setNoAi(true);
		helper.getLevel().addFreshEntity(zombie);
		try {
			check(HallFind.find(s.hall(), s.owner(), StringTag.valueOf(s.medic().getUUID().toString())) == null, "a string got an answer");
			String random = result(find(s.hall(), player(helper, "aw_find_spoof_a"), NbtUtils.createUUID(UUID.randomUUID())));
			check(HallFind.GONE.equals(random), "random id: " + random);
			String mob = result(find(s.hall(), player(helper, "aw_find_spoof_b"), NbtUtils.createUUID(zombie.getUUID())));
			check(HallFind.GONE.equals(mob), "zombie: " + mob);
			String other = result(find(s.hall(), s.owner(), NbtUtils.createUUID(s.otherOwner().getUUID())));
			check(HallFind.DENIED.equals(other), "the other owner's NPC: " + other);
		} finally {
			discard(s.made());
			zombie.discard();
		}
		helper.succeed();
	}

	/* G3: the owner's own NPC of another hall: denied */
	@GameTest(template = TEMPLATE)
	public static void hallFindRefusesOwnNpcOfAnotherHall(GameTestHelper helper) {
		Scene s = scene(helper, "aw_find_hall2");
		try {
			String otherHall = result(find(s.hall(), s.owner(), NbtUtils.createUUID(s.otherHall().getUUID())));
			check(HallFind.DENIED.equals(otherHall), "our NPC of the other hall: " + otherHall);
		} finally {
			discard(s.made());
		}
		helper.succeed();
	}

	/* G4: two Finds in the same tick: the second waits; two lists from one screen in the same tick: one answer */
	@GameTest(template = TEMPLATE)
	public static void hallFindRates(GameTestHelper helper) {
		Scene s = scene(helper, "aw_find_rate");
		try {
			String first = result(find(s.hall(), s.owner(), NbtUtils.createUUID(s.medic().getUUID())));
			String second = result(find(s.hall(), s.owner(), NbtUtils.createUUID(s.soldier().getUUID())));
			check(HallFind.FOUND.equals(first) && HallFind.WAIT.equals(second), "two Finds: " + first + ", " + second + " (want found, wait)");
			HallFind.Asks asks = new HallFind.Asks();
			CompoundTag a = HallFind.list(asks, s.hall(), s.owner());
			CompoundTag b = HallFind.list(asks, s.hall(), s.owner());
			check(a != null && b == null, "two lists: " + (a != null) + ", " + (b != null) + " (want one answer)");
		} finally {
			discard(s.made());
		}
		helper.succeed();
	}

	/* G6: a Find changes nothing on the server's NPC: no Glowing effect, not glowing; FindGlow set on the server: still not */
	@GameTest(template = TEMPLATE)
	public static void hallFindServerStaysVanilla(GameTestHelper helper) {
		Scene s = scene(helper, "aw_find_glow");
		try {
			NpcPlayerOwned medic = s.medic();
			String r = result(find(s.hall(), s.owner(), NbtUtils.createUUID(medic.getUUID())));
			check(HallFind.FOUND.equals(r), "Find: " + r);
			check(!medic.hasEffect(MobEffects.GLOWING) && !medic.isCurrentlyGlowing(), "the server's medic glows after a Find");
			long now = helper.getLevel().getGameTime();
			FindGlow.set(medic.getUUID(), now + FindGlow.FIND_TICKS);
			check(FindGlow.glows(medic.getUUID(), now) && !FindGlow.glows(medic.getUUID(), now + FindGlow.FIND_TICKS)
					&& !FindGlow.glows(s.soldier().getUUID(), now), "FindGlow's own answer");
			check(!medic.isCurrentlyGlowing(), "the server's medic glows with FindGlow set");
		} finally {
			FindGlow.clear();
			discard(s.made());
		}
		helper.succeed();
	}

	/* G7: 205 NPCs of this hall: 200 rows and npcCut 5 */
	@GameTest(template = TEMPLATE, batch = "hallFindCap")
	public static void hallFindCapsTheList(GameTestHelper helper) {
		ServerPlayer owner = player(helper, "aw_find_cap");
		TileTownHall hall = hall(helper, owner);
		BlockPos hallPos = helper.absolutePos(HALL);
		List<NpcPlayerOwned> made = new ArrayList<>();
		try {
			for (int i = 0; i < 205; i++) {
				npc(helper, "medic", owner, hallPos, 1 + i % 14, 4 + (i / 14) % 11, made);
			}
			CompoundTag reply = HallFind.list(new HallFind.Asks(), hall, owner);
			check(reply != null, "no answer to npcList");
			int rows = reply.getList("npcRows", Tag.TAG_COMPOUND).size();
			check(rows == 200 && reply.getInt("npcCut") == 5, "rows " + rows + " cut " + reply.getInt("npcCut") + " (want 200, 5)");
		} finally {
			discard(made);
		}
		helper.succeed();
	}
}
