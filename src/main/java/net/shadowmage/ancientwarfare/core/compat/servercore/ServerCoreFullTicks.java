package net.shadowmage.ancientwarfare.core.compat.servercore;

import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import net.shadowmage.ancientwarfare.core.config.AWCoreStatics;

/*
 * ServerCore's activation range lets an entity with no player within 16 blocks tick only once a second. Our NPCs,
 * siege vehicles and their missiles would then walk, work, aim and fly 20 times slower out of a player's sight.
 * ServerCore leaves every entity that carries the scoreboard tag "exclude_ear" out of its activation range: it checks
 * the tag when the tag is added and again at the end of Entity.load. No class of ServerCore is used here, only the
 * tag name, so the mod has no dependency on it.
 *
 * - created (own constructor, server side): the tag is added when ServerCore is loaded and the switch is on;
 * - loaded (start of readAdditionalSaveData, which Entity.load calls after it has read the saved tags and before
 *   ServerCore looks at them): switch on and ServerCore loaded -> tag added (entities saved before this existed get it);
 *   switch off -> the tag is removed, so turning the switch off really undoes it from the next load on.
 * An entity that is already loaded keeps ServerCore's decision until it is loaded again (chunk reload or restart).
 */
public final class ServerCoreFullTicks {
	public static final String MOD_ID = "servercore";
	public static final String TAG = "exclude_ear";

	private static Boolean present;

	private ServerCoreFullTicks() {
	}

	public static boolean serverCorePresent() {
		if (present == null) {
			ModList mods = ModList.get();
			if (mods == null) {
				return false;
			}
			present = mods.isLoaded(MOD_ID);
		}
		return present;
	}

	public static void onCreated(Entity entity) {
		if (!entity.level().isClientSide && AWCoreStatics.serverCoreFullTicks && serverCorePresent()) {
			entity.addTag(TAG);
		}
	}

	public static void onLoad(Entity entity) {
		if (entity.level().isClientSide) {
			return;
		}
		if (!AWCoreStatics.serverCoreFullTicks) {
			entity.removeTag(TAG);
		}
		else if (serverCorePresent()) {
			entity.addTag(TAG);
		}
	}
}
