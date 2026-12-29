package org.dsmenu.actions;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.persistence.PersistentDataType;
import org.dsmenu.DsMenuPlugin;
import org.dsmenu.menus.Menu;
import org.dsmenu.menus.MenuHolder;
import org.dsmenu.util.Tasks;
import org.dsmenu.util.Text;

/**
 * Acciones "[etiqueta] argumentos". Une las de ArkMenu y las de CommandPanels.
 */
public final class Actions {
   public static final Set<String> TAGS = Set.of(
      "player",
      "console",
      "chat",
      "message",
      "msg",
      "minimessage",
      "broadcast",
      "title",
      "actionbar",
      "sound",
      "stopsound",
      "close",
      "open",
      "back",
      "previous",
      "refresh",
      "nextpage",
      "prevpage",
      "giveitem",
      "give",
      "takeitem",
      "takemoney",
      "givemoney",
      "delay",
      "teleport",
      "server",
      "grant",
      "session",
      "data"
   );
   /** Etiquetas que solo puede añadir un administrador desde el editor. */
   public static final Set<String> ADMIN_TAGS = Set.of("console", "grant");
   private final DsMenuPlugin plugin;
   private final Map<String, String> soundKeys = new HashMap<>();

   public Actions(DsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   public static String tagOf(String line) {
      String t = line.trim();
      int e = t.indexOf(']');
      return t.startsWith("[") && e >= 0 ? t.substring(1, e).trim().toLowerCase(Locale.ROOT) : null;
   }

   public static String validate(String line) {
      String tag = tagOf(line);
      if (tag == null) {
         return "Formato: [tipo] argumentos";
      } else {
         return TAGS.contains(tag) ? null : "Acción desconocida: " + tag;
      }
   }

   public void run(Player p, List<String> list) {
      if (list != null && !list.isEmpty()) {
         this.run(p, new ArrayList<>(list), 0);
      }
   }

   private void run(Player p, List<String> list, int from) {
      for (int i = from; i < list.size(); i++) {
         String raw = list.get(i).trim();
         String tag = tagOf(raw);
         if (tag != null) {
            String arg = this.plugin.text().resolve(p, raw.substring(raw.indexOf(']') + 1).trim());
            if (tag.equals("delay")) {
               long ticks = 20L;

               try {
                  ticks = Math.max(1L, Math.min(1200L, Long.parseLong(arg.trim())));
               } catch (NumberFormatException var11) {
               }

               int next = i + 1;
               Tasks.playerLater(p, ticks, () -> {
                  if (p.isOnline()) {
                     this.run(p, list, next);
                  }
               });
               return;
            }

            try {
               this.exec(p, tag, arg);
            } catch (Exception var12) {
               this.plugin.getLogger().warning("Error en acción '" + raw + "': " + var12);
            }
         }
      }
   }

   private void exec(Player p, String tag, String arg) {
      switch (tag) {
         case "player":
            p.performCommand(strip(arg));
            break;
         case "console":
            if (this.plugin.getConfig().getBoolean("allow-console-actions", true)) {
               String c = strip(arg);
               Tasks.global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c));
            }
            break;
         case "chat":
            p.chat(arg);
            break;
         case "message":
         case "msg":
         case "minimessage":
            p.sendMessage(this.plugin.text().parse(p, arg));
            break;
         case "broadcast":
            Bukkit.broadcast(this.plugin.text().parse(p, arg));
            break;
         case "actionbar":
            p.sendActionBar(this.plugin.text().parse(p, arg));
            break;
         case "title":
            this.title(p, arg);
            break;
         case "sound":
            this.sound(p, arg);
            break;
         case "stopsound":
            this.stopSound(p, arg);
            break;
         case "close":
            p.closeInventory();
            break;
         case "open":
            Menu target = this.plugin.menus().get(arg.trim().toLowerCase(Locale.ROOT));
            if (target == null) {
               this.plugin.getLogger().warning("[open] menú inexistente: " + arg);
               return;
            }

            String cur = this.plugin.menus().currentMenu(p);
            if (cur != null) {
               this.plugin.nav().push(p.getUniqueId(), cur);
            }

            this.plugin.menus().open(p, target);
            break;
         case "back":
         case "previous":
            String prev = this.plugin.nav().pop(p.getUniqueId());
            Menu m = prev == null ? null : this.plugin.menus().get(prev);
            if (m == null) {
               p.closeInventory();
            } else {
               this.plugin.menus().open(p, m);
            }
            break;
         case "refresh":
            MenuHolder h = this.holder(p);
            if (h != null) {
               this.plugin.menus().render(h);
            }
            break;
         case "nextpage":
            this.page(p, 1);
            break;
         case "prevpage":
            this.page(p, -1);
            break;
         case "giveitem":
         case "give":
            this.giveTake(p, arg, true);
            break;
         case "takeitem":
            this.giveTake(p, arg, false);
            break;
         case "takemoney":
            Double t = num(arg);
            if (t != null) {
               this.plugin.integrations().withdraw(p, t);
            }
            break;
         case "givemoney":
            Double g = num(arg);
            if (g != null) {
               this.plugin.integrations().deposit(p, g);
            }
            break;
         case "teleport":
            this.teleport(p, arg);
            break;
         case "server":
            this.server(p, arg.trim());
            break;
         case "grant":
            this.grant(p, arg);
            break;
         case "session":
            this.session(p, arg);
            break;
         case "data":
            this.data(p, arg);
      }
   }

   private static Double num(String s) {
      try {
         return Double.parseDouble(s.trim());
      } catch (NumberFormatException var2) {
         return null;
      }
   }

   private static String strip(String c) {
      return c.startsWith("/") ? c.substring(1) : c;
   }

   private MenuHolder holder(Player p) {
      return p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder h ? h : null;
   }

   private void page(Player p, int delta) {
      MenuHolder h = this.holder(p);
      if (h != null) {
         int np = Math.max(1, Math.min(h.menu.pages(), h.page + delta));
         if (np != h.page) {
            h.page = np;
            this.plugin.menus().render(h);
         }
      }
   }

   /** "Título;Subtítulo[;entrada;permanencia;salida]" (en ticks). */
   private void title(Player p, String arg) {
      String[] a = arg.split(";");
      Component t = this.plugin.text().parse(null, a.length > 0 ? a[0] : "");
      Component s = this.plugin.text().parse(null, a.length > 1 ? a[1] : "");
      long in = 10L;
      long stay = 70L;
      long out = 20L;

      try {
         if (a.length > 4) {
            in = Long.parseLong(a[2].trim());
            stay = Long.parseLong(a[3].trim());
            out = Long.parseLong(a[4].trim());
         }
      } catch (NumberFormatException var13) {
      }

      p.showTitle(Title.title(t, s, Title.Times.times(Duration.ofMillis(in * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(out * 50L))));
   }

   /**
    * Admite ambos formatos: "sonido [volumen] [tono]" (ArkMenu) y
    * "sonido volume=1 pitch=1 category=MASTER" (CommandPanels).
    */
   public void sound(Player p, String arg) {
      String[] a = arg.trim().split("[ ,]+");
      if (a.length != 0 && !a[0].isEmpty()) {
         float vol = 1.0F;
         float pitch = 1.0F;
         SoundCategory cat = SoundCategory.MASTER;
         int positional = 0;

         for (int i = 1; i < a.length; i++) {
            String x = a[i];

            try {
               if (x.startsWith("volume=")) {
                  vol = Float.parseFloat(x.substring(7));
               } else if (x.startsWith("pitch=")) {
                  pitch = Float.parseFloat(x.substring(6));
               } else if (x.startsWith("category=")) {
                  cat = SoundCategory.valueOf(x.substring(9).toUpperCase(Locale.ROOT));
               } else if (positional == 0) {
                  vol = Float.parseFloat(x);
                  positional++;
               } else if (positional == 1) {
                  pitch = Float.parseFloat(x);
                  positional++;
               }
            } catch (IllegalArgumentException var11) {
            }
         }

         p.playSound(p.getLocation(), this.resolveSound(a[0]), cat, vol, pitch);
      }
   }

   private void stopSound(Player p, String arg) {
      String n = arg.trim().split("\\s+")[0];
      if (n.isEmpty() || n.equals("*")) {
         p.stopAllSounds();
      } else {
         p.stopSound(this.resolveSound(n));
      }
   }

   private String resolveSound(String n) {
      if (!n.contains(".") && !n.contains(":")) {
         synchronized (this.soundKeys) {
            if (this.soundKeys.isEmpty()) {
               for (Sound s : Registry.SOUNDS) {
                  NamespacedKey k = Registry.SOUNDS.getKey(s);
                  if (k != null) {
                     this.soundKeys.put(k.value().replace('.', '_').toUpperCase(Locale.ROOT), k.asString());
                  }
               }
            }

            return this.soundKeys.getOrDefault(n.toUpperCase(Locale.ROOT), n.toLowerCase(Locale.ROOT));
         }
      } else {
         return n.toLowerCase(Locale.ROOT);
      }
   }

   private void giveTake(Player p, String arg, boolean give) {
      String[] a = arg.trim().split("\\s+");
      Material m = Material.matchMaterial(a[0]);
      if (m != null && m.isItem()) {
         int n = 1;
         if (a.length > 1) {
            try {
               n = Math.max(1, Math.min(2304, Integer.parseInt(a[1])));
            } catch (NumberFormatException var8) {
            }
         }

         if (give) {
            Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(m, n));
            left.values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
         } else {
            p.getInventory().removeItem(new ItemStack(m, n));
         }
      } else {
         this.plugin.getLogger().warning("Material desconocido en acción: " + a[0]);
      }
   }

   /** "x y z [world=mundo] [yaw=0] [pitch=0]" */
   private void teleport(Player p, String arg) {
      String[] a = arg.trim().split("\\s+");
      if (a.length < 3) {
         this.plugin.getLogger().warning("[teleport] necesita x y z");
      } else {
         World w = p.getWorld();
         float yaw = p.getLocation().getYaw();
         float pitch = p.getLocation().getPitch();

         for (String v : a) {
            if (v.startsWith("world=")) {
               World ww = Bukkit.getWorld(v.substring(6));
               if (ww != null) {
                  w = ww;
               }
            } else if (v.startsWith("yaw=")) {
               yaw = Float.parseFloat(v.substring(4));
            } else if (v.startsWith("pitch=")) {
               pitch = Float.parseFloat(v.substring(6));
            }
         }

         p.teleportAsync(new Location(w, Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]), yaw, pitch));
      }
   }

   /** Conecta a otro servidor del proxy (BungeeCord/Velocity). */
   private void server(Player p, String server) {
      if (!server.isEmpty()) {
         try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(b);
            out.writeUTF("Connect");
            out.writeUTF(server);
            p.sendPluginMessage(this.plugin, "BungeeCord", b.toByteArray());
         } catch (IOException var5) {
            this.plugin.getLogger().warning("[server] " + var5.getMessage());
         }
      }
   }

   /** "permiso comando": ejecuta el comando como el jugador con un permiso temporal. */
   private void grant(Player p, String arg) {
      if (!this.plugin.getConfig().getBoolean("allow-grant-actions", true)) {
         return;
      }

      String[] parts = arg.trim().split("\\s+", 2);
      if (parts.length < 2) {
         this.plugin.getLogger().warning("[grant] formato: <permiso> <comando>");
      } else {
         PermissionAttachment att = p.hasPermission(parts[0]) ? null : p.addAttachment(this.plugin);
         if (att != null) {
            att.setPermission(parts[0], true);
         }

         try {
            p.performCommand(strip(parts[1]));
         } finally {
            if (att != null) {
               p.removeAttachment(att);
            }
         }
      }
   }

   /** "set clave valor" | "del clave": valores ligeros guardados en el propio jugador (PDC), leídos con %dsmenu_session_clave%. */
   private void session(Player p, String arg) {
      String[] a = arg.trim().split("\\s+", 3);
      if (a.length >= 2) {
         NamespacedKey k = Text.sessionKey(this.plugin, a[1]);
         if (k != null) {
            if (a[0].equalsIgnoreCase("set") && a.length == 3) {
               p.getPersistentDataContainer().set(k, PersistentDataType.STRING, a[2]);
            } else if (a[0].equalsIgnoreCase("del")) {
               p.getPersistentDataContainer().remove(k);
            }
         }
      }
   }

   /** "set|overwrite clave valor" · "math clave +5" · "del clave" · "clear" */
   private void data(Player p, String arg) {
      String[] a = arg.trim().split("\\s+", 3);
      if (a.length >= 1) {
         switch (a[0].toLowerCase(Locale.ROOT)) {
            case "set":
               if (a.length == 3) {
                  this.plugin.data().set(p.getUniqueId(), a[1], a[2], false);
               }
               break;
            case "overwrite":
               if (a.length == 3) {
                  this.plugin.data().set(p.getUniqueId(), a[1], a[2], true);
               }
               break;
            case "math":
               if (a.length == 3) {
                  this.plugin.data().math(p.getUniqueId(), a[1], a[2]);
               }
               break;
            case "del":
               if (a.length >= 2) {
                  this.plugin.data().del(p.getUniqueId(), a[1]);
               }
               break;
            case "clear":
               this.plugin.data().clear(p.getUniqueId());
         }
      }
   }
}
