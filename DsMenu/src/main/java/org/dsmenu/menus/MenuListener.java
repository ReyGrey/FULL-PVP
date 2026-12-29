package org.dsmenu.menus;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.dsmenu.DsMenuPlugin;
import org.dsmenu.util.Tasks;

public final class MenuListener implements Listener {
   private final DsMenuPlugin plugin;
   private final Map<UUID, Long> last = new ConcurrentHashMap<>();

   public MenuListener(DsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   private static MenuManager.ClickKind kind(ClickType c) {
      return switch (c) {
         case LEFT -> MenuManager.ClickKind.LEFT;
         case RIGHT -> MenuManager.ClickKind.RIGHT;
         case SHIFT_LEFT -> MenuManager.ClickKind.SHIFT_LEFT;
         case SHIFT_RIGHT -> MenuManager.ClickKind.SHIFT_RIGHT;
         case MIDDLE -> MenuManager.ClickKind.MIDDLE;
         default -> MenuManager.ClickKind.OTHER;
      };
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void onClick(InventoryClickEvent e) {
      if (e.getView().getTopInventory().getHolder(false) instanceof MenuHolder h && e.getWhoClicked() instanceof Player p) {
         boolean top = e.getClickedInventory() != null && e.getClickedInventory().equals(e.getView().getTopInventory());
         if (h.menu.lock
            || top
            || e.isShiftClick()
            || e.getAction() == InventoryAction.COLLECT_TO_CURSOR
            || e.getClick() == ClickType.NUMBER_KEY
            || e.getAction() == InventoryAction.HOTBAR_SWAP) {
            e.setCancelled(true);
         }

         if (e.getClickedInventory() == null) {
            if (!h.menu.outsideActions.isEmpty() && this.cooldown(p)) {
               List<String> acts = h.menu.outsideActions;
               Tasks.player(p, () -> {
                  if (p.isOnline()) {
                     this.plugin.actions().run(p, acts);
                  }
               });
            }
         } else if (top) {
            Menu.Item it = h.slots.get(e.getSlot());
            if (it != null && this.cooldown(p)) {
               MenuManager.ClickKind k = kind(e.getClick());
               Tasks.player(p, () -> {
                  if (p.isOnline()) {
                     this.plugin.menus().click(p, it, k);
                  }
               });
            }
         }
      }
   }

   private boolean cooldown(Player p) {
      long now = System.currentTimeMillis();
      long cd = this.plugin.getConfig().getLong("click-cooldown-ms", 150L);
      Long prev = this.last.get(p.getUniqueId());
      if (prev != null && now - prev < cd) {
         return false;
      } else {
         this.last.put(p.getUniqueId(), now);
         return true;
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void onDrag(InventoryDragEvent e) {
      if (e.getView().getTopInventory().getHolder(false) instanceof MenuHolder h) {
         int size = e.getView().getTopInventory().getSize();
         if (h.menu.lock || e.getRawSlots().stream().anyMatch(s -> s < size)) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler
   public void onClose(InventoryCloseEvent e) {
      if (e.getInventory().getHolder(false) instanceof MenuHolder h) {
         h.cancelTask();
         Player p = h.player;
         if (!this.plugin.menus().isSwitching(p.getUniqueId())) {
            this.plugin.nav().clear(p.getUniqueId());
            if (!this.plugin.menus().isSilent() && this.plugin.isEnabled() && !h.menu.closeActions.isEmpty()) {
               List<String> acts = h.menu.closeActions;
               Tasks.player(p, () -> {
                  if (p.isOnline()) {
                     this.plugin.actions().run(p, acts);
                  }
               });
            }
         }
      }
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent e) {
      this.plugin.data().remember(e.getPlayer());
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      UUID id = e.getPlayer().getUniqueId();
      this.last.remove(id);
      this.plugin.nav().clear(id);
      this.plugin.menus().forget(id);
   }
}
