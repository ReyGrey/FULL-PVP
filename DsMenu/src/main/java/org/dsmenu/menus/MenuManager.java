package org.dsmenu.menus;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.dsmenu.DsMenuPlugin;
import org.dsmenu.util.Tasks;

/**
 * Carga, registra comandos y abre menús de inventario, diálogos nativos y formularios de Bedrock.
 */
public final class MenuManager {
   private final DsMenuPlugin plugin;
   private final Map<String, Menu> menus = new TreeMap<>();
   private final List<String> registered = new ArrayList<>();
   private final Set<UUID> switching = ConcurrentHashMap.newKeySet();
   private final Map<UUID, long[]> guard = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastOpen = new ConcurrentHashMap<>();
   /** Último diálogo o formulario mostrado (no tienen InventoryHolder). */
   private final Map<UUID, String> nonInventory = new ConcurrentHashMap<>();
   private final DialogRenderer dialogs;
   private final BedrockForms bedrock;
   private volatile boolean silent;

   public MenuManager(DsMenuPlugin plugin) {
      this.plugin = plugin;
      this.dialogs = new DialogRenderer(plugin);
      this.bedrock = new BedrockForms(plugin);
   }

   public boolean isSwitching(UUID id) {
      return this.switching.contains(id);
   }

   public boolean isSilent() {
      return this.silent;
   }

   public synchronized Menu get(String id) {
      return id == null ? null : this.menus.get(id.toLowerCase(Locale.ROOT));
   }

   public synchronized boolean exists(String id) {
      return this.menus.containsKey(id);
   }

   public synchronized Collection<Menu> all() {
      return new ArrayList<>(this.menus.values());
   }

   /** Id del menú que el jugador tiene abierto (inventario, diálogo o formulario). */
   public String currentMenu(Player p) {
      if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder h) {
         return h.menu.id;
      } else {
         return this.nonInventory.get(p.getUniqueId());
      }
   }

   public void forget(UUID id) {
      this.nonInventory.remove(id);
      this.guard.remove(id);
      this.lastOpen.remove(id);
   }

   public synchronized void loadAll() {
      this.closeAll();
      this.menus.clear();
      this.plugin.conditions().clearCache();
      this.plugin.items().clearWarnings();

      for (File f : this.plugin.storage().files()) {
         String id = f.getName().substring(0, f.getName().length() - 4).toLowerCase(Locale.ROOT);

         try {
            YamlConfiguration y = new YamlConfiguration();
            y.load(f);
            this.menus.put(id, Menu.load(id, y));
         } catch (Exception var7) {
            this.plugin.getLogger().warning("No se pudo cargar el menú '" + f.getName() + "': " + var7.getMessage());
         }
      }

      this.registerCommands();
      this.plugin.getLogger().info(this.menus.size() + " menú(s) cargado(s).");
   }

   public void closeAll() {
      this.silent = true;

      try {
         for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder) {
               p.closeInventory();
            }
         }
      } catch (RuntimeException var5) {
      } finally {
         this.silent = false;
      }
   }

   public synchronized void shutdown() {
      this.closeAll();
      this.unregisterCommands();
      this.menus.clear();
   }

   public synchronized void save(Menu m) throws IOException {
      this.plugin.storage().save(m);
      this.menus.put(m.id, m.copy());
      this.plugin.conditions().clearCache();
      this.registerCommands();
   }

   public synchronized void delete(String id) throws IOException {
      this.plugin.storage().delete(id);
      this.menus.remove(id);
      this.registerCommands();
   }

   private void unregisterCommands() {
      CommandMap map = Bukkit.getCommandMap();

      for (String n : this.registered) {
         map.getKnownCommands().remove(n);
         map.getKnownCommands().remove("dsmenu:" + n);
      }

      this.registered.clear();
   }

   private void registerCommands() {
      CommandMap map = Bukkit.getCommandMap();
      this.unregisterCommands();
      if (this.plugin.getConfig().getBoolean("register-menu-commands", true)) {
         for (Menu m : this.menus.values()) {
            List<String> names = new ArrayList<>();
            if (m.openCommand != null && !m.openCommand.isBlank()) {
               names.add(m.openCommand);
            }

            names.addAll(m.aliases);

            for (String raw : names) {
               String n = raw.trim().toLowerCase(Locale.ROOT).replaceFirst("^/", "");
               if (!n.isEmpty() && !n.contains(" ") && !this.registered.contains(n)) {
                  if (map.getCommand(n) != null) {
                     this.plugin.getLogger().warning("Comando '/" + n + "' del menú '" + m.id + "' ya existe en otro plugin; se omite.");
                  } else {
                     map.register("dsmenu", new MenuManager.OpenCommand(n, m.id));
                     this.registered.add(n);
                  }
               }
            }
         }
      }

      for (Player p : Bukkit.getOnlinePlayers()) {
         Tasks.player(p, p::updateCommands);
      }
   }

   /** Abre un menú comprobando permisos, condiciones y requisitos de apertura. */
   public void open(Player p, Menu m) {
      this.open(p, m, true);
   }

   public void open(Player p, Menu m, boolean checks) {
      if (checks && !this.canOpen(p, m)) {
         return;
      }

      if (checks && this.plugin.getConfig().getBoolean("log-opens", false)) {
         this.plugin.getLogger().info(p.getName() + " abrió el menú " + m.id);
      }

      if (this.plugin.integrations().isBedrock(p) && !"off".equalsIgnoreCase(m.bedrock)) {
         if (m.bedrock != null && !m.bedrock.isBlank() && !"auto".equalsIgnoreCase(m.bedrock)) {
            Menu alt = this.get(m.bedrock);
            if (alt != null && alt != m) {
               this.open(p, alt, false);
               return;
            }
         }

         boolean auto = "auto".equalsIgnoreCase(m.bedrock) || m.bedrock == null && this.plugin.getConfig().getBoolean("bedrock-auto-forms", false);
         if (auto && this.bedrock.show(p, m)) {
            this.afterOpen(p, m, true);
            return;
         }
      }

      if (m.isDialog()) {
         if (this.dialogs.show(p, m)) {
            this.afterOpen(p, m, true);
         }
      } else {
         this.openInventory(p, m);
      }
   }

   private boolean canOpen(Player p, Menu m) {
      if (m.permission != null && !m.permission.isBlank() && !p.hasPermission(m.permission) && !p.hasPermission("dsmenu.bypass")) {
         this.plugin.msg(p, this.plugin.message("no-permission-menu", "<red>No tienes permiso para abrir este menú."));
         return false;
      } else {
         long now = System.currentTimeMillis();
         long[] g = this.guard.computeIfAbsent(p.getUniqueId(), k -> new long[]{now, 0L});
         if (now - g[0] > 50L) {
            g[0] = now;
            g[1] = 0L;
         }

         if (++g[1] > 8L) {
            this.plugin.getLogger().warning("Bucle de apertura de menús detectado para " + p.getName());
            return false;
         } else {
            long cd = this.plugin.getConfig().getLong("open-cooldown-ms", 0L);
            Long last = this.lastOpen.get(p.getUniqueId());
            if (cd > 0L && last != null && now - last < cd) {
               return false;
            } else {
               this.lastOpen.put(p.getUniqueId(), now);
               if (!p.hasPermission("dsmenu.bypass") && !this.plugin.conditions().expression(p, m.conditions)) {
                  if (m.openDeny.isEmpty()) {
                     this.plugin.msg(p, this.plugin.message("conditions-failed", "<red>No cumples las condiciones para abrir este menú."));
                  } else {
                     this.plugin.actions().run(p, m.openDeny);
                  }

                  return false;
               } else if (!this.plugin.conditions().testAndConsume(p, m.openReq, "AND")) {
                  this.plugin.actions().run(p, m.openDeny);
                  return false;
               } else {
                  return true;
               }
            }
         }
      }
   }

   private void afterOpen(Player p, Menu m, boolean nonInv) {
      if (nonInv) {
         this.nonInventory.put(p.getUniqueId(), m.id);
      } else {
         this.nonInventory.remove(p.getUniqueId());
      }

      if (m.openSound != null && !m.openSound.isBlank()) {
         this.plugin.actions().sound(p, m.openSound);
      }

      this.plugin.actions().run(p, m.openActions);
   }

   private void openInventory(Player p, Menu m) {
      MenuHolder h = new MenuHolder(m, p);
      Inventory inv = null;
      if (m.inventoryType != null && !m.inventoryType.isBlank()) {
         try {
            InventoryType t = InventoryType.valueOf(m.inventoryType.trim().toUpperCase(Locale.ROOT));
            if (t.isCreatable()) {
               inv = Bukkit.createInventory(h, t, this.plugin.text().parse(p, m.title));
            }
         } catch (IllegalArgumentException var6) {
            this.plugin.getLogger().warning("inventory-type no válido en '" + m.id + "': " + m.inventoryType);
         }
      }

      if (inv == null) {
         inv = Bukkit.createInventory(h, m.size(), this.plugin.text().parse(p, m.title));
      }

      h.inv = inv;
      this.render(h);
      this.switching.add(p.getUniqueId());

      try {
         p.openInventory(inv);
      } finally {
         this.switching.remove(p.getUniqueId());
      }

      this.afterOpen(p, m, false);
      if (m.updateTicks > 0) {
         long t = Math.max(this.plugin.getConfig().getInt("min-update-ticks", 10), m.updateTicks);
         h.task = Tasks.playerTimer(p, t, t, task -> {
            if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder(false) == h) {
               this.render(h);
            } else {
               task.cancel();
            }
         });
      }
   }

   /** Cierra el inventario de menú actual sin borrar el historial ni lanzar close-actions (cambio de menú). */
   void closeForSwitch(Player p) {
      if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder) {
         this.switching.add(p.getUniqueId());

         try {
            p.closeInventory();
         } finally {
            this.switching.remove(p.getUniqueId());
         }
      }
   }

   /** ¿Se muestra este objeto a este jugador en esta página? */
   public boolean visible(Player p, Menu.Item it, int page) {
      return (it.page == 0 || it.page == page)
         && this.plugin.conditions().expression(p, it.conditions)
         && this.plugin.conditions().test(p, it.viewReq, it.reqMode);
   }

   public void render(MenuHolder h) {
      Player p = h.player;
      Inventory inv = h.inv;
      ItemStack[] contents = new ItemStack[inv.getSize()];
      h.slots.clear();
      Menu.Item fill = null;

      for (Menu.Item it : h.menu.byPriority()) {
         if (this.visible(p, it, h.page)) {
            if (it.isFill()) {
               fill = it;
            }

            boolean placed = false;
            ItemStack st = null;

            for (int s : it.slots) {
               if (s >= 0 && s < contents.length) {
                  if (st == null) {
                     st = this.plugin.items().build(p, it);
                  }

                  contents[s] = placed ? st.clone() : st;
                  placed = true;
                  h.slots.put(s, it);
               }
            }
         }
      }

      if (fill != null) {
         ItemStack st = this.plugin.items().build(p, fill);

         for (int i = 0; i < contents.length; i++) {
            if (contents[i] == null) {
               contents[i] = st.clone();
               h.slots.put(i, fill);
            }
         }
      }

      inv.setContents(contents);
   }

   /** Lógica de clic compartida por inventarios y formularios de Bedrock. */
   public void click(Player p, Menu.Item it, ClickKind kind) {
      List<String> list = new ArrayList<>();
      if (this.plugin.conditions().testAndConsume(p, it.clickReq, it.reqMode)) {
         list.addAll(it.actions);
         switch (kind) {
            case LEFT:
               list.addAll(it.left);
               break;
            case RIGHT:
               list.addAll(it.right);
               break;
            case SHIFT_LEFT:
               list.addAll(it.shiftLeft.isEmpty() ? it.left : it.shiftLeft);
               break;
            case SHIFT_RIGHT:
               list.addAll(it.shiftRight.isEmpty() ? it.right : it.shiftRight);
               break;
            case MIDDLE:
               list.addAll(it.middle);
            case OTHER:
         }
      } else {
         list.addAll(it.deny);
      }

      this.plugin.actions().run(p, list);
   }

   public enum ClickKind {
      LEFT,
      RIGHT,
      SHIFT_LEFT,
      SHIFT_RIGHT,
      MIDDLE,
      OTHER;
   }

   private final class OpenCommand extends Command {
      private final String menuId;

      OpenCommand(String name, String menuId) {
         super(name);
         this.menuId = menuId;
         this.setDescription("Abre el menú " + menuId);
      }

      @Override
      public boolean execute(CommandSender sender, String label, String[] args) {
         if (sender instanceof Player p) {
            Menu m = MenuManager.this.get(this.menuId);
            if (m != null) {
               MenuManager.this.plugin.nav().clear(p.getUniqueId());
               MenuManager.this.open(p, m);
            }
         } else {
            sender.sendMessage("Solo jugadores.");
         }

         return true;
      }
   }
}
