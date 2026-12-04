package net.shadowmage.ancientwarfare.structure.template;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.util.NBTHelper;
import net.shadowmage.ancientwarfare.structure.AncientWarfareStructure;
import net.shadowmage.ancientwarfare.structure.network.PacketStructure;
import net.shadowmage.ancientwarfare.structure.network.PacketStructureRemove;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class StructureTemplateManager {
	private StructureTemplateManager() {
	}

	private static final String SINGLE_STRUCTURE_TAG = "singleStructure";
	private static final String SYNC_TEMPLATE_TAG = "syncTemplate";
	private static final String STRUCTURE_LIST_TAG = "structureList";
	private static HashMap<String, StructureTemplate> loadedTemplates = new HashMap<>();
	/*
	 * Fix: the templates a client has from a remote (dedicated) server, filled by that server's packets. Before, those
	 * packets cleared and filled loadedTemplates, which is also the store of the integrated server of the same game: a
	 * single player world opened after a multiplayer visit had no templates. remoteServer is set by the server's
	 * template list and cleared when a server starts in this game (onServerAboutToStart).
	 */
	private static final HashMap<String, StructureTemplate> remoteTemplates = new HashMap<>();
	private static volatile boolean remoteServer = false;

	//the store the template lookups read: the remote server's templates while connected to one and no server runs in
	//this game, else this side's own. A server (dedicated, or the integrated server of a single player world) always
	//reads its own store.
	private static Map<String, StructureTemplate> lookupStore() {
		return remoteServer && !serverRunning() ? remoteTemplates : loadedTemplates;
	}

	//a server runs in this game: every lookup is then server-side or shares that server's store (single player)
	private static boolean serverRunning() {
		return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null;
	}

	/*
	 * a server starts in this game: what a remote server sent on an earlier visit (its templates and its name lists) is
	 * dropped before the bind pass
	 */
	public static void onServerAboutToStart() {
		remoteServer = false;
		remoteTemplates.clear();
		allTemplateNames = new HashSet<>();
		survivalTemplateNames = new HashSet<>();
	}

	/*
	 * the client's request for a template of the remote server (PacketStructureRequest). A field so a game test can see
	 * whether a lookup would have asked (the game test server cannot send to a server).
	 */
	public static java.util.function.Consumer<String> templateRequester = name -> NetworkHandler.sendToServer(new net.shadowmage.ancientwarfare.structure.network.PacketStructureRequest(name));

	//used on client side - only these get synced on log on and then get displayed in structure selection guis, subsequent calls to getTemplate will trigger syncing of the full template detail
	private static Set<String> allTemplateNames = new HashSet<>();
	private static Set<String> survivalTemplateNames = new HashSet<>();

	private static Set<ITemplateObserver> observers = new HashSet<>();

	public static void addTemplate(StructureTemplate template) {
		if (template.getValidationSettings() == null) {
			return;
		}
		if (net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null) {
			net.shadowmage.ancientwarfare.structure.util.ContentBinder.bind(template); //at server start the bind pass does this for every template
		}
		addBoundTemplate(template);
	}

	/*
	 * a template the bind pass has bound already (a mods= template it admitted, ModsTemplates)
	 */
	public static void addBoundTemplate(StructureTemplate template) {
		if (template.getValidationSettings() == null) {
			return;
		}
		if (template.getValidationSettings().isWorldGenEnabled()) {
			WorldGenStructureManager.INSTANCE.registerWorldGenStructure(template);
		}
		if (loadedTemplates.keySet().contains(template.name)) {
			net.shadowmage.ancientwarfare.structure.util.StructureClientHooks.get().clearTemplatePreviewCache();
		}
		loadedTemplates.put(template.name, template);

		syncTemplateToClient(template);
	}

	//1.12 FMLCommonHandler.instance().getSide() == Side.SERVER (the physical side: an integrated server shares the maps)
	private static boolean isDedicatedServer() {
		return net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer();
	}

	/*
	 * Fix: a reload (/awstructure reload) replaces every template. Each removal and each new template was sent to every
	 * player as it happened, one remove and one full template packet per template, all queued at once: with a player
	 * online a 2 GB server ran out of memory during the reload. While a reload runs nothing is sent; at its end every
	 * player gets the new name list (the log in packet), which drops the templates its client had, and the client asks
	 * again for a template when it needs one.
	 */
	private static boolean reloading = false;

	public static void beginReload() {
		reloading = true;
	}

	public static void endReload() {
		reloading = false;
		net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
		if (isDedicatedServer() && server != null) {
			server.getPlayerList().getPlayers().forEach(StructureTemplateManager::sendTemplateList);
		}
	}

	private static void syncTemplateToClient(StructureTemplate template) {
		if (reloading) {
			return;
		}
		//noinspection ConstantConditions
		if (isDedicatedServer() && net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null && net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().getPlayerList() != null) {
			PacketStructure pkt = new PacketStructure();
			pkt.packetData.put(SINGLE_STRUCTURE_TAG, template.serializeNBT());
			NetworkHandler.sendToAllPlayers(pkt);
		}
	}

	public static void onPlayerConnect(ServerPlayer player) {
		Set<String> survivalTemplates = loadedTemplates.entrySet().stream()
				.filter(e -> e.getValue().getValidationSettings().isSurvival())
				.map(Map.Entry::getKey).collect(Collectors.toSet());
		if (isDedicatedServer()) {
			sendTemplateList(player, survivalTemplates);
		} else {
			survivalTemplateNames = survivalTemplates;
			allTemplateNames = loadedTemplates.keySet();
		}
	}

	/*
	 * client: the remote server removed a template (PacketStructureRemove). Before, this removed it from loadedTemplates,
	 * the store of the integrated server of the same game.
	 */
	public static void removeRemoteTemplate(String name) {
		remoteTemplates.remove(name);
	}

	private static void sendTemplateList(ServerPlayer player) {
		sendTemplateList(player, loadedTemplates.entrySet().stream()
				.filter(e -> e.getValue().getValidationSettings().isSurvival())
				.map(Map.Entry::getKey).collect(Collectors.toSet()));
	}

	private static void sendTemplateList(ServerPlayer player, Set<String> survivalTemplates) {
		PacketStructure pkt = new PacketStructure();
		pkt.packetData.put(STRUCTURE_LIST_TAG, NBTHelper.getNBTStringList(loadedTemplates.keySet()));
		pkt.packetData.put("survivalStructures", NBTHelper.getNBTStringList(survivalTemplates));
		NetworkHandler.sendToPlayer(player, pkt);
	}

	public static boolean removeTemplate(String name) {
		if (loadedTemplates.containsKey(name)) {
			loadedTemplates.remove(name);
			if (isDedicatedServer() && !reloading) {
				NetworkHandler.sendToAllPlayers(new PacketStructureRemove(name));
			}
			return true;
		}
		return false;
	}

	public static void removeAll() {
		//creating a new list because otherwise we run into concurrent modification exception as the collection is both queried and modified
		new ArrayList<>(loadedTemplates.keySet()).forEach(StructureTemplateManager::removeTemplate);
	}

	public static Optional<StructureTemplate> getTemplate(String name) {
		StructureTemplate template = lookupStore().get(name);
		//only a client connected to a remote server asks it for a template; never a server-side lookup (bind pass,
		//admission of mods= templates, world gen, towns, commands), which before could ask with no connection and throw
		if (template == null && remoteServer && !serverRunning() && !isDedicatedServer() && allTemplateNames.contains(name)) {
			templateRequester.accept(name);
		}
		return Optional.ofNullable(template);
	}

	public static Map<String, StructureTemplate> getSurvivalStructures() {
		return lookupStore().entrySet().stream().filter(e -> e.getValue().getValidationSettings().isSurvival()).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	/*
	 * server side: a client asked for a template (1.12: PacketStructure with the syncTemplate tag). 1.12 answered every
	 * player with it; only the asker gets it now, and a player not in creative only a template of the survival list (the
	 * only ones its screens show).
	 */
	public static void onTemplateRequest(ServerPlayer player, String name) {
		getTemplate(name).filter(template -> mayFetch(player, template)).ifPresent(template -> {
			if (isDedicatedServer()) {
				PacketStructure pkt = new PacketStructure();
				pkt.packetData.put(SINGLE_STRUCTURE_TAG, template.serializeNBT());
				NetworkHandler.sendToPlayer(player, pkt);
			}
		});
	}

	public static boolean mayFetch(net.minecraft.world.entity.player.Player player, StructureTemplate template) {
		return player.isCreative() || template.getValidationSettings().isSurvival();
	}

	public static void onTemplateData(CompoundTag tag) {
		if (tag.contains(SINGLE_STRUCTURE_TAG)) {
			//client: a template of the remote server (only a dedicated server sends it)
			StructureTemplate template = StructureTemplate.deserializeNBT(tag.getCompound(SINGLE_STRUCTURE_TAG));
			remoteServer = true;
			if (remoteTemplates.containsKey(template.name)) {
				net.shadowmage.ancientwarfare.structure.util.StructureClientHooks.get().clearTemplatePreviewCache();
			}
			remoteTemplates.put(template.name, template);
			observers.forEach(observer -> observer.notifyTemplateChange(template));
		} else if (tag.contains(SYNC_TEMPLATE_TAG)) {
			getTemplate(tag.getString(SYNC_TEMPLATE_TAG)).ifPresent(StructureTemplateManager::syncTemplateToClient);
		} else if (tag.contains(STRUCTURE_LIST_TAG)) {
			//client: the remote server's template list (sent at log in and after a reload)
			remoteServer = true;
			if (!remoteTemplates.isEmpty()) {
				net.shadowmage.ancientwarfare.structure.util.StructureClientHooks.get().clearTemplatePreviewCache();
			}
			remoteTemplates.clear();
			allTemplateNames = NBTHelper.getStringSet(tag.getList(STRUCTURE_LIST_TAG, Tag.TAG_STRING));
			survivalTemplateNames = NBTHelper.getStringSet(tag.getList("survivalStructures", Tag.TAG_STRING));
		}
	}

	/*
	 * Port addition: the templates loaded on this side (getTemplates() is the name list the client was sent)
	 */
	public static java.util.Collection<StructureTemplate> getLoadedTemplates() {
		return new ArrayList<>(loadedTemplates.values());
	}

	public static Set<String> getTemplates() {
		return allTemplateNames;
	}

	public static Set<String> getSurvivalTemplates() {
		return survivalTemplateNames;
	}

	public static boolean templateExists(String name) {
		return lookupStore().containsKey(name);
	}

	public static void registerObserver(ITemplateObserver observer) {
		observers.add(observer);
	}

	public static void unregisterObserver(ITemplateObserver observer) {
		observers.remove(observer);
	}

	public interface ITemplateObserver {
		void notifyTemplateChange(StructureTemplate template);
	}
}
