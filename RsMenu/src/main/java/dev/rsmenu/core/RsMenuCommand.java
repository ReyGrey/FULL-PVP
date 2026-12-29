package dev.rsmenu.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import dev.rsmenu.RsMenuPlugin;
import dev.rsmenu.menus.Menu;
import dev.rsmenu.storage.Storage;
import dev.rsmenu.util.Text;

public final class RsMenuCommand implements TabExecutor {
   private static final List<String> SUBS = List.of("help", "editor", "create", "open", "edit", "delete", "reload", "list", "migrate", "preview", "data", "version");
   private static final List<String> DATA_OPS = List.of("get", "set", "overwrite", "math", "del", "clear", "list");
   private final RsMenuPlugin plugin;

   public RsMenuCommand(RsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   private boolean perm(CommandSender s, String node) {
      if (s.hasPermission(node)) {
         return true;
      } else {
         this.plugin.msg(s, "<red>Te falta el permiso <white>" + node + "<red>.");
         return false;
      }
   }

   private Player player(CommandSender s) {
      if (s instanceof Player p) {
         return p;
      } else {
         this.plugin.msg(s, "<red>Solo jugadores pueden usar esto.");
         return null;
      }
   }

   @Override
   public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
      if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
         this.help(s);
         return true;
      }

      switch (a[0].toLowerCase(Locale.ROOT)) {
         case "editor": {
            Player p = this.player(s);
            if (p != null && this.perm(s, "rsmenu.editor")) {
               if (a.length > 1 && a[1].equalsIgnoreCase("resume")) {
                  this.plugin.editor().resume(p);
               } else {
                  this.plugin.editor().openMain(p);
               }
            }
            break;
         }
         case "input": {
            Player p = this.player(s);
            if (p != null && this.perm(s, "rsmenu.editor")) {
               if (a.length > 1 && a[1].equalsIgnoreCase("accept")) {
                  this.plugin.chat().accept(p);
               } else {
                  this.plugin.chat().cancel(p);
               }
            }
            break;
         }
         case "create": {
            Player p = this.player(s);
            if (p == null || !this.perm(s, "rsmenu.create")) {
               return true;
            }

            if (a.length < 2) {
               this.plugin.msg(s, "<gray>Uso: <white>/rsmenu create <id>");
               return true;
            }

            String id = a[1].toLowerCase(Locale.ROOT);
            if (!Storage.validId(id)) {
               this.plugin.msg(s, "<red>ID no válido (a-z, 0-9, - y _).");
            } else if (this.plugin.menus().exists(id)) {
               this.plugin.msg(s, "<red>Ya existe ese menú.");
            } else {
               this.plugin.editor().createMenu(p, id);
            }
            break;
         }
         case "edit": {
            Player p = this.player(s);
            if (p != null && this.perm(s, "rsmenu.edit")) {
               if (a.length < 2) {
                  this.plugin.msg(s, "<gray>Uso: <white>/rsmenu edit <id>");
               } else {
                  this.plugin.editor().openEditorFor(p, a[1].toLowerCase(Locale.ROOT));
               }
            }
            break;
         }
         case "delete": {
            Player p = this.player(s);
            if (p != null && this.perm(s, "rsmenu.delete")) {
               if (a.length < 2) {
                  this.plugin.msg(s, "<gray>Uso: <white>/rsmenu delete <id>");
               } else {
                  this.plugin.editor().confirmDelete(p, a[1].toLowerCase(Locale.ROOT));
               }
            }
            break;
         }
         case "reload":
            if (this.perm(s, "rsmenu.reload")) {
               this.plugin.reload();
               this.plugin.msg(s, "<green>Configuración y menús recargados.");
            }
            break;
         case "list":
            if (this.perm(s, "rsmenu.editor")) {
               List<Menu> all = new ArrayList<>(this.plugin.menus().all());
               this.plugin
                  .msg(
                     s,
                     "<gray>Menús (<white>"
                        + all.size()
                        + "<gray>): <white>"
                        + String.join("<gray>, <white>", all.stream().map(m -> m.id + (m.isDialog() ? " <dark_gray>(diálogo)<white>" : "")).toList())
                  );
            }
            break;
         case "open":
         case "preview": {
            if (a.length < 2) {
               this.plugin.msg(s, "<gray>Uso: <white>/rsmenu " + a[0] + " <id> [jugador]");
               return true;
            }

            Menu m = this.plugin.menus().get(a[1]);
            if (m == null) {
               this.plugin.msg(s, "<red>Ese menú no existe.");
               return true;
            }

            Player target;
            if (a.length > 2) {
               if (!this.perm(s, "rsmenu.open.others")) {
                  return true;
               }

               target = Bukkit.getPlayerExact(a[2]);
               if (target == null) {
                  this.plugin.msg(s, "<red>Jugador no conectado.");
                  return true;
               }
            } else {
               target = this.player(s);
               if (target == null) {
                  return true;
               }

               if (!s.hasPermission("rsmenu.open." + m.id) && !s.hasPermission("rsmenu.open.*") && !s.hasPermission("rsmenu.admin")) {
                  this.plugin.msg(s, "<red>Te falta el permiso <white>rsmenu.open." + m.id + "<red>.");
                  return true;
               }
            }

            this.plugin.nav().clear(target.getUniqueId());
            this.plugin.menus().open(target, m);
            break;
         }
         case "migrate":
            if (!this.perm(s, "rsmenu.migrate")) {
               return true;
            }

            if (a.length < 2) {
               this.plugin.msg(s, "<gray>Uso: <white>/rsmenu migrate <deluxemenus|commandpanels> [ruta]</white> · <white>confirm</white> · <white>cancel");
               return true;
            }

            switch (a[1].toLowerCase(Locale.ROOT)) {
               case "confirm":
                  this.plugin.migrator().confirm(s);
                  break;
               case "cancel":
                  this.plugin.migrator().cancel(s);
                  break;
               default:
                  this.plugin.migrator().analyze(s, a[1].toLowerCase(Locale.ROOT), a.length > 2 ? String.join(" ", Arrays.copyOfRange(a, 2, a.length)) : null);
            }
            break;
         case "data":
            if (this.perm(s, "rsmenu.data")) {
               this.data(s, a);
            }
            break;
         case "version":
            this.plugin.msg(s, "<gray>RsMenu <white>" + this.plugin.getPluginMeta().getVersion() + "<gray> (basado en ArkMenu + CommandPanels, GPL-3.0).");
            break;
         default:
            this.help(s);
      }

      return true;
   }

   /** /rsmenu data <get|set|overwrite|math|del|clear|list> <jugador> [clave] [valor] [-s] */
   private void data(CommandSender s, String[] a) {
      List<String> args = new ArrayList<>(Arrays.asList(a));
      boolean silent = args.remove("-s");
      if (args.size() < 3) {
         this.plugin.msg(s, "<gray>Uso: <white>/rsmenu data <get|set|overwrite|math|del|clear|list> <jugador> [clave] [valor] [-s]");
         return;
      }

      String op = args.get(1).toLowerCase(Locale.ROOT);
      UUID id = this.plugin.data().resolve(args.get(2));
      if (id == null) {
         this.plugin.msg(s, "<red>Jugador desconocido.");
         return;
      }

      String key = args.size() > 3 ? args.get(3) : null;
      String value = args.size() > 4 ? String.join(" ", args.subList(4, args.size())) : null;
      String out;
      switch (op) {
         case "get":
            if (key == null) {
               out = "<red>Falta la clave.";
            } else {
               String v = this.plugin.data().get(id, key);
               out = "<gray>" + Text.escape(key) + " = <white>" + Text.escape(v == null ? "(vacío)" : v);
            }
            break;
         case "list":
            out = "<gray>Claves: <white>" + Text.escape(String.join(", ", this.plugin.data().keys(id)));
            break;
         case "set":
         case "overwrite":
            if (key == null || value == null) {
               out = "<red>Faltan clave y valor.";
            } else {
               this.plugin.data().set(id, key, value, op.equals("overwrite"));
               out = "<green>Guardado.";
            }
            break;
         case "math":
            if (key == null || value == null) {
               out = "<red>Uso: math <jugador> <clave> <+n|-n|*n|/n|=n>";
            } else {
               out = this.plugin.data().math(id, key, value) ? "<green>Hecho: <white>" + Text.escape(this.plugin.data().get(id, key)) : "<red>Operación no válida.";
            }
            break;
         case "del":
            if (key == null) {
               out = "<red>Falta la clave.";
            } else {
               this.plugin.data().del(id, key);
               out = "<green>Borrado.";
            }
            break;
         case "clear":
            this.plugin.data().clear(id);
            out = "<green>Datos del jugador borrados.";
            break;
         default:
            out = "<red>Operación desconocida.";
      }

      if (!silent || out.startsWith("<red>")) {
         this.plugin.msg(s, out);
      }
   }

   private void help(CommandSender s) {
      this.plugin.msg(s, "<gray>Comandos disponibles:");

      for (String l : new String[]{
         "/rsmenu editor",
         "/rsmenu create <id>",
         "/rsmenu edit <id>",
         "/rsmenu delete <id>",
         "/rsmenu open <id> [jugador]",
         "/rsmenu preview <id>",
         "/rsmenu list",
         "/rsmenu reload",
         "/rsmenu migrate <deluxemenus|commandpanels> [ruta]",
         "/rsmenu data <get|set|overwrite|math|del|clear|list> <jugador> [clave] [valor]",
         "/rsmenu version"
      }) {
         s.sendMessage(this.plugin.text().parse(null, this.plugin.style().bullet(this.plugin.style().cyan, Text.escape(l))));
      }
   }

   @Override
   public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
      List<String> out = new ArrayList<>();
      String last = a[a.length - 1].toLowerCase(Locale.ROOT);
      if (a.length == 1) {
         out.addAll(SUBS);
      } else if (a.length == 2 && Set.of("open", "edit", "delete", "preview").contains(a[0].toLowerCase(Locale.ROOT))) {
         this.plugin.menus().all().forEach(m -> out.add(m.id));
      } else if (a.length == 2 && a[0].equalsIgnoreCase("migrate")) {
         out.addAll(List.of("deluxemenus", "commandpanels", "confirm", "cancel"));
      } else if (a.length == 2 && a[0].equalsIgnoreCase("data")) {
         out.addAll(DATA_OPS);
      } else if (a.length == 3 && (a[0].equalsIgnoreCase("open") || a[0].equalsIgnoreCase("data"))) {
         Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
      }

      out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
      return out;
   }
}
