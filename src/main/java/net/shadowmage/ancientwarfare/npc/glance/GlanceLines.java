package net.shadowmage.ancientwarfare.npc.glance;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBase;
import net.shadowmage.ancientwarfare.automation.tile.worksite.TileWorksiteBoundedInventory;
import net.shadowmage.ancientwarfare.automation.tile.worksite.WorksiteStatus;
import net.shadowmage.ancientwarfare.core.interfaces.IWorkSite;
import net.shadowmage.ancientwarfare.core.owner.Owner;
import net.shadowmage.ancientwarfare.core.util.WorldTools;
import net.shadowmage.ancientwarfare.npc.ai.NpcAI;
import net.shadowmage.ancientwarfare.npc.entity.NpcPlayerOwned;
import net.shadowmage.ancientwarfare.npc.entity.NpcTiers;
import net.shadowmage.ancientwarfare.npc.entity.NpcWorker;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/*
 * UI prototype (branch ui-explore, "Corrected D1 spec"): the look-at panel's lines, built on the
 * server for one viewer. Kept apart from the packet so a Jade plugin could call the same method later.
 * Short panel: the first lines; detail (sneaking): all lines. Strangers (no command permission): line 1 only.
 */
public final class GlanceLines {
	private GlanceLines() {}

	public record Result(List<Component> lines, int barLine, float bar) {
		static Result of(List<Component> lines) {
			return new Result(lines, -1, 0F);
		}
	}

	/* the idle / doing reason, in a fixed order of checking (pure, for the unit-style GameTest) */
	public record Flags(boolean asleep, boolean fleeing, boolean sheltering, boolean hungry, boolean following, boolean working,
			boolean hasAssignment, boolean assignmentElsewhere, boolean assignedSiteIdle, boolean isWorker, boolean hasOrders, boolean noTool) {
		public Flags(boolean asleep, boolean fleeing, boolean sheltering, boolean hungry, boolean following, boolean working,
				boolean hasAssignment, boolean assignmentElsewhere, boolean assignedSiteIdle, boolean isWorker, boolean hasOrders) {
			this(asleep, fleeing, sheltering, hungry, following, working, hasAssignment, assignmentElsewhere, assignedSiteIdle, isWorker, hasOrders, false);
		}
	}

	public static String doingKey(Flags f) {
		if (f.asleep()) {
			return "glance.npc.asleep";
		}
		if (f.fleeing()) {
			return "glance.npc.fleeing";
		}
		if (f.sheltering()) {
			return "glance.npc.sheltering";
		}
		if (f.hungry()) {
			return "glance.npc.hungry";
		}
		if (f.following()) {
			return "glance.npc.following";
		}
		if (f.working()) {
			return f.isWorker() ? "glance.npc.working" : "glance.npc.busy";
		}
		if (f.hasAssignment() && f.assignedSiteIdle()) {
			return "glance.npc.site_idle";
		}
		if (f.hasAssignment() && f.assignmentElsewhere()) {
			return "glance.npc.site_elsewhere";
		}
		if (f.isWorker() && f.noTool()) {
			return "glance.npc.no_tool"; //a worker works only with a tool in its hand
		}
		if (f.isWorker() && !f.hasOrders() && !f.hasAssignment()) {
			return "glance.npc.no_worksite";
		}
		return "glance.npc.idle";
	}

	/*
	 * what a combat NPC is doing when none of the general reasons (asleep, fleeing, sheltering, hungry, following)
	 * applies; pure, for the GameTest
	 */
	/* a combat NPC further than this from its home is not "guarding its post" (NpcCombat's day leash for going home) */
	public static final double POST_RANGE = 20D;

	public static String combatKey(boolean fighting, boolean patrolling, boolean goingHome, boolean hasCombatOrder, boolean hasHome) {
		return combatKey(fighting, patrolling, goingHome, hasCombatOrder, hasHome, false);
	}

	/* farFromHome: more than POST_RANGE blocks from its home and not walking back (it said guarding at 55 blocks) */
	public static String combatKey(boolean fighting, boolean patrolling, boolean goingHome, boolean hasCombatOrder, boolean hasHome, boolean farFromHome) {
		if (fighting) {
			return "glance.npc.combat.fighting";
		}
		if (patrolling || hasCombatOrder) {
			return "glance.npc.combat.patrolling";
		}
		if (goingHome) {
			return "glance.npc.combat.returning";
		}
		if (hasHome && farFromHome) {
			return "glance.npc.combat.away";
		}
		return hasHome ? "glance.npc.combat.guarding" : "glance.npc.combat.no_orders";
	}

	public static Result build(Object target, ServerPlayer viewer, boolean detail) {
		if (target instanceof NpcPlayerOwned npc) {
			return npcLines(npc, viewer, detail);
		}
		if (target instanceof TileWorksiteBase site) {
			return siteLines(site, viewer, detail);
		}
		if (target instanceof net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury) {
			return armouryLines(armoury, viewer);
		}
		return Result.of(List.of());
	}

	/*
	 * The panel's first line: the job name (a recruit's kind, else the class), with the custom name in front when it has
	 * one (the *_plain keys print the job name once); level, kept levels and tier for its owner.
	 */
	public static Component titleLine(NpcPlayerOwned npc, ServerPlayer viewer) {
		Component job = Component.translatable(npc.getJobNameKey());
		boolean named = npc.hasCustomName() && npc.getCustomName() != null;
		String plain = named ? "" : "_plain";
		Object[] lead = named ? new Object[]{npc.getCustomName(), job} : new Object[]{job};
		if (!npc.hasCommandPermissions(viewer.getUUID(), viewer.getName().getString())) {
			return Component.translatable("glance.npc.title_stranger" + plain, lead);
		}
		//after a promotion the kept levels are shown, so Lv 0 does not read as lost levels
		int banked = npc.getLevelingStats().getBankedLevel();
		return banked > 0
				? Component.translatable("glance.npc.title_kept" + plain, concat(lead, npc.getLevelingStats().getLevel(), npc.getLevelingStats().getMaxLevel(), banked, npc.getTier()))
				: Component.translatable("glance.npc.title" + plain, concat(lead, npc.getLevelingStats().getLevel(), npc.getLevelingStats().getMaxLevel(), npc.getTier()));
	}

	private static Object[] concat(Object[] lead, Object... rest) {
		Object[] all = java.util.Arrays.copyOf(lead, lead.length + rest.length);
		System.arraycopy(rest, 0, all, lead.length, rest.length);
		return all;
	}

	private static Result npcLines(NpcPlayerOwned npc, ServerPlayer viewer, boolean detail) {
		List<Component> lines = new ArrayList<>();
		lines.add(titleLine(npc, viewer));
		boolean mine = npc.hasCommandPermissions(viewer.getUUID(), viewer.getName().getString());
		if (!mine) {
			return Result.of(lines);
		}
		//what it is doing
		int tasks = npc.getAITasks();
		NpcWorker worker = npc instanceof NpcWorker w ? w : null;
		BlockPos assigned = worker == null ? null : worker.getAssignedWorksite();
		boolean elsewhere = worker != null && assigned != null && !worker.isAssignmentInThisDimension();
		//a site in another dimension is not looked up here: the same coordinates in this level are a different place
		Optional<IWorkSite> assignedSite = assigned == null || elsewhere || !npc.level().isLoaded(assigned) ? Optional.empty() : WorldTools.getTile(npc.level(), assigned, IWorkSite.class);
		WorksiteStatus siteStatus = assignedSite.filter(TileWorksiteBase.class::isInstance).map(s -> ((TileWorksiteBase) s).getStatusForDisplay()).orElse(WorksiteStatus.NONE);
		Flags flags = new Flags(npc.isSleeping(), (tasks & NpcAI.TASK_FLEE) != 0, npc.isWaitingOutRain(), npc.getFoodRemaining() <= 0,
				npc.getFollowingEntity() != null, (tasks & NpcAI.TASK_WORK) != 0, assigned != null,
				elsewhere,
				siteStatus != WorksiteStatus.NONE && siteStatus != WorksiteStatus.WORKING, worker != null, !npc.ordersStack.isEmpty(),
				worker != null && NpcWorker.workTypeOf(worker.getMainHandItem()) == IWorkSite.WorkType.NONE);
		String doing = doingKey(flags);
		if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat && (doing.equals("glance.npc.idle") || doing.equals("glance.npc.busy"))) {
			doing = combatKey((tasks & NpcAI.TASK_ATTACK) != 0 && npc.getTarget() != null, (tasks & NpcAI.TASK_PATROL) != 0,
					(tasks & NpcAI.TASK_GO_HOME) != 0, !npc.ordersStack.isEmpty(), npc.hasRestriction(),
					npc.hasRestriction() && npc.getDistanceSq(npc.getRestrictCenter()) > POST_RANGE * POST_RANGE);
		}
		Component siteName = assigned == null ? Component.empty() : Component.translatable(!elsewhere && npc.level().isLoaded(assigned) ? npc.level().getBlockState(assigned).getBlock().getDescriptionId() : "glance.site.far");
		switch (doing) {
			case "glance.npc.following" -> lines.add(Component.translatable(doing, npc.getFollowingEntity().getName()));
			case "glance.npc.combat.fighting" -> lines.add(Component.translatable(doing, npc.getTarget().getName()));
			case "glance.npc.combat.away", "glance.npc.combat.returning" -> lines.add(Component.translatable(doing, (int) Math.sqrt(npc.getDistanceSq(npc.getRestrictCenter()))));
			case "glance.npc.working" -> lines.add(worker != null && worker.assignedCantReach != null && worker.assignedCantReach.equals(worker.autoWorkTarget)
					? Component.translatable("glance.npc.cant_reach_assigned", npc.level().isLoaded(worker.assignedCantReach) ? Component.translatable(npc.level().getBlockState(worker.assignedCantReach).getBlock().getDescriptionId()) : Component.translatable("glance.site.far"))
					: Component.translatable(doing, worker.autoWorkTarget != null && npc.level().isLoaded(worker.autoWorkTarget) ? Component.translatable(npc.level().getBlockState(worker.autoWorkTarget).getBlock().getDescriptionId()) : Component.translatable("glance.site.order")));
			case "glance.npc.site_idle" -> lines.add(Component.translatable(doing, siteName, statusValue(siteStatus, null, assignedSite.map(IWorkSite::getWorkType).orElse(null))));
			default -> lines.add(Component.translatable(doing));
		}
		//food bar
		lines.add(Component.translatable("glance.npc.food"));
		int barLine = lines.size() - 1;
		float bar = npc.getUpkeepAmount() <= 0 ? 1F : Math.max(0F, Math.min(1F, npc.getFoodRemaining() / (float) npc.getUpkeepAmount()));
		//an owned archer: its quiver, or that its next shot is a free (slow) arrow
		if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcCombat archer && net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo.isArcher(archer)) {
			boolean free = archer.getQuiver() <= 0 && !net.shadowmage.ancientwarfare.npc.entity.ArcherAmmo.isArrow(archer.getOffhandItem());
			lines.add(free ? Component.translatable("guistrings.npc.glance.free")
					: Component.translatable("guistrings.npc.glance.quiver", archer.getQuiver(), archer.getQuiverCapacity()));
		}
		//why it is waiting, and how long still (only while a wait is on)
		Component wait = waitLine(npc);
		if (wait != null) {
			lines.add(wait);
		}
		if (detail) {
			if (npc.hasRestriction()) { //no line at all when it has no home ("Home: none" read like a fault)
				lines.add(homeLine(npc));
			}
			if (elsewhere) {
				lines.add(Component.translatable("glance.npc.works_at_elsewhere"));
			} else if (assigned != null) {
				lines.add(Component.translatable("glance.npc.works_at", siteName, (int) Math.sqrt(npc.distanceToSqr(assigned.getX() + 0.5, assigned.getY(), assigned.getZ() + 0.5))));
			}
			if (NpcTiers.isPromotionOffered(npc) && NpcTiers.isOwner(npc, viewer) && net.shadowmage.ancientwarfare.npc.entity.NpcPromotionCost.quote(npc, viewer).payable()) {
				lines.add(Component.translatable("glance.npc.promote"));
			}
		}
		return new Result(lines, barLine, bar);
	}

	/* "Waiting: <reason>, <seconds left>" for the wait that is on, or null */
	@javax.annotation.Nullable
	public static Component waitLine(NpcPlayerOwned npc) {
		long now = npc.level().getGameTime();
		if (npc.armouryCooldownUntil >= 0 && now < npc.armouryCooldownUntil) {
			String reason = npc.armouryUnreachable ? "glance.npc.wait.armoury_reach"
					: npc.stockWaitStamp != NpcPlayerOwned.NO_STOCK_WAIT ? "glance.npc.wait.armoury_stock" : null;
			if (reason != null) {
				return Component.translatable("glance.npc.wait", Component.translatable(reason), (int) ((npc.armouryCooldownUntil - now + 19) / 20));
			}
		}
		if (npc instanceof net.shadowmage.ancientwarfare.npc.entity.NpcWorker worker && worker.unreachableWorkTarget != null && worker.tickCount < worker.unreachableWorkTargetUntil) {
			BlockPos site = worker.unreachableWorkTarget;
			Component name = npc.level().isLoaded(site) ? Component.translatable(npc.level().getBlockState(site).getBlock().getDescriptionId()) : Component.translatable("glance.site.far");
			return Component.translatable("glance.npc.wait", Component.translatable("glance.npc.wait.worksite", name), (worker.unreachableWorkTargetUntil - worker.tickCount + 19) / 20);
		}
		if (npc.bedUnreachableTicksLeft() > 0) {
			return Component.translatable("glance.npc.wait", Component.translatable("glance.npc.wait.bed"), (npc.bedUnreachableTicksLeft() + 19) / 20);
		}
		return null;
	}

	private static Component homeLine(NpcPlayerOwned npc) {
		//called only when the NPC has a home
		if (npc.getTownHallPosition().map(p -> p.equals(npc.getRestrictCenter())).orElse(false)) {
			return Component.translatable("glance.npc.home.town_hall");
		}
		return Component.translatable(npc.isHomeSetByPlayer() ? "glance.npc.home.set" : "glance.npc.home.placed");
	}

	/* the Status line's value: "skipping Tomato Vine" (+N) for SKIPPING_FOREIGN, else the status name; as components */
	private static Component statusValue(WorksiteStatus status, @javax.annotation.Nullable net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice,
			@javax.annotation.Nullable IWorkSite.WorkType workType) {
		if (status == WorksiteStatus.NO_TOOL) {
			//"tool needed: hoe": the tool word from the site's own work type
			String tool = workType == null ? null : NpcWorker.toolKey(workType);
			return Component.translatable(status.getTranslationKey(), tool == null ? Component.literal("?") : Component.translatable(tool));
		}
		if (status != WorksiteStatus.SKIPPING_FOREIGN || notice == null) {
			return Component.translatable(status.getTranslationKey());
		}
		Component name = notice.count() > 1 ? Component.translatable("guistrings.automation.status.skipping_foreign.more", noticeName(notice), notice.count() - 1) : noticeName(notice);
		return switch (notice.kind()) {
			case BLOCK -> Component.translatable("guistrings.automation.status.skipping_foreign.block", name);
			case ENTITY -> Component.translatable("guistrings.automation.status.skipping_foreign.entity", name);
			case OTHER -> Component.translatable("guistrings.automation.status.skipping_foreign.other", name);
		};
	}

	private static Component noticeName(net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice) {
		net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(notice.id());
		if (id == null) {
			return Component.literal(notice.id());
		}
		return switch (notice.kind()) {
			case BLOCK -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id).map(b -> (Component) b.getName()).orElse(Component.literal(notice.id()));
			case ENTITY -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(t -> t.getDescription()).orElse(Component.literal(notice.id()));
			case OTHER -> id.getPath().endsWith("fishing") ? Component.translatable("guistrings.automation.status.skipping_foreign.fishing") : Component.literal(notice.id());
		};
	}

	/* the mod's display name from the server's mod list (the same mods as the client's) */
	private static Component modName(String id) {
		net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(id);
		String ns = rl == null ? "?" : rl.getNamespace();
		return Component.literal(net.neoforged.fml.ModList.get().getModContainerById(ns).map(c -> c.getModInfo().getDisplayName()).orElse(ns));
	}

	/* an armoury: to who may command it, how many NPCs it serves and how many are short; to others, nothing */
	private static Result armouryLines(net.shadowmage.ancientwarfare.automation.armoury.TileArmoury armoury, ServerPlayer viewer) {
		if (!armoury.mayCommand(viewer)) {
			return Result.of(List.of());
		}
		net.minecraft.nbt.CompoundTag data = net.shadowmage.ancientwarfare.automation.container.ContainerArmoury.dataFor(armoury);
		return Result.of(List.of(Component.translatable("guistrings.armoury.glance", data.getInt("served"), data.getInt("short"))));
	}

	private static Result siteLines(TileWorksiteBase site, ServerPlayer viewer, boolean detail) {
		List<Component> lines = new ArrayList<>();
		Component siteName = Component.translatable(site.getBlockState().getBlock().getDescriptionId());
		Owner owner = site.getOwner();
		boolean mine = owner != null && owner != Owner.EMPTY && owner.playerHasCommandPermissions(site.getLevel(), viewer.getUUID(), viewer.getName().getString());
		Component ownerName = owner == null || owner == Owner.EMPTY ? Component.translatable("glance.site.nobody")
				: viewer.getUUID().equals(owner.getUUID()) ? Component.translatable("glance.site.you") : Component.literal(owner.getName());
		lines.add(Component.translatable("glance.site.title", siteName, ownerName));
		if (!mine) {
			return Result.of(lines);
		}
		net.shadowmage.ancientwarfare.automation.tile.worksite.ForeignBlockGuard.Notice notice = site.getForeignNotice();
		lines.add(Component.translatable("guistrings.automation.status", statusValue(site.getStatusForDisplay(), notice, site.getWorkType())));
		//workers assigned to this site: loaded workers within 64 blocks (the Workers screen lists loaded workers too)
		List<NpcWorker> workers = site.getLevel().getEntitiesOfClass(NpcWorker.class, new AABB(site.getBlockPos()).inflate(64), w -> site.getBlockPos().equals(w.getAssignedWorksite()));
		if (!detail) {
			lines.add(Component.translatable("glance.site.workers", workers.size()));
			return Result.of(lines);
		}
		//built as components: a dedicated server has no mod lang files, the client translates
		net.minecraft.network.chat.MutableComponent names = Component.empty();
		for (int i = 0; i < workers.size(); i++) {
			NpcWorker w = workers.get(i);
			if (i > 0) {
				names.append(", ");
			}
			names.append(w.hasCustomName() && w.getCustomName() != null ? w.getCustomName() : Component.translatable("entity.ancientwarfarenpc." + w.getNpcFullType() + ".name"));
		}
		lines.add(Component.translatable("glance.site.worker_names", workers.isEmpty() ? Component.literal("-") : names));
		if (site instanceof TileWorksiteBoundedInventory inv) {
			int used = 0;
			for (int i = 0; i < inv.mainInventory.getSlots(); i++) {
				if (!inv.mainInventory.getStackInSlot(i).isEmpty()) {
					used++;
				}
			}
			lines.add(Component.translatable("glance.site.output", used, inv.mainInventory.getSlots()));
		}
		//the detail view names what is skipped because another mod's code threw, also when a more
		//important status takes the Status line
		if (notice != null) {
			lines.add(Component.translatable("glance.site.skipping", noticeName(notice), modName(notice.id()), notice.count()));
		}
		lines.add(Component.translatable("glance.site.power"));
		float bar = site.getMaxTorque(null) <= 0 ? 0F : (float) Math.max(0D, Math.min(1D, site.getTorqueStored(null) / site.getMaxTorque(null)));
		return new Result(lines, lines.size() - 1, bar);
	}
}
