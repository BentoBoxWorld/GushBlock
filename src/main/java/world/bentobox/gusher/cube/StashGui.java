package world.bentobox.gusher.cube;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.eclipse.jdt.annotation.NonNull;

import net.kyori.adventure.text.Component;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;

/**
 * The sticky stash GUI (spec §7): /gush stash opens the island's virtual
 * inventory as a chest view. Contents move to the view on open and whatever
 * remains moves back to the stash on close, so items live in exactly one
 * place at a time.
 *
 * @author tastybento
 */
public class StashGui implements Listener {

    /** Double-chest size. Stash overflow beyond this stays in the stash. */
    private static final int SIZE = 54;

    private final Gusher addon;

    public StashGui(Gusher addon) {
        this.addon = addon;
    }

    /**
     * Marker holder tying an open view back to its island.
     */
    private record StashHolder(Island island) implements InventoryHolder {
        @Override
        public @NonNull Inventory getInventory() {
            // Never used; the view keeps its own reference
            throw new UnsupportedOperationException();
        }
    }

    /**
     * Open the island's stash for a player.
     *
     * @param player the player
     * @param island the island
     */
    public void open(Player player, Island island) {
        GusherIslandData data = addon.getIslandData(island);
        Inventory inventory = Bukkit.createInventory(new StashHolder(island), SIZE,
                Component.text("Sticky stash"));
        List<ItemStack> stash = data.getStickyStash();
        int moved = 0;
        while (!stash.isEmpty() && moved < SIZE) {
            inventory.setItem(moved++, stash.remove(0));
        }
        addon.getIslandDataManager().save(island);
        player.openInventory(inventory);
        addon.getDebug().log(() -> "Stash opened for " + player.getName() + " on island " + island.getUniqueId()
                + ": " + inventory.getContents().length + " slots shown, " + stash.size() + " overflow stacks");
    }

    /**
     * Return whatever the player left in the view to the stash.
     * @param e the event
     */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof StashHolder holder)) {
            return;
        }
        GusherIslandData data = addon.getIslandData(holder.island());
        int returned = 0;
        for (ItemStack stack : e.getInventory().getContents()) {
            if (stack != null && !stack.getType().isAir()) {
                data.getStickyStash().add(stack);
                returned++;
            }
        }
        addon.getIslandDataManager().save(holder.island());
        int total = returned;
        addon.getDebug().log(() -> "Stash closed on island " + holder.island().getUniqueId() + ": " + total
                + " stacks returned");
    }
}
