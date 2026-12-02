package net.shadowmage.ancientwarfare.npc.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.npc.config.AWNPCStatics;
import net.shadowmage.ancientwarfare.npc.entity.NpcCombat;
import net.shadowmage.ancientwarfare.npc.entity.NpcRecruits;
import net.shadowmage.ancientwarfare.npc.recruit.HexAbility;
import net.shadowmage.ancientwarfare.npc.recruit.RecruitAbilities;
import net.shadowmage.ancientwarfare.npc.recruit.SatchelAbility;
import net.shadowmage.ancientwarfare.npc.recruit.SatchelBlast;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;
import net.shadowmage.ancientwarfare.npc.ai.owned.NpcAIRecruitAbility;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.blastBlocks;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.check;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.clear;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.mob;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.npc;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.owner;
import static net.shadowmage.ancientwarfare.npc.gametest.RecruitThrowGameTests.setAsideOtherHalls;

/*
 * When recruit abilities stay quiet: capital recruits switched off, a player target while PvP is off, and the satchel
 * never breaking a block that would blow up by itself (TNT).
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecruitAbilityRulesGameTests {
	private static final String TEMPLATE = "npc_empty";

	/* a block class that reacts to a blast (never built: only its class is read) */
	private static class BlastReactingBlock extends Block {
		BlastReactingBlock(Properties p) {
			super(p);
		}

		@Override
		public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
			super.onBlockExploded(state, level, pos, explosion);
		}
	}

	/* with capital_recruits_enabled off, a recruit has no ability: nothing fires and the screen has no ability line */
	@GameTest(template = TEMPLATE, batch = "recruit_ability_rules_recruits_off")
	public static void abilitiesOffWithRecruitsOff(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat wizard = npc(helper, "archer", NpcRecruits.WIZARD, owner("rules_off"), 2.5, 2.5, spawned);
		wizard.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		Mob target = mob(helper, EntityType.VINDICATOR, 8.5, 2.5, spawned);
		wizard.setTarget(target);
		boolean old = AWNPCStatics.capitalRecruitsEnabled;
		try {
			AWNPCStatics.capitalRecruitsEnabled = true;
			check(wizard.recruitAbilityGoal().ready() == HexAbility.INSTANCE, "the Wizard does not throw with recruits on");
			AWNPCStatics.capitalRecruitsEnabled = false;
			check(NpcAIRecruitAbility.abilityOf(wizard).isEmpty(), "the Wizard has an ability with recruits off");
			check(wizard.recruitAbilityGoal().ready() == null, "the Wizard throws with recruits off");
			check(RecruitAbilities.screenLine(wizard, 0, false) == null, "an ability line with recruits off");
			AWNPCStatics.capitalRecruitsEnabled = true;
			check(wizard.recruitAbilityGoal().ready() == HexAbility.INSTANCE, "the Wizard does not throw once recruits are on again");
		}
		finally {
			AWNPCStatics.capitalRecruitsEnabled = old;
		}
		clear(spawned);
		helper.succeed();
	}

	/* the NPC screen's ability data comes from the server: with capital recruits off there it says off, whatever the client's config */
	@GameTest(template = TEMPLATE, batch = "recruit_ability_rules_screen_data")
	public static void abilityLineFollowsTheServer(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat wizard = npc(helper, "archer", NpcRecruits.WIZARD, owner("rules_data"), 2.5, 2.5, spawned);
		NpcCombat plain = npc(helper, "soldier", "", owner("rules_data"), 4.5, 2.5, spawned);
		boolean old = AWNPCStatics.capitalRecruitsEnabled;
		try {
			AWNPCStatics.capitalRecruitsEnabled = true;
			net.minecraft.nbt.CompoundTag on = net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.abilityData(wizard);
			check(on != null && on.getString("abilityId").equals("hex") && !on.getBoolean("abilityOff"), "recruits on: " + on);
			//the NPC's own AI switch off: the line says off too, as the ability does not fire
			wizard.setIsAIEnabled(false);
			net.minecraft.nbt.CompoundTag aiOff = net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.abilityData(wizard);
			check(aiOff != null && aiOff.getBoolean("abilityOff"), "AI switched off: " + aiOff);
			wizard.setIsAIEnabled(true);
			AWNPCStatics.capitalRecruitsEnabled = false;
			net.minecraft.nbt.CompoundTag off = net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.abilityData(wizard);
			check(off != null && off.getString("abilityId").equals("hex") && off.getBoolean("abilityOff"), "recruits off on the server: " + off);
			//the client shows what it was sent: off, though its own config may say on
			AWNPCStatics.capitalRecruitsEnabled = true;
			net.minecraft.network.chat.Component line = RecruitAbilities.screenLine(off.getString("abilityId"), off.getInt("abilityTicks"), off.getBoolean("abilityOff"));
			check(line != null && line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
					&& t.getKey().equals("guistrings.npc.inv.s.ability_off"), "line from the server's data: " + line);
			net.minecraft.nbt.CompoundTag none = net.shadowmage.ancientwarfare.npc.container.ContainerNpcInventory.abilityData(plain);
			check(none != null && none.getString("abilityId").isEmpty(), "an NPC without a unit: " + none);
			check(RecruitAbilities.screenLine(none.getString("abilityId"), 0, none.getBoolean("abilityOff")) == null, "a line for an NPC without a unit");
		}
		finally {
			AWNPCStatics.capitalRecruitsEnabled = old;
		}
		clear(spawned);
		helper.succeed();
	}

	/* a Sapper with a solid wall between it and the target does not throw into the wall; with the wall gone it does */
	@GameTest(template = TEMPLATE)
	public static void noSatchelThroughAWall(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, owner("rules_wall"), 1.5, 1.5, spawned);
		Mob target = mob(helper, EntityType.VINDICATOR, 1.5, 10.5, spawned);
		sapper.setTarget(target);
		for (int x = 0; x <= 3; x++) {
			for (int y = 0; y <= 4; y++) {
				helper.setBlock(new BlockPos(x, y, 5), Blocks.STONE);
			}
		}
		sapper.getSensing().tick(); //line-of-sight answers are kept per tick: start fresh
		check(sapper.recruitAbilityGoal().ready() == null, "the Sapper throws into a wall");
		for (int x = 0; x <= 3; x++) {
			for (int y = 0; y <= 4; y++) {
				helper.setBlock(new BlockPos(x, y, 5), Blocks.AIR);
			}
		}
		sapper.getSensing().tick();
		check(sapper.recruitAbilityGoal().ready() == SatchelAbility.INSTANCE, "the Sapper does not throw with the wall gone");
		clear(spawned);
		helper.succeed();
	}

	/* a stranger player as the target: Wizard and Sapper throw with PvP on, not with PvP off (the cooldown is kept) */
	@GameTest(template = TEMPLATE, batch = "recruit_ability_rules_pvp")
	public static void noThrowAtPlayersWithPvpOff(GameTestHelper helper) {
		List<Entity> spawned = new ArrayList<>();
		NpcCombat wizard = npc(helper, "archer", NpcRecruits.WIZARD, owner("rules_pvp"), 2.5, 2.5, spawned);
		wizard.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		NpcCombat sapper = npc(helper, "soldier", NpcRecruits.SAPPER, owner("rules_pvp"), 2.5, 1.5, spawned);
		String name = "aw_rules_pvp";
		ServerPlayer stranger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
				new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
		net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(10.5, 0, 2.5));
		stranger.moveTo(at.x, at.y, at.z, 0F, 0F);
		stranger.setHealth(stranger.getMaxHealth());
		stranger.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		wizard.setTarget(stranger);
		sapper.setTarget(stranger);
		MinecraftServer server = helper.getLevel().getServer();
		boolean old = server.isPvpAllowed();
		try {
			server.setPvpAllowed(true);
			check(wizard.recruitAbilityGoal().ready() == HexAbility.INSTANCE, "the Wizard does not throw at a stranger with PvP on");
			check(sapper.recruitAbilityGoal().ready() == SatchelAbility.INSTANCE, "the Sapper does not throw at a stranger with PvP on");
			server.setPvpAllowed(false);
			check(wizard.recruitAbilityGoal().ready() == null, "the Wizard throws at a player with PvP off");
			check(sapper.recruitAbilityGoal().ready() == null, "the Sapper throws at a player with PvP off");
			//a mob target is unaffected by the PvP switch
			Mob mob = mob(helper, EntityType.VINDICATOR, 10.5, 3.5, spawned);
			wizard.setTarget(mob);
			check(wizard.recruitAbilityGoal().ready() == HexAbility.INSTANCE, "the Wizard does not throw at a mob with PvP off");
		}
		finally {
			server.setPvpAllowed(old);
		}
		clear(spawned);
		helper.succeed();
	}

	/* blocks that blow up by themselves are left standing; plain blocks beside them still break */
	@GameTest(template = TEMPLATE, batch = "recruit_ability_rules_satchel_tnt")
	public static void satchelLeavesTntStanding(GameTestHelper helper) {
		check(SatchelBlast.explosive(Blocks.TNT.defaultBlockState()), "TNT is not explosive");
		for (Block plain : List.of(Blocks.STONE, Blocks.GLASS, Blocks.RED_BED, Blocks.RESPAWN_ANCHOR, Blocks.OAK_DOOR, Blocks.STONE_BUTTON, Blocks.CANDLE)) {
			check(!SatchelBlast.explosive(plain.defaultBlockState()), plain + " counted as explosive");
		}
		check(SatchelBlast.reactsToBlast(BlastReactingBlock.class), "a block overriding onBlockExploded does not count");
		check(!SatchelBlast.reactsToBlast(Block.class), "a plain block counts as reacting to a blast");
		List<Entity> spawned = new ArrayList<>();
		BlockPos at = new BlockPos(8, 0, 8);
		helper.setBlock(at.east(), Blocks.GLASS);
		helper.setBlock(at.west(), Blocks.TNT);
		helper.setBlock(at.south(), Blocks.TNT);
		List<TileTownHall> aside = setAsideOtherHalls(helper, at);
		List<String> changed;
		try {
			changed = blastBlocks(helper, at, true, false, true, spawned);
		}
		finally {
			aside.forEach(net.shadowmage.ancientwarfare.npc.borders.TownBorders::track);
		}
		check(helper.getBlockState(at.east()).isAir(), "the glass did not break: changed " + changed);
		check(helper.getBlockState(at.west()).is(Blocks.TNT) && helper.getBlockState(at.south()).is(Blocks.TNT), "the TNT broke: changed " + changed);
		AABB box = new AABB(helper.absolutePos(at)).inflate(6D);
		check(helper.getLevel().getEntitiesOfClass(PrimedTnt.class, box).isEmpty(), "primed TNT after the blast");
		helper.runAfterDelay(5, () -> {
			check(helper.getLevel().getEntitiesOfClass(PrimedTnt.class, box).isEmpty(), "primed TNT 5 ticks after the blast");
			clear(spawned);
			helper.succeed();
		});
	}
}
