package org.dsmenu.menus;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class MenuHolder implements InventoryHolder {
   public final Menu menu;
   public final Player player;
   public int page = 1;
   public Inventory inv;
   public final Map<Integer, Menu.Item> slots = new HashMap<>();
   public ScheduledTask task;

   public MenuHolder(Menu menu, Player player) {
      this.menu = menu;
      this.player = player;
   }

   @Override
   public Inventory getInventory() {
      return this.inv;
   }

   public void cancelTask() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }
}
