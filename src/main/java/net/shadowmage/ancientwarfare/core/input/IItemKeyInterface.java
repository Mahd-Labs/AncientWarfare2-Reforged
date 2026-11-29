package net.shadowmage.ancientwarfare.core.input;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/*
 * should be implemented by items that can receive server-side alternate key-action events
 * the key is determined client-side, so the item need only react to it -- should replace
 * any current instances of using left-click on items (as it is buggy as all hell)
 *
 * @author Shadowmage
 */
public interface IItemKeyInterface {

	enum ItemAltFunction {
		ALT_FUNCTION_1,
		ALT_FUNCTION_2,
		ALT_FUNCTION_3,
		ALT_FUNCTION_4,
		ALT_FUNCTION_5
	}

	/*
	 * called client side before sending packet to server
	 * return true to send packet
	 *
	 * @param key the number of alt-use key that is being pressed
	 * @return true to send activation packet to client
	 */
	boolean onKeyActionClient(Player player, ItemStack stack, ItemAltFunction altFunction);

	/*
	 * called client side before onKeyActionClient, for the main-hand item only: true means the key press belongs to
	 * something else of this item (for example its own key binding on the same key), so neither this item's alt
	 * function nor the off-hand item's runs
	 */
	default boolean claimsKeyClient(Player player, ItemStack stack, ItemAltFunction altFunction) {
		return false;
	}

	/*
	 * called server-side when a client presses the key that is bound to alternate item-use function
	 *
	 * @param player the player using the item
	 * @param stack  the item stack that is in-use
	 * @param key    the number of alt-use key that is being pressed
	 */
	void onKeyAction(Player player, ItemStack stack, ItemAltFunction altFunction);

}
