package dev.rsmenu.editor;

import com.destroystokyo.paper.profile.ProfileProperty;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import dev.rsmenu.RsMenuPlugin;
import dev.rsmenu.actions.Actions;
import dev.rsmenu.conditions.Conditions;
import dev.rsmenu.conditions.Expression;
import dev.rsmenu.menus.ItemFactory;
import dev.rsmenu.util.Tasks;
import dev.rsmenu.menus.Menu;
import dev.rsmenu.storage.Storage;
import dev.rsmenu.util.Style;
import dev.rsmenu.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

public final class Editor implements Listener {
   private static final String G = "<#33CCFF>";
   private final RsMenuPlugin plugin;
   private final ChatInput chat;
   private final Map<UUID, Editor.Session> sessions = new HashMap<>();
   private final Map<UUID, Long> toolCooldown = new HashMap<>();
   private final NamespacedKey toolKey;
   private final File hotbarDir;

   public Editor(RsMenuPlugin plugin, ChatInput chat) {
      this.plugin = plugin;
      this.chat = chat;
      this.toolKey = new NamespacedKey(plugin, "tool");
      this.hotbarDir = new File(plugin.getDataFolder(), "editor-hotbars");
   }

   @EventHandler
   public void onClick(InventoryClickEvent e) {
      if (e.getView().getTopInventory().getHolder() instanceof Editor.Screen s) {
         e.setCancelled(true);
         if (e.getClickedInventory() != null) {
            if (!e.getClickedInventory().equals(e.getView().getTopInventory())) {
               ItemStack clicked = e.getCurrentItem();
               Editor.Tool tool = this.toolOf(clicked);
               if (tool != null) {
                  if (e.getWhoClicked() instanceof Player tp && validToolClick(e.getClick()) && this.allowTool(tp)) {
                     this.runTool(tp, tool, e.getClick());
                  }
               } else {
                  if (s.picker != null && clicked != null && !clicked.getType().isAir()) {
                     s.picker.accept(clicked.clone());
                  }
               }
            } else {
               Consumer<InventoryClickEvent> h = s.handlers.get(e.getSlot());
               if (h != null) {
                  try {
                     if (e.getWhoClicked() instanceof Player cp) {
                        this.plugin.actions().sound(cp, this.plugin.style().clickSound);
                     }

                     h.accept(e);
                  } catch (Exception var7) {
                     this.plugin.getLogger().warning("Error en el editor: " + var7);
                     var7.printStackTrace();
                  }
               }
            }
         }
      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent e) {
      if (e.getView().getTopInventory().getHolder() instanceof Editor.Screen) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      this.endSession(e.getPlayer());
      this.toolCooldown.remove(e.getPlayer().getUniqueId());
   }

   private Editor.Tool toolOf(ItemStack st) {
      if (st != null && !st.getType().isAir() && st.hasItemMeta()) {
         String id = (String)st.getItemMeta().getPersistentDataContainer().get(this.toolKey, PersistentDataType.STRING);
         if (id == null) {
            return null;
         } else {
            try {
               return Editor.Tool.valueOf(id);
            } catch (IllegalArgumentException var4) {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   private boolean isTool(ItemStack st) {
      return this.toolOf(st) != null;
   }

   private ItemStack toolItem(Editor.Tool t, Editor.Session ss) {
      Menu m = ss == null ? null : ss.menu;
      List<String> lore = new ArrayList<>();
      switch (t) {
         case EDITOR:
            lore.add("<gray>Abre el editor con todos los objetos.");
            lore.add("<dark_gray>Clic derecho: abrir");
            break;
         case TITLE:
            lore.add("<gray>Actual: <reset>" + (m == null ? "-" : m.title));
            lore.add("<dark_gray>Clic derecho: editar");
            break;
         case ROWS:
            lore.add("<gray>Filas: <white>" + (m == null ? "-" : m.rows) + " <dark_gray>(máx. 6)");
            lore.add("<gray>Izq: <white>+1 <gray>· Der: <white>-1");
            break;
         case COMMAND:
            lore.add("<gray>Actual: <white>" + (m != null && m.openCommand != null ? "/" + m.openCommand : "-"));
            lore.add("<dark_gray>Clic derecho: editar (\"-\" quita)");
            break;
         case OPTIONS:
            lore.add("<gray>Bloqueo: " + onoff(m != null && m.lock) + " <dark_gray>(izq)");
            lore.add("<gray>Permiso: <white>" + (m != null && m.permission != null ? m.permission : "-") + " <dark_gray>(der)");
            lore.add("<gray>Actualizar cada: <white>" + (m == null ? 0 : m.updateTicks) + " ticks <dark_gray>(shift+izq)");
            lore.add("<gray>Sonido: <white>" + (m != null && m.openSound != null ? m.openSound : "-") + " <dark_gray>(shift+der)");
            break;
         case ACTIONS:
            lore.add("<gray>Izq: al abrir (" + (m == null ? 0 : m.openActions.size()) + ")");
            lore.add("<gray>Der: al cerrar (" + (m == null ? 0 : m.closeActions.size()) + ")");
            lore.add("<gray>Shift+izq: clic fuera del menú (" + (m == null ? 0 : m.outsideActions.size()) + ")");
            break;
         case ADVANCED:
            lore.add("<gray>Condiciones, requisitos de apertura,");
            lore.add("<gray>formulario de Bedrock y tipo de inventario.");
            lore.add("<dark_gray>Clic: abrir");
            break;
         case PREVIEW:
            lore.add("<gray>Abre la copia de trabajo (las acciones se ejecutan de verdad).");
            lore.add("<dark_gray>Clic derecho: abrir");
            break;
         case SAVE:
            lore.add(ss != null && ss.dirty ? "<yellow>Hay cambios sin guardar." : "<gray>Sin cambios.");
            lore.add("<dark_gray>Clic derecho: guardar");
            break;
         case EXIT:
            lore.add("<gray>Sale del editor y restaura tu hotbar.");
            lore.add("<dark_gray>Clic derecho: salir");
            break;
         case UNDO:
            lore.add("<gray>Recarga el menú desde disco.");
            lore.add("<dark_gray>Clic derecho: deshacer");
      }

      if (t.slot > 8) {
         lore.add("<gray>Úsalo con clic en tu inventario (E).");
      }

      lore.add("<dark_gray>Herramienta de RsMenu · no se puede mover ni tirar");
      ItemStack st = this.icon(t.mat, t.name, lore.toArray(new String[0]));
      ItemMeta meta = st.getItemMeta();
      meta.getPersistentDataContainer().set(this.toolKey, PersistentDataType.STRING, t.name());
      st.setItemMeta(meta);
      return st;
   }

   private void refreshTools(Player p) {
      Editor.Session ss = this.ss(p);
      if (ss != null) {
         PlayerInventory inv = p.getInventory();

         for (Editor.Tool t : Editor.Tool.values()) {
            if (this.isTool(inv.getItem(t.slot))) {
               inv.setItem(t.slot, this.toolItem(t, ss));
            }
         }
      }
   }

   private boolean allowTool(Player p) {
      long now = System.currentTimeMillis();
      Long prev = this.toolCooldown.get(p.getUniqueId());
      if (prev != null && now - prev < 200L) {
         return false;
      } else {
         this.toolCooldown.put(p.getUniqueId(), now);
         return true;
      }
   }

   private void giveTools(Player p, Editor.Session ss) {
      PlayerInventory inv = p.getInventory();

      for (Editor.Tool t : Editor.Tool.values()) {
         ItemStack cur = inv.getItem(t.slot);
         if (!this.isTool(cur)) {
            if (cur != null && !cur.getType().isAir()) {
               if (ss.saved.containsKey(t.slot)) {
                  this.giveOrDrop(p, cur.clone());
               } else {
                  ss.saved.put(t.slot, cur.clone());
               }
            }

            inv.setItem(t.slot, this.toolItem(t, ss));
         }
      }

      this.writeBackup(p.getUniqueId(), ss.saved);
   }

   private void giveOrDrop(Player p, ItemStack it) {
      for (ItemStack left : p.getInventory().addItem(new ItemStack[]{it}).values()) {
         p.getWorld().dropItemNaturally(p.getLocation(), left);
      }
   }

   private void restoreTools(Player p, Map<Integer, ItemStack> saved) {
      PlayerInventory inv = p.getInventory();

      for (int i = 0; i < inv.getSize(); i++) {
         if (this.isTool(inv.getItem(i))) {
            inv.setItem(i, null);
         }
      }

      if (this.isTool(inv.getItemInOffHand())) {
         inv.setItemInOffHand(null);
      }

      if (this.isTool(p.getItemOnCursor())) {
         p.setItemOnCursor(null);
      }

      for (Entry<Integer, ItemStack> en : saved.entrySet()) {
         ItemStack cur = inv.getItem(en.getKey());
         if (cur != null && !cur.getType().isAir()) {
            this.giveOrDrop(p, en.getValue());
         } else {
            inv.setItem(en.getKey(), en.getValue());
         }
      }

      p.updateInventory();
   }

   private File backupFile(UUID id) {
      return new File(this.hotbarDir, id + ".yml");
   }

   private void writeBackup(UUID id, Map<Integer, ItemStack> saved) {
      File f = this.backupFile(id);
      if (saved.isEmpty()) {
         f.delete();
      } else {
         YamlConfiguration y = new YamlConfiguration();
         saved.forEach((slot, it) -> y.set("slots." + slot, it));

         try {
            this.hotbarDir.mkdirs();
            y.save(f);
         } catch (IOException var6) {
            this.plugin.getLogger().warning("No se pudo guardar la copia de la hotbar de " + id + ": " + var6.getMessage());
         }
      }
   }

   private Map<Integer, ItemStack> readBackup(File f) {
      Map<Integer, ItemStack> out = new HashMap<>();
      YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
      ConfigurationSection sec = y.getConfigurationSection("slots");
      if (sec == null) {
         return out;
      } else {
         for (String k : sec.getKeys(false)) {
            try {
               ItemStack it = sec.getItemStack(k);
               if (it != null) {
                  out.put(Integer.parseInt(k), it);
               }
            } catch (NumberFormatException var8) {
            }
         }

         return out;
      }
   }

   private void endSession(Player p) {
      Editor.Session ss = this.sessions.remove(p.getUniqueId());
      if (ss != null) {
         this.restoreTools(p, ss.saved);
      }

      this.backupFile(p.getUniqueId()).delete();
   }

   public void shutdown() {
      for (UUID id : new ArrayList<>(this.sessions.keySet())) {
         Player p = Bukkit.getPlayer(id);
         if (p != null) {
            this.endSession(p);
         }
      }

      this.sessions.clear();
   }

   private static boolean validToolClick(ClickType c) {
      return c == ClickType.LEFT || c == ClickType.RIGHT || c == ClickType.SHIFT_LEFT || c == ClickType.SHIFT_RIGHT;
   }

   private void runTool(Player p, Editor.Tool t, ClickType c) {
      Editor.Session ss = this.ss(p);
      if (ss != null) {
         Menu m = ss.menu;
         boolean gui = p.getOpenInventory().getTopInventory().getHolder() instanceof Editor.Screen;
         Runnable back = gui ? () -> this.openEditor(p) : null;
         boolean right = c.isRightClick();
         switch (t) {
            case EDITOR:
               this.openEditor(p);
               break;
            case TITLE:
               this.editText(p, "Nuevo título (MiniMessage).", m.title, true, v -> null, v -> {
                  m.title = v;
                  this.touch(p);
               }, back);
               break;
            case ROWS:
               int n = Math.max(1, Math.min(6, m.rows + (right ? -1 : 1)));
               if (n != m.rows) {
                  m.rows = n;
                  this.touch(p);
               }

               if (gui) {
                  this.openEditor(p);
               } else {
                  this.plugin.msg(p, "<gray>Filas: <white>" + m.rows);
               }
               break;
            case COMMAND:
               this.editText(
                  p,
                  "Comando de apertura (sin /).",
                  m.openCommand,
                  false,
                  v -> !v.equals("-") && !v.matches("[A-Za-z0-9_-]{1,32}") ? "Solo letras, números, - y _." : null,
                  v -> {
                     m.openCommand = v.equals("-") ? null : v.toLowerCase(Locale.ROOT);
                     this.touch(p);
                  },
                  back
               );
               break;
            case OPTIONS:
               if (c == ClickType.SHIFT_RIGHT) {
                  this.editText(p, "Sonido al abrir (ej: block.note_block.pling). \"-\" quita.", m.openSound, false, v -> null, v -> {
                     m.openSound = v.equals("-") ? null : v;
                     this.touch(p);
                  }, back);
               } else if (c == ClickType.SHIFT_LEFT) {
                  this.editText(
                     p,
                     "Ticks entre actualizaciones (0 = desactivado).",
                     String.valueOf(m.updateTicks),
                     false,
                     v -> v.matches("\\d{1,5}") ? null : "Número entero.",
                     v -> {
                        m.updateTicks = Integer.parseInt(v);
                        this.touch(p);
                     },
                     back
                  );
               } else if (right) {
                  this.editText(p, "Permiso para abrir el menú (\"-\" quita).", m.permission, false, v -> null, v -> {
                     m.permission = v.equals("-") ? null : v;
                     this.touch(p);
                  }, back);
               } else {
                  m.lock = !m.lock;
                  this.touch(p);
                  if (gui) {
                     this.openEditor(p);
                  } else {
                     this.plugin.msg(p, "<gray>Bloqueo: " + onoff(m.lock));
                  }
               }
               break;
            case ADVANCED:
               this.openAdvanced(p);
               break;
            case ACTIONS:
               if (c == ClickType.SHIFT_LEFT) {
                  this.openListEditor(p, "Clic fuera", m.outsideActions, false, v -> this.actionError(p, v), 0, () -> this.openEditor(p));
               } else if (right) {
                  this.openListEditor(p, "Al cerrar", m.closeActions, false, v -> this.actionError(p, v), 0, () -> this.openEditor(p));
               } else {
                  this.openListEditor(p, "Al abrir", m.openActions, false, v -> this.actionError(p, v), 0, () -> this.openEditor(p));
               }
               break;
            case PREVIEW:
               this.preview(p);
               break;
            case SAVE:
               this.save(p, gui);
               break;
            case EXIT:
               if (ss.dirty && !ss.confirmExit) {
                  ss.confirmExit = true;
                  this.plugin.msg(p, "<yellow>Tienes cambios sin guardar. Usa Salir otra vez para descartarlos.");
                  return;
               }

               this.endSession(p);
               if (gui) {
                  this.openMain(p);
               }

               this.plugin.msg(p, "<gray>Saliste del editor. Tu hotbar fue restaurada.");
               break;
            case UNDO:
               this.undo(p);
               if (gui) {
                  this.openEditor(p);
               } else {
                  this.plugin.msg(p, "<gray>Cambios descartados (menú recargado desde disco).");
               }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onToolInteract(PlayerInteractEvent e) {
      if (e.getHand() == EquipmentSlot.HAND) {
         Editor.Tool t = this.toolOf(e.getItem());
         if (t != null) {
            e.setCancelled(true);
            e.setUseItemInHand(Result.DENY);
            e.setUseInteractedBlock(Result.DENY);
            Action a = e.getAction();
            boolean right = a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK;
            boolean left = a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK;
            if (right || left) {
               Player p = e.getPlayer();
               if (this.allowTool(p)) {
                  boolean shift = p.isSneaking();
                  ClickType c = right ? (shift ? ClickType.SHIFT_RIGHT : ClickType.RIGHT) : (shift ? ClickType.SHIFT_LEFT : ClickType.LEFT);
                  Tasks.player(p, () -> {
                     if (p.isOnline()) {
                        this.runTool(p, t, c);
                     }
                  });
               }
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onToolAttack(EntityDamageByEntityEvent e) {
      if (e.getDamager() instanceof Player p && this.isTool(p.getInventory().getItemInMainHand())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onToolEntity(PlayerInteractEntityEvent e) {
      if (this.isTool(e.getPlayer().getInventory().getItem(e.getHand()))) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onToolPlace(BlockPlaceEvent e) {
      if (this.isTool(e.getItemInHand())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onToolDrop(PlayerDropItemEvent e) {
      if (this.isTool(e.getItemDrop().getItemStack())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onToolSwap(PlayerSwapHandItemsEvent e) {
      if (this.isTool(e.getMainHandItem()) || this.isTool(e.getOffHandItem())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onToolProtect(InventoryClickEvent e) {
      if (!(e.getView().getTopInventory().getHolder() instanceof Editor.Screen)) {
         if (e.getWhoClicked() instanceof Player p) {
            Editor.Tool clicked = this.toolOf(e.getCurrentItem());
            boolean hit = clicked != null || this.isTool(e.getCursor());
            if (!hit && e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
               hit = this.isTool(p.getInventory().getItem(e.getHotbarButton()));
            }

            if (!hit && e.getClick() == ClickType.SWAP_OFFHAND) {
               hit = this.isTool(p.getInventory().getItemInOffHand());
            }

            if (hit) {
               e.setCancelled(true);
               ClickType c = e.getClick();
               if (clicked != null && e.getClickedInventory() instanceof PlayerInventory && this.ss(p) != null && validToolClick(c) && this.allowTool(p)) {
                  Tasks.player(p, () -> {
                     if (p.isOnline()) {
                        this.runTool(p, clicked, c);
                     }
                  });
               }
            }
         }
      }
   }

   @EventHandler
   public void onDeath(PlayerDeathEvent e) {
      e.getDrops().removeIf(this::isTool);
   }

   @EventHandler
   public void onRespawn(PlayerRespawnEvent e) {
      Player p = e.getPlayer();
      Tasks.player(p, () -> {
         Editor.Session ss = this.ss(p);
         if (ss != null && p.isOnline()) {
            this.giveTools(p, ss);
         }
      });
   }

   @EventHandler
   public void onJoin(PlayerJoinEvent e) {
      Player p = e.getPlayer();
      if (this.ss(p) == null) {
         File f = this.backupFile(p.getUniqueId());
         boolean had = f.exists();
         Map<Integer, ItemStack> saved = (Map<Integer, ItemStack>)(had ? this.readBackup(f) : new HashMap<>());
         boolean stray = false;

         for (ItemStack it : p.getInventory().getContents()) {
            if (this.isTool(it)) {
               stray = true;
               break;
            }
         }

         if (had || stray) {
            this.restoreTools(p, saved);
            f.delete();
            if (had) {
               this.plugin.msg(p, "<gray>Se restauró tu hotbar de antes del modo edición.");
            }
         }
      }
   }

   private Component title(String sub) {
      return this.plugin.text().parse(null, this.plugin.style().title(sub));
   }

   private Editor.Screen screen(String sub, int rows) {
      Editor.Screen s = new Editor.Screen();
      s.inv = Bukkit.createInventory(s, rows * 9, this.title(sub));
      return s;
   }

   /** Objeto con nombre y lore ya escritos con el diseño (sin transformar). */
   private ItemStack rawIcon(Material m, String name, String... lore) {
      ItemStack st = new ItemStack(m);
      ItemMeta meta = st.getItemMeta();
      meta.displayName(this.plugin.text().parse(null, name));
      if (lore.length > 0) {
         List<Component> l = new ArrayList<>();

         for (String x : lore) {
            l.add(this.plugin.text().parse(null, x));
         }

         meta.lore(l);
      }

      meta.addItemFlags(ItemFlag.values());
      st.setItemMeta(meta);
      return st;
   }

   /**
    * Objeto del editor con el diseño de modalidades.yml: nombre con degradado según su función,
    * lore con cabecera de marca, líneas "──ʚ Etiqueta valor" e indicaciones en azul.
    */
   private ItemStack icon(Material m, String name, String... lore) {
      List<String> body = new ArrayList<>();

      for (String x : lore) {
         body.add(this.styleLore(x));
      }

      return this.rawIcon(m, this.styleName(name), body.isEmpty() ? new String[0] : this.plugin.style().framed(body).toArray(new String[0]));
   }

   private static final java.util.regex.Pattern LABEL = java.util.regex.Pattern.compile("^([^<:]{1,40}):\\s*<(white|reset)>(.*)$");

   private String styleName(String n) {
      Style st = this.plugin.style();
      String rest;
      java.util.function.Function<String, String> f;
      if (n.startsWith("<#33CCFF><bold>")) {
         rest = n.substring(15);
         f = st::button;
      } else if (n.startsWith("<#33CCFF>")) {
         rest = n.substring(9);
         f = st::nav;
      } else if (n.startsWith("<red><bold>")) {
         rest = n.substring(11);
         f = st::danger;
      } else if (n.startsWith("<red>")) {
         rest = n.substring(5);
         f = st::danger;
      } else if (n.startsWith("<green><bold>")) {
         rest = n.substring(13);
         f = st::success;
      } else {
         return n;
      }

      int w = rest.indexOf("<white>");
      if (w < 0) {
         String sp = rest.indexOf(": <") > 0 ? rest.substring(0, rest.indexOf(": <")) : null;
         return sp == null ? f.apply(rest) : f.apply(sp) + rest.substring(sp.length() + 1);
      } else {
         String label = rest.substring(0, w).replaceAll(":\\s*$", "").trim();
         return f.apply(label) + "<" + st.gold2 + ">" + rest.substring(w + 7) + " ";
      }
   }

   private String styleLore(String x) {
      Style st = this.plugin.style();
      if (x.isEmpty()) {
         return "";
      } else if (x.startsWith("<gray>")) {
         String body = x.substring(6);
         java.util.regex.Matcher m = LABEL.matcher(body);
         if (m.matches()) {
            return st.line(m.group(1).trim(), (m.group(2).equals("reset") ? "<reset>" : "") + m.group(3));
         } else if (body.matches("(?s).*(Izq|Der|Clic|Shift|clic).*")) {
            return st.hint(body.replace("<white>", "<" + st.blue2 + ">").replace("<gray>", "<white>"));
         } else {
            return st.text(body.replace("<gray>", "<white>"));
         }
      } else if (x.startsWith("<dark_gray>")) {
         return st.hint(x.substring(11).replace("<white>", "<" + st.blue2 + ">"));
      } else if (x.startsWith("<yellow>")) {
         return st.bullet(st.gold1, "<" + st.gold2 + ">" + x.substring(8));
      } else {
         return x;
      }
   }

   private ItemStack backIcon() {
      Style st = this.plugin.style();
      return this.rawIcon(Material.ARROW, st.nav("Volver"), st.hint("Click para ir"));
   }

   private ItemStack closeIcon() {
      return this.rawIcon(Material.SPRUCE_DOOR, this.plugin.style().closeName("Cerrar Inventario"));
   }

   private ItemStack pageIcon(boolean next) {
      Style st = this.plugin.style();
      return this.rawIcon(Material.SPECTRAL_ARROW, st.nav(next ? "Página siguiente" : "Página anterior"), st.hint("Click para ir"));
   }

   private void set(Editor.Screen s, int slot, ItemStack it, Consumer<InventoryClickEvent> h) {
      s.inv.setItem(slot, it);
      if (h != null) {
         s.handlers.put(slot, h);
      }
   }

   /** Cristales de decoración en los laterales de las filas centrales, como en modalidades.yml. */
   private void fill(Editor.Screen s) {
      Material mat = Material.matchMaterial(this.plugin.style().decorMaterial);
      ItemStack g = this.rawIcon(mat == null || !mat.isItem() ? Material.YELLOW_STAINED_GLASS_PANE : mat, this.plugin.style().decorName());
      int rows = s.inv.getSize() / 9;

      for (int r = 1; r < rows - 1; r++) {
         for (int i : new int[]{r * 9, r * 9 + 8}) {
            if (s.inv.getItem(i) == null) {
               s.inv.setItem(i, g);
            }
         }
      }
   }

   private void show(Player p, Editor.Screen s) {
      this.fill(s);
      p.openInventory(s.inv);
   }

   private boolean need(Player p, String perm) {
      if (p.hasPermission(perm)) {
         return true;
      } else {
         this.plugin.msg(p, "<red>Te falta el permiso <white>" + perm + "<red>.");
         return false;
      }
   }

   private Editor.Session ss(Player p) {
      return this.sessions.get(p.getUniqueId());
   }

   private void touch(Player p) {
      Editor.Session s = this.ss(p);
      if (s != null) {
         s.dirty = true;
         s.confirmExit = false;
         this.refreshTools(p);
      }
   }

   private void editText(Player p, String prompt, String current, boolean mm, Function<String, String> error, Consumer<String> apply, Runnable back) {
      Function<String, String> warn = mm ? this.plugin.text()::validate : v -> null;
      this.chat.begin(p, new ChatInput.Request(prompt, current, error, warn, mm, apply, back));
   }

   private static String onoff(boolean b) {
      return b ? "<green>sí" : "<red>no";
   }

   /** Pantalla principal con la distribución de modalidades.yml (5 filas, opciones arriba, barra inferior). */
   public void openMain(Player p) {
      Style st = this.plugin.style();
      Editor.Screen s = this.screen("Editor de Menús", 5);
      this.set(s, 10, this.option(Material.LIME_CANDLE, st.green1, st.green2, "CREAR", "Crea un menú nuevo", "desde cero con el editor.", "Requiere rsmenu.create"), e -> {
         if (this.need(p, "rsmenu.create")) {
            this.askNewId(p);
         }
      });
      this.set(
         s,
         12,
         this.option(Material.YELLOW_CANDLE, st.gold1, st.gold2, "MIS MENÚS", "Lista de menús cargados.", "Izquierdo abre · derecho edita.", this.plugin.menus().all().size() + " menús"),
         e -> this.openList(p, 0, Editor.Mode.VIEW)
      );
      this.set(s, 14, this.option(Material.LIGHT_BLUE_CANDLE, st.blue1, st.blue2, "EDITAR", "Elige un menú y edítalo", "con las herramientas.", "Requiere rsmenu.edit"), e -> {
         if (this.need(p, "rsmenu.edit")) {
            this.openList(p, 0, Editor.Mode.EDIT);
         }
      });
      this.set(s, 16, this.option(Material.RED_CANDLE, st.red1, st.red2, "ELIMINAR", "Borra un menú con", "confirmación y copia.", "Requiere rsmenu.delete"), e -> {
         if (this.need(p, "rsmenu.delete")) {
            this.openList(p, 0, Editor.Mode.DELETE);
         }
      });
      this.set(
         s,
         37,
         this.rawIcon(Material.HOPPER, st.button("¡Importa tus menús!"), st.line("DeluxeMenus", null), st.line("CommandPanels", null), st.hint("Click para ver cómo")),
         e -> {
            p.closeInventory();
            this.plugin
               .msg(
                  p, "<gray>Usa <white>/rsmenu migrate deluxemenus|commandpanels [ruta]</white>, revisa el informe y confirma con <white>/rsmenu migrate confirm</white>."
               );
         }
      );
      this.set(s, 38, this.rawIcon(Material.COMPARATOR, st.nav("Recargar"), st.hint("Click para recargar")), e -> {
         if (this.need(p, "rsmenu.reload")) {
            this.plugin.reload();
            this.plugin.msg(p, "<green>Configuración y menús recargados.");
            this.openMain(p);
         }
      });
      this.set(s, 40, this.closeIcon(), e -> p.closeInventory());
      ItemStack head = this.rawIcon(
         Material.PLAYER_HEAD,
         st.nav("Tu información"),
         st.line(st.blue3, "Jugador", p.getName()),
         st.line(st.blue3, "Ping", p.getPing() + "ms"),
         st.line(st.blue3, "Menús", String.valueOf(this.plugin.menus().all().size()))
      );
      if (head.getItemMeta() instanceof SkullMeta sm) {
         sm.setPlayerProfile(p.getPlayerProfile());
         head.setItemMeta(sm);
      }

      this.set(s, 42, head, null);
      this.set(
         s,
         43,
         this.rawIcon(Material.BOOK, st.button("¡Infórmate de todo!"), st.line("Controles del editor", null), st.hint("Click para leer")),
         e -> {
            p.closeInventory();
            this.plugin
               .msg(
                  p,
                  "<gray>En el editor de un menú: <white>clic izq</white> editar · <white>der</white> mover · <white>shift+izq</white> copiar · <white>shift+der</white> quitar."
               );
            this.plugin
               .msg(
                  p,
                  "<gray>Al editar un menú, tu hotbar pasa a tener las herramientas (título, filas, comando, opciones, acciones, previsualizar, guardar, salir; deshacer y opciones avanzadas en tu inventario). Se restaura al salir."
               );
            this.plugin.msg(p, "<gray>Los cambios solo se escriben al pulsar <white>Guardar</white>. Los textos se escriben en un diálogo (o en el chat) con vista previa.");
         }
      );
      this.show(p, s);
      this.plugin.actions().sound(p, st.openSound);
   }

   /** Opción grande al estilo de las modalidades: "──ʚ Menú NOMBRE" + descripción + "ℹ Acerca de". */
   private ItemStack option(Material m, String c1, String c2, String name, String desc1, String desc2, String about) {
      Style st = this.plugin.style();
      String grad = "<gradient:" + c1 + ":" + c2 + ":" + c1 + ">";
      return this.rawIcon(
         m,
         "<" + c1 + "> <st>  </st>" + st.open + " <white>Menú " + grad + "<b>" + name + "</b></gradient> ",
         st.brandLine(),
         "",
         st.text(desc1),
         st.text(desc2),
         "",
         grad + " " + st.info + " Acerca de la opción ",
         st.line(c1, about, null),
         st.hint("Click para abrir"),
         ""
      );
   }

   private void askNewId(Player p) {
      this.chat.begin(p, new ChatInput.Request("ID del nuevo menú (minúsculas, números, - y _).", null, v -> {
         String id = v.toLowerCase(Locale.ROOT);
         if (!Storage.validId(id)) {
            return "ID no válido.";
         } else {
            return this.plugin.menus().exists(id) ? "Ya existe un menú con ese ID." : null;
         }
      }, null, false, v -> this.createMenu(p, v.toLowerCase(Locale.ROOT)), () -> {
         if (this.ss(p) == null) {
            this.openMain(p);
         } else {
            this.openEditor(p);
         }
      }));
   }

   public void createMenu(Player p, String id) {
      Menu m = new Menu();
      m.id = id;
      m.title = "<gradient:#00C6FF:#0072FF><bold>" + id + "</bold></gradient>";
      Menu.Item it = new Menu.Item();
      it.key = "ejemplo";
      it.slots.add(13);
      it.material = "NETHER_STAR";
      it.name = "<gold>Nuevo botón";
      it.actions.add("[message] <green>¡Funciona!");
      m.items.put(it.key, it);

      try {
         this.plugin.menus().save(m);
      } catch (IOException var6) {
         this.plugin.msg(p, "<red>No se pudo guardar: " + Text.escape(var6.getMessage()));
         return;
      }

      this.startSession(p, m);
   }

   public void startSession(Player p, Menu source) {
      if (source.isDialog()) {
         this.plugin.msg(p, "<yellow>Los menús de tipo diálogo se editan en su archivo YAML (menus/" + source.id + ".yml). Usa <white>/rsmenu preview " + source.id + "</white> para probarlo.");
         return;
      }

      Editor.Session old = this.ss(p);
      Editor.Session s = new Editor.Session();
      s.menu = source.copy();
      if (old != null) {
         s.saved = old.saved;
      }

      this.sessions.put(p.getUniqueId(), s);
      this.giveTools(p, s);
      this.openEditor(p);
   }

   public void resume(Player p) {
      if (this.ss(p) == null) {
         this.openMain(p);
      } else {
         this.openEditor(p);
      }
   }

   public void openEditorFor(Player p, String id) {
      Menu m = this.plugin.menus().get(id);
      if (m == null) {
         this.plugin.msg(p, "<red>Ese menú no existe.");
      } else {
         this.startSession(p, m);
      }
   }

   public void confirmDelete(Player p, String id) {
      Menu m = this.plugin.menus().get(id);
      if (m == null) {
         this.plugin.msg(p, "<red>Ese menú no existe.");
      } else {
         Editor.Screen s = this.screen("Eliminar " + id, 3);
         this.set(
            s,
            11,
            this.icon(Material.LIME_CONCRETE, "<green><bold>Confirmar", "<gray>Se elimina <white>" + id + "<gray> (se guarda copia en backups/)."),
            e -> {
               try {
                  this.plugin.menus().delete(id);
                  this.plugin.msg(p, "<green>Menú <white>" + id + "<green> eliminado (copia en backups/).");
               } catch (IOException var5) {
                  this.plugin.msg(p, "<red>No se pudo eliminar: " + Text.escape(var5.getMessage()));
               }

               this.openList(p, 0, Editor.Mode.DELETE);
            }
         );
         this.set(s, 15, this.icon(Material.RED_CONCRETE, "<red><bold>Cancelar"), e -> this.openList(p, 0, Editor.Mode.DELETE));
         this.show(p, s);
      }
   }

   private void openList(Player p, int page, Editor.Mode mode) {
      List<Menu> list = new ArrayList<>(this.plugin.menus().all());
      int max = Math.max(1, (list.size() + 44) / 45);
      int pg = Math.max(0, Math.min(page, max - 1));
      String sub = mode == Editor.Mode.DELETE ? "Eliminar menú" : (mode == Editor.Mode.EDIT ? "Editar menú" : "Mis menús");
      Editor.Screen s = this.screen(sub + " <dark_gray>(" + (pg + 1) + "/" + max + ")", 6);

      for (int i = 0; i < 45; i++) {
         int idx = pg * 45 + i;
         if (idx >= list.size()) {
            break;
         }

         Menu m = list.get(idx);
         String hint = mode == Editor.Mode.VIEW
            ? "<dark_gray>Izq: abrir · Der: editar"
            : (mode == Editor.Mode.EDIT ? "<dark_gray>Clic: editar" : "<dark_gray>Clic: eliminar");
         this.set(
            s,
            i,
            this.icon(
               mode == Editor.Mode.DELETE ? Material.RED_DYE : Material.PAPER,
               "<#33CCFF><bold>" + m.id,
               "<gray>Filas: <white>" + m.rows,
               "<gray>Objetos: <white>" + m.items.size(),
               "<gray>Comando: <white>" + (m.openCommand == null ? "-" : "/" + m.openCommand),
               hint
            ),
            e -> {
               if (mode == Editor.Mode.DELETE) {
                  if (this.need(p, "rsmenu.delete")) {
                     this.confirmDelete(p, m.id);
                  }
               } else if (mode == Editor.Mode.EDIT) {
                  if (this.need(p, "rsmenu.edit")) {
                     this.openEditorFor(p, m.id);
                  }
               } else if (e.getClick().isRightClick()) {
                  if (this.need(p, "rsmenu.edit")) {
                     this.openEditorFor(p, m.id);
                  }
               } else {
                  p.closeInventory();
                  this.plugin.menus().open(p, m);
               }
            }
         );
      }

      if (pg > 0) {
         this.set(s, 45, this.pageIcon(false), e -> this.openList(p, pg - 1, mode));
      }

      this.set(s, 49, this.backIcon(), e -> this.openMain(p));
      if (pg < max - 1) {
         this.set(s, 53, this.pageIcon(true), e -> this.openList(p, pg + 1, mode));
      }

      this.show(p, s);
   }

   public void openEditor(Player p) {
      Editor.Session ss = this.ss(p);
      if (ss == null) {
         this.openMain(p);
      } else {
         Menu m = ss.menu;
         Editor.Screen s = this.screen("Editando <white>" + m.id + (ss.dirty ? " <red>●" : ""), m.rows);

         for (int i = 0; i < m.size(); i++) {
            int slot = i;
            Menu.Item it = m.itemAt(slot);
            if (it == null) {
               this.set(
                  s,
                  i,
                  this.rawIcon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<dark_gray>Slot <white>" + slot, this.plugin.style().hint("Click para añadir objeto")),
                  e -> this.clickSlot(p, slot, e.getClick())
               );
            } else {
               ItemStack st = this.plugin.items().build(null, it);
               ItemMeta meta = st.getItemMeta();
               List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
               lore.add(Component.empty());
               lore.add(this.plugin.text().parse(null, this.plugin.style().line("Slot", slot + " <dark_gray>· <white>id <" + this.plugin.style().gold2 + ">" + it.key)));
               lore.add(this.plugin.text().parse(null, this.plugin.style().hint("Izq <" + this.plugin.style().blue2 + ">editar <white>· Der <" + this.plugin.style().blue2 + ">mover")));
               lore.add(this.plugin.text().parse(null, this.plugin.style().hint("Shift+izq <" + this.plugin.style().blue2 + ">copiar <white>· Shift+der <" + this.plugin.style().blue2 + ">quitar")));
               meta.lore(lore);
               if (ss.moving != null && ss.moving == slot) {
                  meta.setEnchantmentGlintOverride(true);
               }

               st.setItemMeta(meta);
               this.set(s, i, st, e -> this.clickSlot(p, slot, e.getClick()));
            }
         }

         this.show(p, s);
      }
   }

   private void preview(Player p) {
      Editor.Session ss = this.ss(p);
      if (ss != null) {
         p.closeInventory();
         this.plugin.menus().open(p, ss.menu);
         p.sendMessage(
            this.plugin.text().parse(null, this.plugin.style().infoMsg("Estás en la vista previa. "))
               .append(this.plugin.text().parse(null, this.plugin.style().success("Volver al editor")).clickEvent(ClickEvent.runCommand("/rsmenu editor resume")))
         );
      }
   }

   private void undo(Player p) {
      Editor.Session ss = this.ss(p);
      if (ss != null) {
         Menu disk = this.plugin.menus().get(ss.menu.id);
         if (disk != null) {
            ss.menu = disk.copy();
            ss.dirty = false;
            ss.moving = null;
         }

         this.refreshTools(p);
      }
   }

   private void clickSlot(Player p, int slot, ClickType click) {
      Editor.Session ss = this.ss(p);
      Menu m = ss.menu;
      Menu.Item at = m.itemAt(slot);
      if (ss.moving != null) {
         int from = ss.moving;
         ss.moving = null;
         if (from != slot) {
            Menu.Item a = m.itemAt(from);
            if (a != null) {
               a.slots.remove(Integer.valueOf(from));
               if (at != null && at != a) {
                  at.slots.remove(Integer.valueOf(slot));
                  at.slots.add(from);
               }

               if (!a.slots.contains(slot)) {
                  a.slots.add(slot);
               }

               this.touch(p);
            }
         }

         this.openEditor(p);
      } else if (at == null) {
         Menu.Item n = new Menu.Item();
         n.key = m.uniqueKey("objeto");
         n.slots.add(slot);
         n.material = "STONE";
         n.name = "<white>Nuevo objeto";
         m.items.put(n.key, n);
         this.touch(p);
         this.openItemEditor(p, n);
      } else {
         switch (click) {
            case SHIFT_LEFT:
               int free = -1;

               for (int i = 0; i < m.size(); i++) {
                  if (m.itemAt(i) == null) {
                     free = i;
                     break;
                  }
               }

               if (free < 0) {
                  this.plugin.msg(p, "<red>No hay slots libres.");
                  return;
               }

               Menu.Item c = at.copy();
               c.key = m.uniqueKey(at.key + "-copia");
               c.slots = new ArrayList<>(List.of(free));
               m.items.put(c.key, c);
               this.touch(p);
               this.openEditor(p);
               break;
            case SHIFT_RIGHT:
               at.slots.remove(Integer.valueOf(slot));
               if (at.slots.isEmpty()) {
                  m.items.remove(at.key);
               }

               this.touch(p);
               this.openEditor(p);
               break;
            case RIGHT:
               ss.moving = slot;
               this.plugin.msg(p, "<gray>Elige el slot de destino (se intercambia si está ocupado).");
               this.openEditor(p);
               break;
            default:
               this.openItemEditor(p, at);
         }
      }
   }

   private void save(Player p) {
      this.save(p, true);
   }

   private void save(Player p, boolean reopen) {
      Editor.Session ss = this.ss(p);
      if (ss != null) {
         Menu m = ss.menu;
         List<String> errors = new ArrayList<>();
         List<String> warns = new ArrayList<>();
         String tw = this.plugin.text().validate(m.title);
         if (tw != null) {
            warns.add("Título: " + tw);
         }

         Map<Integer, String> used = new HashMap<>();

         for (Menu.Item it : m.items.values()) {
            String me = ItemFactory.validateMaterial(it.material);
            if (me != null) {
               errors.add("'" + it.key + "': " + me);
            }

            if (it.slots.isEmpty()) {
               warns.add("'" + it.key + "' no tiene slot.");
            }

            String ce = Expression.validate(it.conditions);
            if (ce != null) {
               errors.add("'" + it.key + "': " + ce);
            }

            for (int sl : it.slots) {
               if (sl == Menu.FILL) {
                  continue;
               }

               if (sl >= m.size()) {
                  warns.add("'" + it.key + "': slot " + sl + " fuera del tamaño del menú.");
               }

               String prev = used.put(sl, it.key);
               if (prev != null && !prev.equals(it.key) && it.viewReq.isEmpty() && it.page == 0) {
                  warns.add("Slot " + sl + " duplicado: '" + prev + "' y '" + it.key + "'.");
               }
            }

            if (it.name != null && this.plugin.text().validate(it.name) != null) {
               warns.add("'" + it.key + "': nombre con etiquetas dudosas.");
            }

            this.checkActions(m, it.key, it.allActions(), errors, warns);

            for (String r : it.viewReq) {
               String e = Conditions.validate(r);
               if (e != null) {
                  errors.add("'" + it.key + "': " + e);
               }
            }

            for (String rx : it.clickReq) {
               String e = Conditions.validate(rx);
               if (e != null) {
                  errors.add("'" + it.key + "': " + e);
               }
            }
         }

         List<String> mact = new ArrayList<>(m.openActions);
         mact.addAll(m.closeActions);
         mact.addAll(m.outsideActions);
         mact.addAll(m.openDeny);
         this.checkActions(m, "menú", mact, errors, warns);
         String mce = Expression.validate(m.conditions);
         if (mce != null) {
            errors.add("menú: " + mce);
         }

         for (String r : m.openReq) {
            String e = Conditions.validate(r);
            if (e != null) {
               errors.add("menú (requisitos de apertura): " + e);
            }
         }
         if (!errors.isEmpty()) {
            this.plugin.msg(p, "<red>No se guardó. Corrige:");
            errors.forEach(x -> p.sendMessage(this.plugin.text().parse(null, this.plugin.style().bullet(this.plugin.style().red1, Text.escape(x)))));
         } else {
            try {
               this.plugin.menus().save(m);
               ss.dirty = false;
               ss.confirmExit = false;
               this.refreshTools(p);
               this.plugin.msg(p, "<green>Menú <white>" + m.id + "<green> guardado.");
               warns.forEach(x -> p.sendMessage(this.plugin.text().parse(null, this.plugin.style().bullet(this.plugin.style().gold1, Text.escape(x)))));
            } catch (IOException var16) {
               this.plugin.msg(p, "<red>Error al guardar: " + Text.escape(var16.getMessage()));
            }

            if (reopen) {
               this.openEditor(p);
            }
         }
      }
   }

   private void checkActions(Menu m, String owner, List<String> acts, List<String> errors, List<String> warns) {
      for (String a : acts) {
         String err = Actions.validate(a);
         if (err != null) {
            errors.add("'" + owner + "': " + err + " → " + a);
         } else {
            String t = a.trim();
            if (t.toLowerCase(Locale.ROOT).startsWith("[open]")) {
               String id = t.substring(6).trim().toLowerCase(Locale.ROOT);
               if (!id.equals(m.id) && !this.plugin.menus().exists(id)) {
                  warns.add("'" + owner + "': [open] apunta a un menú inexistente (" + id + ").");
               }
            }
         }
      }
   }

   private String actionError(Player p, String line) {
      String e = Actions.validate(line);
      if (e != null) {
         return e;
      } else {
         String tag = Actions.tagOf(line);
         return Actions.ADMIN_TAGS.contains(tag) && !p.hasPermission("rsmenu.admin") ? "Las acciones [" + tag + "] requieren rsmenu.admin." : null;
      }
   }

   private void openItemEditor(Player p, Menu.Item it) {
      Editor.Session ss = this.ss(p);
      Runnable back = () -> this.openItemEditor(p, it);
      Editor.Screen s = this.screen("Objeto <white>" + it.key, 4);
      this.set(s, 4, this.plugin.items().build(null, it), null);
      Material cur0 = Material.matchMaterial(it.material == null ? "" : it.material);
      this.set(
         s,
         10,
         this.icon(
            cur0 != null && cur0.isItem() ? cur0 : Material.BARRIER,
            "<#33CCFF><bold>Material",
            "<gray>Actual: <white>" + it.material,
            "<dark_gray>Clic: elegir arrastrando un objeto"
         ),
         e -> this.openMaterialPicker(p, it)
      );
      this.set(
         s,
         11,
         this.icon(
            Material.NAME_TAG,
            "<#33CCFF><bold>Nombre",
            "<gray>Actual: <reset>" + (it.name == null ? "<dark_gray>(por defecto)" : it.name),
            "<dark_gray>Clic: editar"
         ),
         e -> this.editText(p, "Nombre del objeto (MiniMessage).", it.name, true, v -> null, v -> {
            it.name = v.equals("-") ? null : v;
            this.touch(p);
         }, back)
      );
      this.set(
         s,
         12,
         this.icon(
            Material.WRITABLE_BOOK,
            "<#33CCFF><bold>Lore",
            "<gray>Líneas: <white>" + it.lore.size(),
            "<dark_gray>Clic: editar",
            "<dark_gray>Shift+der: borrar todo el lore"
         ),
         e -> {
            if (e.getClick() == ClickType.SHIFT_RIGHT) {
               if (!it.lore.isEmpty()) {
                  it.lore.clear();
                  this.touch(p);
               }

               this.openItemEditor(p, it);
            } else {
               this.openListEditor(p, "Lore", it.lore, true, v -> null, 0, back);
            }
         }
      );
      this.set(s, 13, this.icon(Material.CHEST, "<#33CCFF><bold>Cantidad: <white>" + it.amount, "<gray>Izq +1 · Der -1 · Shift ±8"), e -> {
         int d = (e.getClick().isShiftClick() ? 8 : 1) * (e.getClick().isLeftClick() ? 1 : -1);
         it.amount = Math.max(1, Math.min(99, it.amount + d));
         this.touch(p);
         this.openItemEditor(p, it);
      });
      this.set(s, 14, this.icon(Material.GLOWSTONE_DUST, "<#33CCFF><bold>Brillo: " + onoff(it.glow)), e -> {
         it.glow = !it.glow;
         this.touch(p);
         this.openItemEditor(p, it);
      });
      this.set(
         s,
         15,
         this.icon(
            Material.PLAYER_HEAD,
            "<#33CCFF><bold>Textura de cabeza",
            "<gray>" + (it.texture == null ? "Sin textura" : "Base64 definido"),
            "<gray>Dueño: <white>" + (it.skullOwner == null ? "-" : it.skullOwner),
            "<gray>Izq: textura base64 · Der: dueño"
         ),
         e -> {
            if (e.getClick().isRightClick()) {
               this.editText(p, "Nombre de jugador o %player_name% (\"-\" quita).", it.skullOwner, false, v -> null, v -> {
                  it.skullOwner = v.equals("-") ? null : v;
                  this.touch(p);
               }, back);
            } else {
               this.editText(p, "Textura en Base64 (\"-\" quita).", it.texture, false, v -> null, v -> {
                  it.texture = v.equals("-") ? null : v;
                  this.touch(p);
               }, back);
            }
         }
      );
      this.set(
         s,
         16,
         this.icon(Material.PAINTING, "<#33CCFF><bold>Custom model data", "<gray>Actual: <white>" + (it.customModelData == null ? "-" : it.customModelData)),
         e -> this.editText(p, "CustomModelData (número o texto; \"-\" quita).", it.customModelData, false, v -> null, v -> {
            it.customModelData = v.equals("-") ? null : v;
            this.touch(p);
         }, back)
      );
      this.set(
         s,
         20,
         this.icon(Material.KNOWLEDGE_BOOK, "<#33CCFF><bold>Más opciones", "<gray>Item model, encantamientos, cuero, pociones,", "<gray>trims, banners, daño, relleno..."),
         e -> this.openItemAdvanced(p, it)
      );
      this.set(
         s,
         24,
         this.icon(Material.LADDER, "<#33CCFF><bold>Prioridad: <white>" + it.priority, "<gray>Si dos objetos comparten slot, se muestra", "<gray>el de mayor prioridad que cumpla requisitos.", "<gray>Izq +1 · Der -1"),
         e -> {
            it.priority = Math.max(-100, Math.min(100, it.priority + (e.getClick().isLeftClick() ? 1 : -1)));
            this.touch(p);
            this.openItemEditor(p, it);
         }
      );
      this.set(
         s, 19, this.icon(Material.REDSTONE, "<#33CCFF><bold>Acciones y requisitos", "<gray>Clics, requisitos de visión y de uso."), e -> this.openHub(p, it)
      );
      this.set(
         s, 21, this.icon(Material.BOOK, "<#33CCFF><bold>Página: <white>" + (it.page == 0 ? "todas" : it.page), "<gray>Izq +1 · Der -1 (0 = todas)"), e -> {
            it.page = Math.max(0, Math.min(20, it.page + (e.getClick().isLeftClick() ? 1 : -1)));
            this.touch(p);
            this.openItemEditor(p, it);
         }
      );
      this.set(s, 22, this.icon(Material.MAP, "<#33CCFF><bold>Slots", "<gray>" + it.slots, "<dark_gray>Se cambian moviendo el objeto en el editor."), null);
      this.set(
         s,
         23,
         this.icon(
            Material.GLASS_PANE,
            "<#33CCFF><bold>Ocultar tooltip: " + onoff(it.hideTooltip),
            "<gray>Sin nombre ni lore al pasar el mouse.",
            "<dark_gray>Ideal para objetos de relleno."
         ),
         e -> {
            it.hideTooltip = !it.hideTooltip;
            this.touch(p);
            this.openItemEditor(p, it);
         }
      );
      this.set(s, 25, this.icon(Material.TNT, "<red><bold>Eliminar objeto"), e -> {
         ss.menu.items.remove(it.key);
         this.touch(p);
         this.openEditor(p);
      });
      this.set(s, 26, this.backIcon(), e -> this.openEditor(p));
      this.show(p, s);
   }

   private void applyMaterial(Player p, Menu.Item it, ItemStack st) {
      if (st != null && !st.getType().isAir() && st.getType().isItem()) {
         it.material = st.getType().name();
         if (st.getItemMeta() instanceof SkullMeta sm && sm.getPlayerProfile() != null) {
            for (ProfileProperty pp : sm.getPlayerProfile().getProperties()) {
               if (pp.getName().equals("textures")) {
                  it.texture = pp.getValue();
               }
            }
         }

         this.touch(p);
      }
   }

   private void openMaterialPicker(Player p, Menu.Item it) {
      Editor.Screen s = this.screen("Material de <white>" + it.key, 3);
      s.picker = st -> {
         this.applyMaterial(p, it, st);
         this.openItemEditor(p, it);
      };
      Material cur = Material.matchMaterial(it.material == null ? "" : it.material);
      this.set(
         s,
         13,
         this.icon(
            Material.LIGHT_GRAY_STAINED_GLASS_PANE,
            "<#33CCFF><bold>Suelta aquí un objeto",
            "<gray>Actual: <white>" + it.material,
            "<gray>Coge un objeto de tu inventario y suéltalo aquí,",
            "<gray>o simplemente <white>haz clic en él</white> en tu inventario."
         ),
         e -> {
            ItemStack c = e.getCursor();
            if (c != null && !c.getType().isAir()) {
               this.applyMaterial(p, it, c);
               this.openItemEditor(p, it);
            }
         }
      );
      this.set(
         s,
         15,
         this.icon(Material.NAME_TAG, "<#33CCFF><bold>Escribir nombre", "<gray>Alternativa por chat."),
         e -> this.editText(
            p,
            "Material (DIAMOND, PLAYER_HEAD) o etiqueta: [head] nombre|base64, [hdb] id, [itemsadder] id, [nexo] id, [mc] id[componentes].",
            it.material,
            false,
            ItemFactory::validateMaterial,
            v -> {
               Material mm = v.startsWith("[") ? null : Material.matchMaterial(v);
               it.material = mm == null ? v : mm.name();
               this.touch(p);
            },
            () -> this.openItemEditor(p, it)
         )
      );
      this.set(s, 22, this.backIcon(), e -> this.openItemEditor(p, it));
      this.show(p, s);
   }

   private void openHub(Player p, Menu.Item it) {
      Runnable back = () -> this.openHub(p, it);
      Editor.Screen s = this.screen("Acciones de <white>" + it.key, 4);
      this.set(
         s,
         10,
         this.icon(Material.LIME_DYE, "<#33CCFF><bold>Acciones (todos los clics)", "<gray>Líneas: <white>" + it.actions.size()),
         e -> this.openListEditor(p, "Acciones", it.actions, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         11,
         this.icon(Material.ARROW, "<#33CCFF><bold>Clic izquierdo", "<gray>Líneas: <white>" + it.left.size()),
         e -> this.openListEditor(p, "Clic izq.", it.left, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         12,
         this.icon(Material.SPECTRAL_ARROW, "<#33CCFF><bold>Clic derecho", "<gray>Líneas: <white>" + it.right.size()),
         e -> this.openListEditor(p, "Clic der.", it.right, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         13,
         this.icon(Material.RED_DYE, "<#33CCFF><bold>Si falla un requisito", "<gray>Líneas: <white>" + it.deny.size()),
         e -> this.openListEditor(p, "Denegado", it.deny, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         14,
         this.icon(Material.ENDER_EYE, "<#33CCFF><bold>Requisitos para ver", "<gray>Líneas: <white>" + it.viewReq.size()),
         e -> this.openListEditor(p, "Req. ver", it.viewReq, false, Conditions::validate, 0, back)
      );
      this.set(
         s,
         15,
         this.icon(Material.IRON_DOOR, "<#33CCFF><bold>Requisitos para usar", "<gray>Líneas: <white>" + it.clickReq.size()),
         e -> this.openListEditor(p, "Req. usar", it.clickReq, false, Conditions::validate, 0, back)
      );
      this.set(s, 16, this.icon(Material.REPEATER, "<#33CCFF><bold>Modo requisitos: <white>" + it.reqMode.toUpperCase(Locale.ROOT)), e -> {
         it.reqMode = "AND".equalsIgnoreCase(it.reqMode) ? "OR" : "AND";
         this.touch(p);
         this.openHub(p, it);
      });
      this.set(
         s,
         19,
         this.icon(Material.TIPPED_ARROW, "<#33CCFF><bold>Shift + clic izquierdo", "<gray>Líneas: <white>" + it.shiftLeft.size(), "<dark_gray>Vacío = usa las de clic izquierdo"),
         e -> this.openListEditor(p, "Shift+izq.", it.shiftLeft, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         20,
         this.icon(Material.TIPPED_ARROW, "<#33CCFF><bold>Shift + clic derecho", "<gray>Líneas: <white>" + it.shiftRight.size(), "<dark_gray>Vacío = usa las de clic derecho"),
         e -> this.openListEditor(p, "Shift+der.", it.shiftRight, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         21,
         this.icon(Material.BLAZE_ROD, "<#33CCFF><bold>Clic central", "<gray>Líneas: <white>" + it.middle.size()),
         e -> this.openListEditor(p, "Clic central", it.middle, false, v -> this.actionError(p, v), 0, back)
      );
      this.set(
         s,
         23,
         this.icon(
            Material.COMPARATOR,
            "<#33CCFF><bold>Condición lógica",
            "<gray>Actual: <white>" + Text.escape(it.conditions == null ? "-" : it.conditions),
            "<dark_gray>Ej: %player_level% $ATLEAST 10 $AND $NOT %world% $EQUALS lobby",
            "<dark_gray>Si no se cumple, el objeto no se muestra."
         ),
         e -> this.editText(p, "Condición ($EQUALS $ATLEAST $HASPERM... unidas con $AND/$OR/$NOT). \"-\" quita.", it.conditions, false, v -> v.equals("-") ? null : Expression.validate(v), v -> {
            it.conditions = v.equals("-") ? null : v;
            this.touch(p);
         }, back)
      );
      this.set(s, 31, this.backIcon(), e -> this.openItemEditor(p, it));
      this.show(p, s);
   }

   /** Componentes de objeto traídos de CommandPanels. */
   private void openItemAdvanced(Player p, Menu.Item it) {
      Runnable back = () -> this.openItemAdvanced(p, it);
      Editor.Screen s = this.screen("Avanzado <white>" + it.key, 4);
      this.set(s, 4, this.plugin.items().build(null, it), null);
      this.textField(s, 10, Material.ITEM_FRAME, "Item model", it.itemModel, "Clave del modelo (ej: minecraft:diamond o mipack:espada).", p, back, v -> it.itemModel = v);
      this.textField(s, 11, Material.PAINTING, "Tooltip style", it.tooltipStyle, "Clave del estilo de tooltip (ej: mipack:dorado).", p, back, v -> it.tooltipStyle = v);
      this.textField(s, 12, Material.LEATHER_CHESTPLATE, "Color de cuero", it.leatherColor, "Color \"R,G,B\" o \"#RRGGBB\".", p, back, v -> it.leatherColor = v);
      this.textField(s, 13, Material.POTION, "Poción", it.potion, "Tipo de poción (ej: STRONG_HEALING).", p, back, v -> it.potion = v);
      this.textField(s, 14, Material.GLASS_BOTTLE, "Color de poción", it.potionColor, "Color \"R,G,B\" o \"#RRGGBB\".", p, back, v -> it.potionColor = v);
      this.textField(s, 15, Material.SMITHING_TABLE, "Trim de armadura", it.armorTrim, "\"<material> <patrón>\" (ej: gold coast).", p, back, v -> it.armorTrim = v);
      this.set(
         s,
         16,
         this.icon(Material.ENCHANTED_BOOK, "<#33CCFF><bold>Encantamientos", "<gray>Líneas: <white>" + it.enchantments.size(), "<dark_gray>Formato: sharpness 5"),
         e -> this.openListEditor(p, "Encantamientos", it.enchantments, false, v -> v.trim().split("\\s+").length == 2 ? null : "Formato: <encantamiento> <nivel>", 0, back)
      );
      this.set(
         s,
         19,
         this.icon(Material.WHITE_BANNER, "<#33CCFF><bold>Banner", "<gray>Capas: <white>" + it.banner.size(), "<dark_gray>Formato: RED,stripe_top"),
         e -> this.openListEditor(p, "Banner", it.banner, false, v -> v.contains(",") ? null : "Formato: <COLOR>,<patrón>", 0, back)
      );
      this.textField(s, 20, Material.PAINTING, "Custom model data", it.customModelData, "Número o texto (\"-\" quita).", p, back, v -> it.customModelData = v);
      this.set(s, 21, this.icon(Material.ANVIL, "<#33CCFF><bold>Daño: <white>" + (it.damage == -1 ? "irrompible" : it.damage), "<gray>Izq +1 · Der -1 · Shift ±10", "<dark_gray>-1 = irrompible"), e -> {
         int d = (e.getClick().isShiftClick() ? 10 : 1) * (e.getClick().isLeftClick() ? 1 : -1);
         it.damage = Math.max(-1, Math.min(5000, it.damage + d));
         this.touch(p);
         back.run();
      });
      this.set(s, 22, this.icon(Material.IRON_CHESTPLATE, "<#33CCFF><bold>Ocultar atributos: " + onoff(it.hideAttributes), "<gray>Oculta daño, encantamientos, colores..."), e -> {
         it.hideAttributes = !it.hideAttributes;
         this.touch(p);
         back.run();
      });
      this.set(
         s,
         23,
         this.icon(Material.HOPPER, "<#33CCFF><bold>Relleno (fill): " + onoff(it.isFill()), "<gray>Rellena todos los huecos vacíos del menú."),
         e -> {
            if (it.isFill()) {
               it.slots.remove(Integer.valueOf(Menu.FILL));
            } else {
               it.slots.add(Menu.FILL);
            }

            this.touch(p);
            back.run();
         }
      );
      this.set(s, 31, this.backIcon(), e -> this.openItemEditor(p, it));
      this.show(p, s);
   }

   private void textField(Editor.Screen s, int slot, Material icon, String label, String cur, String prompt, Player p, Runnable back, Consumer<String> apply) {
      this.set(
         s,
         slot,
         this.icon(icon, "<#33CCFF><bold>" + label, "<gray>Actual: <white>" + Text.escape(cur == null ? "-" : cur), "<dark_gray>Clic: editar (\"-\" quita)"),
         e -> this.editText(p, prompt + " \"-\" quita.", cur, false, v -> null, v -> {
            apply.accept(v.equals("-") ? null : v);
            this.touch(p);
         }, back)
      );
   }

   /** Opciones avanzadas del menú (CommandPanels: conditions, open requirements; Floodgate). */
   private void openAdvanced(Player p) {
      Editor.Session ss = this.ss(p);
      if (ss == null) {
         this.openMain(p);
         return;
      }

      Menu m = ss.menu;
      Runnable back = () -> this.openAdvanced(p);
      Editor.Screen s = this.screen("Avanzado <white>" + m.id, 3);
      this.set(
         s,
         10,
         this.icon(Material.COMPARATOR, "<#33CCFF><bold>Condición para abrir", "<gray>Actual: <white>" + Text.escape(m.conditions == null ? "-" : m.conditions)),
         e -> this.editText(p, "Condición lógica para abrir el menú. \"-\" quita.", m.conditions, false, v -> v.equals("-") ? null : Expression.validate(v), v -> {
            m.conditions = v.equals("-") ? null : v;
            this.touch(p);
         }, back)
      );
      this.set(
         s,
         11,
         this.icon(Material.IRON_DOOR, "<#33CCFF><bold>Requisitos de apertura", "<gray>Líneas: <white>" + m.openReq.size(), "<dark_gray>Ej: take-money: 100"),
         e -> this.openListEditor(p, "Req. abrir", m.openReq, false, Conditions::validate, 0, back)
      );
      this.set(
         s,
         12,
         this.icon(Material.RED_DYE, "<#33CCFF><bold>Si no puede abrir", "<gray>Líneas: <white>" + m.openDeny.size()),
         e -> this.openListEditor(p, "Denegado", m.openDeny, false, v -> this.actionError(p, v), 0, back)
      );
      String bed = m.bedrock == null ? "por defecto" : m.bedrock;
      this.set(
         s,
         14,
         this.icon(Material.SPYGLASS, "<#33CCFF><bold>Bedrock: <white>" + Text.escape(bed), "<gray>Izq: cambiar (defecto/auto/off)", "<gray>Der: usar otro menú para Bedrock"),
         e -> {
            if (e.getClick().isRightClick()) {
               this.editText(p, "ID del menú alternativo para jugadores de Bedrock (\"-\" quita).", m.bedrock, false, v -> v.equals("-") || this.plugin.menus().exists(v.toLowerCase(Locale.ROOT)) ? null : "Ese menú no existe.", v -> {
                  m.bedrock = v.equals("-") ? null : v.toLowerCase(Locale.ROOT);
                  this.touch(p);
               }, back);
            } else {
               m.bedrock = m.bedrock == null ? "auto" : ("auto".equals(m.bedrock) ? "off" : null);
               this.touch(p);
               back.run();
            }
         }
      );
      this.set(
         s,
         15,
         this.icon(Material.HOPPER, "<#33CCFF><bold>Tipo de inventario", "<gray>Actual: <white>" + (m.inventoryType == null ? "cofre" : m.inventoryType), "<dark_gray>HOPPER, DISPENSER, DROPPER... \"-\" = cofre"),
         e -> this.editText(p, "Tipo de inventario (HOPPER, DISPENSER...). \"-\" = cofre.", m.inventoryType, false, v -> {
            if (v.equals("-")) {
               return null;
            } else {
               try {
                  return org.bukkit.event.inventory.InventoryType.valueOf(v.toUpperCase(Locale.ROOT)).isCreatable() ? null : "No se puede crear ese tipo.";
               } catch (IllegalArgumentException var3) {
                  return "Tipo desconocido.";
               }
            }
         }, v -> {
            m.inventoryType = v.equals("-") ? null : v.toUpperCase(Locale.ROOT);
            this.touch(p);
         }, back)
      );
      this.set(
         s,
         16,
         this.icon(Material.OAK_SIGN, "<#33CCFF><bold>Alias del comando", "<gray>Líneas: <white>" + m.aliases.size()),
         e -> this.openListEditor(p, "Alias", m.aliases, false, v -> v.matches("[A-Za-z0-9_-]{1,32}") ? null : "Solo letras, números, - y _.", 0, back)
      );
      this.set(s, 22, this.backIcon(), e -> this.openEditor(p));
      this.show(p, s);
   }

   private void openListEditor(Player p, String name, List<String> list, boolean mm, Function<String, String> err, int page, Runnable back) {
      int max = Math.max(1, (list.size() + 44) / 45);
      int pg = Math.max(0, Math.min(page, max - 1));
      Editor.Screen s = this.screen(name + " <dark_gray>(" + (pg + 1) + "/" + max + ")", 6);
      Runnable same = () -> this.openListEditor(p, name, list, mm, err, pg, back);

      for (int i = 0; i < 45; i++) {
         int idx = pg * 45 + i;
         if (idx >= list.size()) {
            break;
         }

         String line = list.get(idx);
         List<String> lore = new ArrayList<>();
         if (mm) {
            lore.add("<dark_gray>Vista: <reset>" + line);
         }

         lore.add("<gray>Izq: <white>editar <gray>· Der: <white>subir");
         lore.add("<gray>Shift+der: <white>borrar");
         this.set(s, i, this.icon(Material.PAPER, "<gray>#" + (idx + 1) + " <white>" + Text.escape(line), lore.toArray(new String[0])), e -> {
            ClickType c = e.getClick();
            if (c == ClickType.SHIFT_RIGHT) {
               list.remove(idx);
               this.touch(p);
               same.run();
            } else if (c == ClickType.RIGHT) {
               if (idx > 0) {
                  Collections.swap(list, idx, idx - 1);
                  this.touch(p);
               }

               same.run();
            } else {
               this.editText(p, "Editar línea #" + (idx + 1) + ".", line, mm, err, v -> {
                  list.set(idx, v);
                  this.touch(p);
               }, same);
            }
         });
      }

      if (pg > 0) {
         this.set(s, 45, this.pageIcon(false), e -> this.openListEditor(p, name, list, mm, err, pg - 1, back));
      }

      this.set(s, 47, this.icon(Material.LIME_DYE, "<green><bold>Añadir línea"), e -> this.editText(p, "Nueva línea.", null, mm, err, v -> {
         list.add(v);
         this.touch(p);
      }, () -> this.openListEditor(p, name, list, mm, err, Integer.MAX_VALUE, back)));
      if (!list.isEmpty()) {
         this.set(
            s,
            51,
            this.icon(Material.LAVA_BUCKET, "<red><bold>Borrar todas las líneas", "<gray>Líneas: <white>" + list.size(), "<yellow>Shift+clic para confirmar."),
            e -> {
               if (e.getClick().isShiftClick()) {
                  list.clear();
                  this.touch(p);
                  this.openListEditor(p, name, list, mm, err, 0, back);
               } else {
                  this.plugin.msg(p, "<yellow>Usa Shift+clic para borrar todas las líneas.");
               }
            }
         );
      }

      this.set(s, 49, this.backIcon(), e -> back.run());
      if (pg < max - 1) {
         this.set(s, 53, this.pageIcon(true), e -> this.openListEditor(p, name, list, mm, err, pg + 1, back));
      }

      this.show(p, s);
   }

   private static enum Mode {
      VIEW,
      EDIT,
      DELETE;
   }

   private static final class Screen implements InventoryHolder {
      Inventory inv;
      Consumer<ItemStack> picker;
      final Map<Integer, Consumer<InventoryClickEvent>> handlers = new HashMap<>();

      public Inventory getInventory() {
         return this.inv;
      }
   }

   private static final class Session {
      Menu menu;
      boolean dirty;
      boolean confirmExit;
      Integer moving;
      Map<Integer, ItemStack> saved = new HashMap<>();
   }

   private static enum Tool {
      EDITOR(0, Material.WRITABLE_BOOK, "<#33CCFF><bold>Editor del menú"),
      TITLE(1, Material.NAME_TAG, "<#33CCFF><bold>Título"),
      ROWS(2, Material.LADDER, "<#33CCFF><bold>Filas"),
      COMMAND(3, Material.COMMAND_BLOCK, "<#33CCFF><bold>Comando"),
      OPTIONS(4, Material.COMPARATOR, "<#33CCFF><bold>Opciones"),
      ACTIONS(5, Material.REDSTONE_TORCH, "<#33CCFF><bold>Acciones del menú"),
      PREVIEW(6, Material.ENDER_EYE, "<#33CCFF><bold>Previsualizar"),
      SAVE(7, Material.LIME_DYE, "<green><bold>Guardar"),
      EXIT(8, Material.SPRUCE_DOOR, "<red><bold>Salir del editor"),
      UNDO(9, Material.RED_DYE, "<#33CCFF><bold>Deshacer cambios"),
      ADVANCED(10, Material.KNOWLEDGE_BOOK, "<#33CCFF><bold>Opciones avanzadas");

      final int slot;
      final Material mat;
      final String name;

      private Tool(int slot, Material mat, String name) {
         this.slot = slot;
         this.mat = mat;
         this.name = name;
      }
   }
}
