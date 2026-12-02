package net.shadowmage.ancientwarfare.npc.recruit;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.npc.ai.AIHelper;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.faction.NpcFaction;
import net.shadowmage.ancientwarfare.npc.registry.NpcDefaultsRegistry;
import net.shadowmage.ancientwarfare.npc.registry.OwnedNpcDefault;

import java.util.Objects;
import java.util.UUID;

/*
 * Who a recruit's thrown ability (Hex's potion, the Sapper's satchel) may touch. Evaluated for the side recorded at the
 * throw (owner and thrower), never for a live thrower, so a splash or blast after the thrower died or unloaded still
 * spares its side. True only for a living, hostile entity that is none of: an armour stand, a villager or trader, an
 * iron or snow golem, the thrower, its owner, or a passenger or vehicle of either; players only where the server
 * allows PvP. Everything else is neither hurt nor pushed nor given an effect.
 */
public final class RecruitFilter {
	/* the thrower's side at the throw: owner, the thrower itself, and its NPC type (for the owned-NPC defaults) */
	public record Side(Owner owner, UUID thrower, String npcType) {
		public static Side of(NpcPlayerOwned npc) {
			return new Side(npc.getOwner(), npc.getUUID(), npc.getNpcType());
		}

		private boolean isOwnerOrThrower(Entity e) {
			return e != null && (e.getUUID().equals(thrower) || Objects.equals(e.getUUID(), owner.getUUID()));
		}
	}

	private RecruitFilter() {}

	public static boolean hits(Side side, Entity e) {
		if (!(e instanceof LivingEntity living) || !living.isAlive()) {
			return false;
		}
		if (e instanceof ArmorStand || e instanceof AbstractVillager || e instanceof IronGolem || e instanceof SnowGolem) {
			return false;
		}
		if (side.isOwnerOrThrower(e) || side.isOwnerOrThrower(e.getVehicle())) {
			return false;
		}
		for (Entity passenger : e.getPassengers()) {
			if (side.isOwnerOrThrower(passenger)) {
				return false;
			}
		}
		if (pvpOffFor(e)) {
			return false;
		}
		return hostile(side, e);
	}

	/*
	 * The thrower's own side, which a Wizard does not throw into (it waits while one stands in the path): the owner and
	 * the thrower and whatever they ride or carry, players and player-owned NPCs of the owner's team or friends,
	 * villagers and traders, iron and snow golems, tamed pets of the owner's side, and players while PvP is off. A subset
	 * of what hits() spares: what is merely not a target (a cow, a neutral, ignored or faction mob, an armour stand, a
	 * non-living entity) is not own side.
	 */
	public static boolean ownSide(Side side, Entity e) {
		if (!(e instanceof LivingEntity living) || !living.isAlive()) {
			return false;
		}
		if (e instanceof AbstractVillager || e instanceof IronGolem || e instanceof SnowGolem) {
			return true;
		}
		if (side.isOwnerOrThrower(e) || side.isOwnerOrThrower(e.getVehicle())) {
			return true;
		}
		for (Entity passenger : e.getPassengers()) {
			if (side.isOwnerOrThrower(passenger)) {
				return true;
			}
		}
		if (pvpOffFor(e)) {
			return true;
		}
		Owner owner = side.owner();
		if (e instanceof NpcPlayerOwned || e instanceof Player) {
			return owner.isOwnerOrSameTeamOrFriend(e);
		}
		return petOfSide(owner, e);
	}

	/* a tamed pet whose owner is the recorded owner or of its team or a friend, also while that owner is not in the pet's level */
	static boolean petOfSide(Owner owner, Entity e) {
		return e instanceof OwnableEntity pet && pet.getOwnerUUID() != null && owner.isOwnerOrSameTeamOrFriend(e);
	}

	/* a player while the server has PvP off: no throw at them and no hurt from a blast or a splash */
	public static boolean pvpOffFor(Entity e) {
		if (!(e instanceof Player)) {
			return false;
		}
		MinecraftServer server = e.level().getServer();
		return server != null && !server.isPvpAllowed();
	}

	/* the owned-NPC hostility rule (NpcPlayerOwned.isHostileTowards) for the recorded owner */
	private static boolean hostile(Side side, Entity e) {
		Owner owner = side.owner();
		if (e instanceof NpcPlayerOwned || e instanceof Player) {
			return !owner.isOwnerOrSameTeamOrFriend(e);
		}
		if (e instanceof NpcFaction faction) {
			return faction.isHostileToPlayer(owner.getUUID(), owner.getName());
		}
		if (petOfSide(owner, e)) {
			return false; //a tamed pet of the owner's side
		}
		OwnedNpcDefault defaults = NpcDefaultsRegistry.getOwnedNpcDefault(side.npcType());
		return (defaults != null && defaults.isTarget(e)) || AIHelper.isAdditionalEntityToTarget(e);
	}
}
