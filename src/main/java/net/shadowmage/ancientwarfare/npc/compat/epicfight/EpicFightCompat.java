package net.shadowmage.ancientwarfare.npc.compat.epicfight;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.core.entity.AWEntityRegistry;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;
import yesman.epicfight.api.event.EpicFightEventHooks;
import yesman.epicfight.api.event.types.registry.EntityPatchRegistryEvent;
import yesman.epicfight.gameasset.Armatures;

import java.util.ArrayList;
import java.util.List;

/*
 * Optional Epic Fight compatibility (the "way C" design: an optional bridge loaded only when Epic Fight is present).
 * Loaded only when the mod "epicfight" is installed: AncientWarfareNPC calls init() behind ModList.isLoaded, and no
 * other class outside this package names an Epic Fight class, so the mod runs without Epic Fight.
 *
 * Patched: the melee fighting types only, aw_npc_combat (owned soldiers, commanders, medics, engineers; owned archers
 * share the type but keep our bow goal, see EpicFightNpcPatch) and faction.soldier, faction.leader and their elites.
 * Not patched: archers' and mounted types, siege engineers, workers, couriers, traders, priests, bards, civilians,
 * spellcasters. Epic Fight only swings: our targeting, chase and leash, orders, food and upkeep goals stay; per-swing
 * experience is granted by the patch; level damage applies because Epic Fight's hit calls our doHurtTarget.
 *
 * Switch: server config ancientwarfare-epicfight-server.toml (config/ folder in NeoForge 21.1, synced to clients), key
 * npc_combat_animations, default false. Read when an NPC is created or loaded (rejoin or reload after changing it).
 * Animations are referred to by Epic Fight's own ids; no Epic Fight asset is copied.
 */
public final class EpicFightCompat {
	public static final String MOD_ID = "epicfight";
	public static final String[] PATCHED_TYPES = {AWEntityRegistry.NPC_COMBAT, AWEntityRegistry.NPC_FACTION_SOLDIER, AWEntityRegistry.NPC_FACTION_COMMANDER,
			AWEntityRegistry.NPC_FACTION_SOLDIER_ELITE, AWEntityRegistry.NPC_FACTION_LEADER_ELITE};

	private static final ModConfigSpec SPEC;
	private static final ModConfigSpec.BooleanValue ENABLED_VALUE;
	//public for GameTests; set from the config when it loads
	public static boolean enabled = false;

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
		ENABLED_VALUE = builder.comment("Epic Fight animations for combat NPCs\nDefault=false\n"
						+ "Needs Epic Fight installed on the server and on every client; without Epic Fight this key does nothing.\n"
						+ "When true, NPCs that fight in melee (player-owned soldiers, commanders and medics; faction soldiers and leaders)\nattack with Epic Fight's animations; "
						+ "their targeting, orders, guard, patrol, follow, food and levels stay Ancient Warfare's. Archers, mounted NPCs,\n"
						+ "siege engineers and non-combat NPCs are not changed. Takes effect for NPCs created or loaded after the change\n"
						+ "(rejoin or reload the world). Off by default: not yet watched in a game.")
				.define("npc_combat_animations", false);
		SPEC = builder.build();
	}

	private EpicFightCompat() {}

	public static void init(IEventBus modBus, ModContainer container) {
		container.registerConfig(ModConfig.Type.SERVER, SPEC, "ancientwarfare-epicfight-server.toml");
		modBus.addListener(ModConfigEvent.Loading.class, e -> onConfig(e.getConfig()));
		modBus.addListener(ModConfigEvent.Reloading.class, e -> onConfig(e.getConfig()));
		modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(EpicFightCompat::registerArmatures));
		//registered at mod construction, before Epic Fight posts the registry event in its common setup
		EpicFightEventHooks.Registry.ENTITY_PATCH.registerEvent(EpicFightCompat::registerPatches);
		registerTests(modBus);
		AncientWarfare.LOG.info("Epic Fight found: optional combat NPC compat loaded (server config npc_combat_animations, default off)");
	}

	/* the compat's GameTests exist only with Epic Fight installed */
	private static void registerTests(IEventBus modBus) {
		modBus.addListener(net.neoforged.neoforge.event.RegisterGameTestsEvent.class, e -> e.register(EpicFightGameTests.class));
	}

	private static void onConfig(ModConfig config) {
		if (config.getSpec() == SPEC) {
			enabled = ENABLED_VALUE.get();
			AncientWarfare.LOG.info("Epic Fight compat: npc_combat_animations = {} ({})", enabled, config.getFileName());
		}
	}

	public static List<EntityType<?>> getPatchedTypes() {
		List<EntityType<?>> types = new ArrayList<>();
		for (String name : PATCHED_TYPES) {
			BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.fromNamespaceAndPath(AncientWarfare.MOD_ID, name.replace('.', '_'))).ifPresent(types::add); //ids
		}
		return types;
	}

	private static void registerArmatures() {
		for (EntityType<?> type : getPatchedTypes()) {
			Armatures.registerEntityTypeArmature(type, Armatures.BIPED);
		}
	}

	private static void registerPatches(EntityPatchRegistryEvent event) {
		for (EntityType<?> type : getPatchedTypes()) {
			//no patch at all while the key is off: the NPC stays exactly as without Epic Fight
			registerPatch(event, type);
		}
	}

	/*
	 * Key off: what Epic Fight gives a mob type it has no patch for (GlobalMobPatch while its "global stun" game rule is
	 * on, else nothing), so the NPC is treated exactly as without this compat.
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void registerPatch(EntityPatchRegistryEvent event, EntityType<?> type) {
		java.util.function.Function factory = entity -> {
			NpcBase npc = (NpcBase) entity;
			if (enabled) {
				return new EpicFightNpcPatch(npc);
			}
			return npc.level() != null && yesman.epicfight.world.gamerule.EpicFightGameRules.GLOBAL_STUN.getRuleValue(npc.level()) ? new yesman.epicfight.world.capabilities.entitypatch.GlobalMobPatch(npc) : null;
		};
		event.registerEntityPatchUnsafe((EntityType<NpcBase>) type, factory);
	}

}
