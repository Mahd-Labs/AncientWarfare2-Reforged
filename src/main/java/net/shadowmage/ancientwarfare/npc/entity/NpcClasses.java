package net.shadowmage.ancientwarfare.npc.entity;

import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite.WorkType;
import net.shadowmage.ancientwarfare.npc.item.ItemCommandBaton;

import java.util.Collection;
import java.util.List;

/*
 * The class of a player-owned combat NPC or worker. A class is fixed by the spawner the NPC was made from (its recipe);
 * "" is the legacy class: an NPC from an older world, or a bare Combat NPC or Worker, whose main hand decides what it
 * is, as before.
 * classOf is the one rule that maps a main-hand item to a class word: it gives a legacy NPC its subtype, and it decides
 * which items a classed NPC's main hand takes.
 */
public final class NpcClasses {
	public static final String COMBAT = "combat";
	public static final String WORKER = "worker";
	/* the class words that have a recipe; "engineer" and "researcher" are only ever reached by legacy NPCs */
	public static final List<String> COMBAT_CLASSES = List.of("soldier", "archer", "medic", "commander");
	public static final List<String> WORKER_CLASSES = List.of("farmer", "lumberjack", "miner", "craftsman");

	private NpcClasses() {
	}

	/* is word a class of this npc type ("combat" or "worker")? */
	public static boolean isClass(String npcType, String word) {
		return COMBAT.equals(npcType) ? COMBAT_CLASSES.contains(word) : WORKER.equals(npcType) && WORKER_CLASSES.contains(word);
	}

	/* the class word a main-hand item gives an NPC of this type ("" for an empty hand, an item no class uses, or another type) */
	public static String classOf(ItemStack stack, String npcType) {
		if (stack.isEmpty()) {
			return "";
		}
		if (COMBAT.equals(npcType)) {
			Item item = stack.getItem();
			Collection<String> tools = NpcBase.getToolClasses(stack);
			if (tools.contains("axe")) {
				return "medic";
			} else if (tools.contains("hammer")) {
				return "engineer";
			}
			if (isBow(item)) {
				return "archer";
			} else if (item instanceof ItemCommandBaton) {
				return "commander";
			} else if (item.isEnchantable(stack)) {
				return "soldier";
			}
			return "";
		}
		if (WORKER.equals(npcType)) {
			return workerClassOf(NpcWorker.workTypeOf(stack));
		}
		return "";
	}

	/* the class word of a worker's job */
	public static String workerClassOf(WorkType type) {
		return switch (type) {
			case CRAFTING -> "craftsman";
			case FARMING -> "farmer";
			case FORESTRY -> "lumberjack";
			case MINING -> "miner";
			case RESEARCH -> "researcher";
			default -> "";
		};
	}

	public static boolean isBow(Item item) {
		return item instanceof BowItem;
	}

	/* the name of a class ("Archer") */
	public static String nameKey(String npcType, String npcClass) {
		return "entity.ancientwarfarenpc." + npcType + "." + npcClass + ".name";
	}

	/* the gear a class takes, plural ("bows"); null for a word without a class */
	@javax.annotation.Nullable
	public static String gearKey(String npcClass) {
		String gear = switch (npcClass) {
			case "soldier" -> "melee";
			case "archer" -> "bow";
			case "medic", "lumberjack" -> "axe";
			case "commander" -> "baton";
			case "farmer" -> "hoe";
			case "miner" -> "pickaxe";
			case "craftsman" -> "hammer";
			default -> null;
		};
		return gear == null ? null : "guistrings.npc.gear." + gear;
	}

	/* the gear a class takes, singular ("bow"); null for a word without a class */
	@javax.annotation.Nullable
	public static String gear1Key(String npcClass) {
		String plural = gearKey(npcClass);
		return plural == null ? null : plural.replace("guistrings.npc.gear.", "guistrings.npc.gear1.");
	}

	/* the singular word of what an empty slot lacks ("bow", "shield", "helmet") */
	public static String slotWordKey(String npcClass, net.minecraft.world.entity.EquipmentSlot slot) {
		return switch (slot) {
			case MAINHAND -> {
				String k = gear1Key(npcClass);
				yield k == null ? "guistrings.npc.gear1.melee" : k;
			}
			case OFFHAND -> "guistrings.npc.gear1.shield";
			case HEAD -> "guistrings.npc.gear1.head";
			case CHEST -> "guistrings.npc.gear1.chest";
			case LEGS -> "guistrings.npc.gear1.legs";
			default -> "guistrings.npc.gear1.feet";
		};
	}
}
