package net.shadowmage.ancientwarfare.npc.container;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.shadowmage.ancientwarfare.core.container.ContainerTileBase;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall;
import net.shadowmage.ancientwarfare.npc.tile.TileTownHall.NpcDeathEntry;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

public class ContainerTownHall extends ContainerTileBase<TileTownHall> {

	List<NpcDeathEntry> deathList = new ArrayList<>();
	/* client: the hall owner's reach, the range stepper's top (from the town hall data), -1 until received */
	public int maxRange = -1;
	/* client: 0 the reach is fixed by the server, 1 conquests raise it, 2 it is at its highest */
	public int reachNote;
	/* client: the server's conquest_reach_per_claim */
	public int reachStep;
	/* client: the population numbers of the town hall's owner (popCap -1 until received) */
	public int popCount;
	public int popCap = -1;
	public int conquests;
	public boolean conquestOn = true;
	/* client: the structures tab's rows and the server's radius (-1 until received); off = conquest not available */
	public List<net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.Row> scoutRows = new ArrayList<>();
	public int scoutRadius = -1;
	public boolean scoutOff;
	//the last recruit quote from the server (CapitalRecruit.quote, plus "result": done / dropped / ""); empty until asked
	public CompoundTag recruitQuote = new CompoundTag();
	/* client: the last click's result ("done" / "dropped") and until when the strip shows it (milliseconds) */
	public String recruitResult = "";
	public long recruitResultUntil;
	/* client: a click was sent and its answer has not come yet (milliseconds until the button is offered again anyway) */
	public long recruitPendingUntil;
	/* the Recruit tab is open: it hides the hall's food slots and keeps the player's; set on the client by the screen and
	 * sent to the server (setRecruitTab), where shift-click and double-click collect then leave the hall's slots alone */
	public boolean hallSlotsHidden;
	/* the showcase set the Recruit tab's quote: the screen asks the server for none */
	public boolean recruitForChecks;
	/* client: a capital hall's Capital tab data (null for a normal hall, or until received) */
	@javax.annotation.Nullable
	public net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag capital;
	/* the showcase set the Capital tab's data: the server's answer does not replace them */
	public boolean capitalForChecks;
	/* client: the NPCs tab's rows (HallFind.list), how many the server left out, and whether an answer came */
	public List<net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Row> npcRows = new ArrayList<>();
	public int npcCut;
	public boolean npcListed;
	/* client: Find clicks whose answer has not come yet (milliseconds until the button is offered again anyway) */
	private final java.util.Map<java.util.UUID, Long> findPending = new java.util.HashMap<>();
	/* client: the last Find's result (found / gone / denied / wait) and until when the strip shows it (milliseconds) */
	public String findResult = "";
	public long findResultUntil;
	/* the showcase set the NPCs tab's rows: the screen asks the server for none */
	public boolean npcsForChecks;
	/* server: when this screen's last list was answered */
	private final net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Asks npcAsks = new net.shadowmage.ancientwarfare.npc.gamedata.HallFind.Asks();

	public ContainerTownHall(Player player, int x, int y, int z) {
		super(player, x, y, z);
		int xPos, yPos;
		IItemHandler handler = tileEntity.getInventory();
		for (int i = 0; i < handler.getSlots(); i++) {
			//relaid screen: under the "Food stock" heading, the player's slots as the crop farm
			xPos = (i % 9) * 18 + 16;
			yPos = (i / 9) * 18 + 78;
			addSlotToContainer(new SlotItemHandler(handler, i, xPos, yPos));
		}
		addPlayerSlots(16, 138, 4);
		if (!player.level().isClientSide) {
			deathList.addAll(tileEntity.getDeathList());
			tileEntity.addViewer(this);
		}
	}

	@Override
	public void handlePacketData(CompoundTag tag) {
		//capital recruits: "recruit" (a click, the unit word) and "recruitQuote" (the tab's request) are answered with a
		//"recruitQuote" compound; the client only keeps the last one (it decides nothing)
		//the Recruit tab opened or closed: on it a shift-click moves nothing into the hall's (hidden) slots, on both sides
		if (tag.contains("recruitTab")) {
			hallSlotsHidden = tag.getBoolean("recruitTab");
			return;
		}
		//the NPCs tab: "npcList" (ask for the rows) is answered with "npcRows"/"npcCut"; "npcFind" (a Find click) with "npcFound"
		if (tag.contains("npcList") || tag.contains("npcFind")) {
			if (!player.level().isClientSide) {
				CompoundTag reply = tag.contains("npcList") ? net.shadowmage.ancientwarfare.npc.gamedata.HallFind.list(npcAsks, tileEntity, player)
						: net.shadowmage.ancientwarfare.npc.gamedata.HallFind.find(tileEntity, player, tag.get("npcFind"));
				if (reply != null) {
					sendDataToClient(reply);
				}
			}
			return;
		}
		if (tag.contains("npcRows")) {
			if (player.level().isClientSide && !npcsForChecks) {
				npcRows = net.shadowmage.ancientwarfare.npc.gamedata.HallFind.readRows(tag);
				npcCut = tag.getInt("npcCut");
				npcListed = true;
				refreshGui();
			}
			return;
		}
		if (tag.contains("npcFound", Tag.TAG_COMPOUND)) {
			if (player.level().isClientSide) {
				onNpcFound(tag.getCompound("npcFound"));
			}
			return;
		}
		if (tag.contains("recruit") || tag.contains("recruitQuote")) {
			if (player.level().isClientSide) {
				if (tag.contains("recruitQuote", Tag.TAG_COMPOUND) && !recruitForChecks) {
					recruitQuote = tag.getCompound("recruitQuote");
					if (recruitQuote.getBoolean("click")) {
						//after a purchase the button stays grey a moment, so a double click buys once
						recruitPendingUntil = recruitQuote.getString("result").isEmpty() ? 0 : net.minecraft.Util.getMillis() + RECRUIT_REPEAT_MS;
					}
					if (!recruitQuote.getString("result").isEmpty()) {
						recruitResult = recruitQuote.getString("result");
						recruitResultUntil = net.minecraft.Util.getMillis() + RECRUIT_RESULT_MS;
					}
					refreshGui();
				}
			} else {
				String result = "";
				if (tag.contains("recruit")) {
					net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit.Result r = net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit.recruitClick(tileEntity, player, tag.getString("recruit"));
					//null: the second click of a double click, ignored
					result = r != null && r.refusal() == net.shadowmage.ancientwarfare.npc.gamedata.RecruitRefusal.NONE ? (r.dropped() ? "dropped" : "done") : "";
				}
				CompoundTag quote = net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit.quote(tileEntity, player);
				quote.putString("result", result);
				quote.putBoolean("click", tag.contains("recruit")); //the answer to a click (the client greys the button until it comes)
				CompoundTag reply = new CompoundTag();
				reply.put("recruitQuote", quote);
				sendDataToClient(reply);
			}
			return;
		}
		if (tag.contains("scout")) {
			//the structures tab's request: answered with the hall's (cached) list; changes nothing on the hall
			if (!player.level().isClientSide) {
				CompoundTag reply = new CompoundTag();
				writeScout(tileEntity, reply);
				sendDataToClient(reply);
			}
			return;
		}
		if (tag.contains("scoutList")) {
			readScout(tag);
			refreshGui();
			return;
		}
		if (tag.contains("deathList")) {
			deathList.clear();
			ListTag list = tag.getList("deathList", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				deathList.add(new NpcDeathEntry(list.getCompound(i)));
			}
			refreshGui();
		} else if (tag.contains("clear")) {
			tileEntity.clearDeathNotices();
		}

		if (player.level().isClientSide && tag.contains(net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.KEY) && !capitalForChecks) {
			capital = net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.read(tag);
			refreshGui();
		}

		//a capital hall's area is its town: a range from the client is ignored
		if (tag.contains("range") && (player.level().isClientSide || !isCapital())) {
			if (player.level().isClientSide) {
				//the value the server stored; only the server's maximum counts, so it is not capped here again
				tileEntity.setRangeFromServer(tag.getInt("range"));
				if (tag.contains("maxRange")) {
					maxRange = tag.getInt("maxRange");
					reachNote = tag.getInt("reachNote");
					reachStep = tag.getInt("reachStep");
				}
			} else {
				tileEntity.setRange(tag.getInt("range"));
				CompoundTag reply = new CompoundTag();
				reply.putInt("range", tileEntity.getRange());
				reply.putInt("maxRange", tileEntity.reachLimit());
				reply.putInt("reachNote", net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.reachNote(tileEntity.getLevel(), ownerId(tileEntity)));
				reply.putInt("reachStep", net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.conquestReachPerClaim);
				sendDataToClient(reply);
			}
			refreshGui();
		}

		if (player.level().isClientSide && tag.contains("popCap")) {
			popCount = tag.getInt("popCount");
			popCap = tag.getInt("popCap");
			conquests = tag.getInt("conquests");
			conquestOn = tag.getBoolean("conquestOn");
			refreshGui();
		}

		if (tag.contains("name")) {
			tileEntity.name = tag.getString("name");
			refreshGui();
		}

		if (!tileEntity.getLevel().isClientSide) {
			tileEntity.setChanged();
		}
	}

	@Override
	public void sendInitData() {
		sendTownHallDataToClient(false);
	}

	@Override
	public void onContainerClosed(Player par1EntityPlayer) {
		super.onContainerClosed(par1EntityPlayer);
		tileEntity.removeViewer(this);
	}

	public void onTownHallDeathListUpdated() {
		this.deathList.clear();
		this.deathList.addAll(tileEntity.getDeathList());
		sendTownHallDataToClient(true);
	}

	/* client: asks the server; the server caps with its own maximum and sends back what it stored */
	public void setRange(int value) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("range", value);
		sendDataToServer(tag);
	}

	/* how long the strip shows a click's result */
	public static final long RECRUIT_RESULT_MS = 4000;
	/* the longest the button stays greyed waiting for a click's answer */
	public static final long RECRUIT_PENDING_MS = 2000;
	/* client: the button stays grey this long after a purchase (the server ignores a repeat within REPEAT_TICKS) */
	public static final long RECRUIT_REPEAT_MS = net.shadowmage.ancientwarfare.npc.gamedata.CapitalRecruit.REPEAT_TICKS * 50L;

	/* client: a click's answer is still on its way: no second click (each click is a paid recruit) */
	public boolean recruitPending() {
		return net.minecraft.Util.getMillis() < recruitPendingUntil;
	}

	/* client: the Recruit tab opened (true) or closed; sent only on a change */
	public void setRecruitTab(boolean open) {
		if (hallSlotsHidden != open) {
			hallSlotsHidden = open;
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("recruitTab", open);
			sendDataToServer(tag);
		}
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack stack, net.minecraft.world.inventory.Slot slot) {
		return !(hallSlotsHidden && slot.index < tileEntity.getInventory().getSlots()) && super.canTakeItemForPickAll(stack, slot);
	}

	/* client: ask for the Recruit tab's quote (the server answers with "recruitQuote") */
	public void requestRecruitQuote() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("recruitQuote", true);
		sendDataToServer(tag);
	}

	/* client: the Recruit button; the server checks everything again and answers with a fresh quote and the result */
	public void recruit(String unit) {
		recruitResult = "";
		recruitPendingUntil = net.minecraft.Util.getMillis() + RECRUIT_PENDING_MS;
		CompoundTag tag = new CompoundTag();
		tag.putString("recruit", unit);
		sendDataToServer(tag);
	}

	@Override
	public boolean isSlotHidden(net.minecraft.world.inventory.Slot slot) {
		return super.isSlotHidden(slot) || hallSlotsHidden && slot.index < tileEntity.getInventory().getSlots();
	}

	/* client: the NPCs tab was selected, or a Find was answered: ask for the rows */
	public void requestNpcList() {
		if (!npcsForChecks) {
			CompoundTag tag = new CompoundTag();
			tag.putBoolean("npcList", true);
			sendDataToServer(tag);
		}
	}

	/* client: a Find click; the button stays grey until the answer comes (at most RECRUIT_PENDING_MS) */
	public void findNpc(java.util.UUID id) {
		findPending.put(id, net.minecraft.Util.getMillis() + RECRUIT_PENDING_MS);
		CompoundTag tag = new CompoundTag();
		tag.put("npcFind", net.minecraft.nbt.NbtUtils.createUUID(id));
		sendDataToServer(tag);
	}

	public boolean findPending(java.util.UUID id) {
		Long until = findPending.get(id);
		return until != null && net.minecraft.Util.getMillis() < until;
	}

	/* client: a Find's answer: "found" outlines the NPC for FindGlow.FIND_TICKS of this level's game time; the list is asked again */
	private void onNpcFound(CompoundTag answer) {
		if (!(answer.get("id") instanceof net.minecraft.nbt.IntArrayTag a) || a.getAsIntArray().length != 4) {
			return;
		}
		java.util.UUID id = net.minecraft.nbt.NbtUtils.loadUUID(a);
		findPending.remove(id);
		findResult = answer.getString("result");
		findResultUntil = net.minecraft.Util.getMillis() + RECRUIT_RESULT_MS;
		if (net.shadowmage.ancientwarfare.npc.gamedata.HallFind.FOUND.equals(findResult)) {
			net.shadowmage.ancientwarfare.npc.gamedata.FindGlow.set(id, player.level().getGameTime() + net.shadowmage.ancientwarfare.npc.gamedata.FindGlow.FIND_TICKS);
		}
		requestNpcList();
		refreshGui();
	}

	/* client: the structures tab was selected */
	public void requestScout() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("scout", true);
		sendDataToServer(tag);
	}

	/* server: the structures tab's data for the client */
	public static void writeScout(TileTownHall hall, CompoundTag tag) {
		tag.put("scoutList", net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.toTag(hall.scoutRows()));
		tag.putInt("scoutRadius", net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.scoutReportRadius);
		tag.putBoolean("scoutOff", !net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.conquestAvailable());
	}

	public void readScout(CompoundTag tag) {
		scoutRows = net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.fromTag(net.shadowmage.ancientwarfare.npc.gamedata.ScoutReport.listOf(tag, "scoutList"));
		scoutRadius = tag.getInt("scoutRadius");
		scoutOff = tag.getBoolean("scoutOff");
	}

	public void setName(String name) {
		tileEntity.name = name;
		CompoundTag tag = new CompoundTag();
		tag.putString("name", name);
		sendDataToServer(tag);
	}

	public void teleportPlayer(String playerName) {
		CompoundTag tag = new CompoundTag();
		tag.putString("playerName", playerName);
		sendDataToServer(tag);
	}

	public void clearList() {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("clear", true);
		sendDataToServer(tag);
	}

	private void sendTownHallDataToClient(boolean onlyDeathList) {
		ListTag list = new ListTag();
		for (NpcDeathEntry entry : deathList) {
			list.add(entry.writeToNBT(new CompoundTag()));
		}
		CompoundTag tag = new CompoundTag();
		tag.put("deathList", list);
		if (!onlyDeathList) {
			tag.putInt("range", tileEntity.getRange());
			tag.putInt("maxRange", tileEntity.reachLimit());
			tag.putInt("reachNote", net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.reachNote(tileEntity.getLevel(), ownerId(tileEntity)));
			tag.putInt("reachStep", net.shadowmage.ancientwarfare.npc.config.AWNPCStatics.conquestReachPerClaim);
			tag.putString("name", tileEntity.name);
			writePopulation(tileEntity, tag);
			if (tileEntity instanceof net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall hall) {
				net.shadowmage.ancientwarfare.npc.gamedata.CapitalTag.write(hall, player, tag);
			}
		}
		sendDataToClient(tag);
	}

	/* server: the hall owner's NPC count, cap and conquests, for the Hall tab (also when a teammate opens it) */
	public static void writePopulation(TileTownHall hall, CompoundTag tag) {
		net.shadowmage.ancientwarfare.core.owner.Owner owner = hall.getOwner();
		net.minecraft.world.level.Level level = hall.getLevel();
		if (level == null || level.isClientSide) {
			return;
		}
		java.util.UUID id = owner == null ? new java.util.UUID(0, 0) : owner.getUUID();
		tag.putInt("popCount", net.shadowmage.ancientwarfare.npc.gamedata.PopulationData.get(level).count(net.shadowmage.ancientwarfare.npc.gamedata.PopulationData.ownerKey(owner)));
		tag.putInt("popCap", net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.capFor(level, id));
		tag.putInt("conquests", net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.conquests(level, id));
		tag.putBoolean("conquestOn", net.shadowmage.ancientwarfare.npc.gamedata.PopulationCap.conquestAvailable());
	}

	public boolean isCapital() {
		return tileEntity instanceof net.shadowmage.ancientwarfare.npc.tile.TileCapitalHall;
	}

	private static java.util.UUID ownerId(TileTownHall hall) {
		return hall.getOwner() == null ? new java.util.UUID(0, 0) : hall.getOwner().getUUID();
	}

	public List<NpcDeathEntry> getDeathList() {
		return deathList;
	}

	@Override
	public ItemStack transferStackInSlot(Player par1EntityPlayer, int slotClickedIndex) {
		ItemStack slotStackCopy = ItemStack.EMPTY;
		Slot theSlot = this.getSlot(slotClickedIndex);
		if (theSlot.hasItem()) {
			ItemStack slotStack = theSlot.getItem();
			slotStackCopy = slotStack.copy();
			IItemHandler handler = tileEntity.getInventory();
			if (hallSlotsHidden) {
				return ItemStack.EMPTY; //the Recruit tab: the hall's slots are hidden, nothing moves into or out of them
			}
			if (slotClickedIndex < handler.getSlots())//book slot
			{
				if (!this.moveItemStackTo(slotStack, handler.getSlots(), handler.getSlots() + playerSlots, false))//merge into player inventory
				{
					return ItemStack.EMPTY;
				}
			} else {
				if (!this.moveItemStackTo(slotStack, 0, handler.getSlots(), false))//merge into player inventory
				{
					return ItemStack.EMPTY;
				}
			}
			if (slotStack.getCount() == 0) {
				theSlot.set(ItemStack.EMPTY);
			} else {
				theSlot.setChanged();
			}
			if (slotStack.getCount() == slotStackCopy.getCount()) {
				return ItemStack.EMPTY;
			}
			theSlot.onTake(par1EntityPlayer, slotStack);
		}
		return slotStackCopy;
	}

}
