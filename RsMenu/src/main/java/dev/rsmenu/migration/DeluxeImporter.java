package dev.rsmenu.migration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import dev.rsmenu.menus.Menu;
import dev.rsmenu.storage.Storage;
import dev.rsmenu.util.Legacy;

/** DeluxeMenus -> RsMenu (de ArkMenu, ampliado con shift/central, open_requirement y prioridades). */
public final class DeluxeImporter implements Importer {
   private static final Set<String> MENU_KEYS = Set.of(
      "menu_title", "size", "open_command", "update_interval", "open_commands", "close_commands", "open_requirement", "items", "register_command", "inventory_type"
   );
   private static final Set<String> ITEM_KEYS = Set.of(
      "material",
      "slot",
      "slots",
      "display_name",
      "lore",
      "amount",
      "glowing",
      "custom_model_data",
      "priority",
      "click_commands",
      "left_click_commands",
      "right_click_commands",
      "shift_left_click_commands",
      "shift_right_click_commands",
      "middle_click_commands",
      "view_requirement",
      "click_requirement",
      "left_click_requirement",
      "right_click_requirement",
      "shift_left_click_requirement",
      "shift_right_click_requirement",
      "middle_click_requirement",
      "update",
      "hide_attributes",
      "hide_enchantments",
      "hide_effects",
      "hide_unbreakable",
      "hide_tooltip",
      "item_model",
      "tooltip_style",
      "rgb",
      "enchantments",
      "unbreakable",
      "damage"
   );

   @Override
   public String defaultPath() {
      return "DeluxeMenus/gui_menus";
   }

   @Override
   public String name() {
      return "DeluxeMenus";
   }

   private static String legacy(String s) {
      return Legacy.toMiniMessage(s);
   }

   @Override
   public Importer.Result convert(String fileName, YamlConfiguration y) {
      Importer.Report r = new Importer.Report();
      Menu m = new Menu();
      m.id = Storage.sanitize(fileName.replaceFirst("(?i)\\.ya?ml$", ""));
      m.title = legacy(y.getString("menu_title", m.id));
      int size = y.getInt("size", 54);
      m.rows = Math.max(1, Math.min(6, (int)Math.ceil(size / 9.0)));
      if (size > 54) {
         r.warnings.add("size " + size + " > 54: limitado a 6 filas.");
      }

      r.converted.add("título, tamaño (" + m.rows + " filas)");
      if (y.contains("inventory_type")) {
         m.inventoryType = y.getString("inventory_type", "").toUpperCase(Locale.ROOT);
         r.converted.add("inventory_type -> inventory-type " + m.inventoryType);
      }

      List<String> cmds = new ArrayList<>();
      if (y.isList("open_command")) {
         cmds.addAll(y.getStringList("open_command"));
      } else if (y.isString("open_command")) {
         cmds.add(y.getString("open_command"));
      }

      if (!cmds.isEmpty()) {
         m.openCommand = cmds.get(0).replace("/", "").trim();

         for (int i = 1; i < cmds.size(); i++) {
            m.aliases.add(cmds.get(i).replace("/", "").trim());
         }

         r.converted.add("comando(s): " + cmds);
      }

      if (y.contains("update_interval")) {
         m.updateTicks = Math.max(0, y.getInt("update_interval")) * 20;
         r.converted.add("update_interval -> update-ticks " + m.updateTicks);
      }

      m.openActions.addAll(this.actions(y.getStringList("open_commands"), r, "open_commands"));
      m.closeActions.addAll(this.actions(y.getStringList("close_commands"), r, "close_commands"));
      if (y.isConfigurationSection("open_requirement")) {
         Menu.Item tmp = new Menu.Item();
         this.requirements(y.getConfigurationSection("open_requirement"), m.openReq, m.openDeny, tmp, "menú", r, "open_requirement");
         if ("OR".equals(tmp.reqMode)) {
            r.warnings.add("open_requirement con minimum_requirements=1: los requisitos de apertura siempre se evalúan con AND.");
         }

         r.converted.add("open_requirement -> open-requirements");
      }

      for (String k : y.getKeys(false)) {
         if (!MENU_KEYS.contains(k)) {
            r.unsupported.add("clave de menú sin equivalente: " + k);
         }
      }

      ConfigurationSection items = y.getConfigurationSection("items");
      if (items == null) {
         r.warnings.add("El archivo no tiene sección 'items'.");
         return new Importer.Result(m, r);
      } else {
         for (String kx : items.getKeys(false)) {
            ConfigurationSection s = items.getConfigurationSection(kx);
            if (s != null) {
               Menu.Item it = new Menu.Item();
               it.key = m.uniqueKey(kx);
               if (!it.key.equals(kx)) {
                  r.warnings.add("ID de objeto '" + kx + "' renombrado a '" + it.key + "'.");
               }

               Menu.parseSlots(s.get("slots"), it.slots);
               Menu.parseSlots(s.get("slot"), it.slots);
               if (it.slots.isEmpty()) {
                  r.warnings.add("'" + kx + "': sin slot.");
               }

               it.priority = -s.getInt("priority", 0);
               this.material(it, s.getString("material", "STONE"), kx, r);
               it.name = legacy(s.getString("display_name"));

               for (String l : s.getStringList("lore")) {
                  it.lore.add(legacy(l));
               }

               it.amount = Math.max(1, s.getInt("amount", 1));
               it.glow = s.getBoolean("glowing", false);
               it.hideTooltip = s.getBoolean("hide_tooltip", false);
               if (s.contains("custom_model_data")) {
                  it.customModelData = s.getString("custom_model_data");
               }

               it.itemModel = s.getString("item_model");
               it.tooltipStyle = s.getString("tooltip_style");
               it.leatherColor = s.getString("rgb");
               if (s.getBoolean("unbreakable", false)) {
                  it.damage = -1;
               } else {
                  it.damage = Math.max(0, s.getInt("damage", 0));
               }

               for (String en : s.getStringList("enchantments")) {
                  it.enchantments.add(en.replace(";", " ").replace(",", " ").trim());
               }

               it.actions.addAll(this.actions(s.getStringList("click_commands"), r, kx));
               it.left.addAll(this.actions(s.getStringList("left_click_commands"), r, kx));
               it.right.addAll(this.actions(s.getStringList("right_click_commands"), r, kx));
               it.shiftLeft.addAll(this.actions(s.getStringList("shift_left_click_commands"), r, kx));
               it.shiftRight.addAll(this.actions(s.getStringList("shift_right_click_commands"), r, kx));
               it.middle.addAll(this.actions(s.getStringList("middle_click_commands"), r, kx));
               if (s.isConfigurationSection("view_requirement")) {
                  this.requirements(s.getConfigurationSection("view_requirement"), it.viewReq, null, it, kx, r, "view_requirement");
               }

               for (String cx : List.of(
                  "click_requirement",
                  "left_click_requirement",
                  "right_click_requirement",
                  "shift_left_click_requirement",
                  "shift_right_click_requirement",
                  "middle_click_requirement"
               )) {
                  if (s.isConfigurationSection(cx)) {
                     this.requirements(s.getConfigurationSection(cx), it.clickReq, it.deny, it, kx, r, cx);
                     if (!cx.equals("click_requirement")) {
                        r.warnings.add("'" + kx + "': " + cx + " aplicado a todos los clics.");
                     }
                  }
               }

               for (String cxx : s.getKeys(false)) {
                  if (!ITEM_KEYS.contains(cxx)) {
                     r.unsupported.add("'" + kx + "': propiedad sin equivalente: " + cxx);
                  }
               }

               m.items.put(it.key, it);
            }
         }

         r.converted.add(m.items.size() + " objeto(s)");
         return new Importer.Result(m, r);
      }
   }

   private void material(Menu.Item it, String raw, String key, Importer.Report r) {
      String low = raw.toLowerCase(Locale.ROOT);
      if (low.startsWith("basehead-")) {
         it.material = "PLAYER_HEAD";
         it.texture = raw.substring(9);
      } else if (low.startsWith("head-") || low.startsWith("playerhead-")) {
         it.material = "PLAYER_HEAD";
         it.skullOwner = raw.substring(raw.indexOf('-') + 1);
      } else if (low.startsWith("hdb-")) {
         it.material = "[hdb] " + raw.substring(4);
      } else if (low.startsWith("itemsadder-")) {
         it.material = "[itemsadder] " + raw.substring(11);
      } else if (low.startsWith("nexo-")) {
         it.material = "[nexo] " + raw.substring(5);
      } else if (!low.startsWith("oraxen-") && !low.startsWith("mmoitems-") && !low.startsWith("[") && !low.startsWith("texture-") && (!low.contains(":") || low.startsWith("minecraft:"))) {
         Material mat = Material.matchMaterial(raw);
         if (mat == null && !raw.contains("%")) {
            r.warnings.add("'" + key + "': material desconocido '" + raw + "' (se conserva tal cual).");
         }

         it.material = mat == null ? raw : mat.name();
      } else {
         it.material = "BARRIER";
         r.unsupported.add("'" + key + "': material '" + raw + "' no soportado (sustituido por BARRIER).");
      }
   }

   private List<String> actions(List<String> in, Importer.Report r, String where) {
      List<String> out = new ArrayList<>();

      for (String raw : in) {
         String t = raw.trim();
         int e = t.indexOf(']');
         if (t.startsWith("[") && e >= 0) {
            String tag = t.substring(1, e).toLowerCase(Locale.ROOT).trim();
            String arg = t.substring(e + 1).trim();
            if (arg.contains("<delay=") || arg.contains("<chance=")) {
               r.unsupported.add(where + ": modificadores <delay=>/<chance=> no soportados: " + raw);
            } else {
               switch (tag) {
                  case "player":
                  case "console":
                  case "close":
                  case "refresh":
                  case "sound":
                  case "takemoney":
                  case "givemoney":
                  case "delay":
                  case "chat":
                  case "connect":
                     out.add("[" + (tag.equals("connect") ? "server" : tag) + "] " + arg);
                     break;
                  case "message":
                  case "broadcast":
                  case "actionbar":
                  case "title":
                     out.add("[" + tag + "] " + legacy(arg));
                     break;
                  case "minimessage":
                     out.add("[message] " + arg);
                     break;
                  case "openguimenu":
                  case "opengui":
                     out.add("[open] " + arg.toLowerCase(Locale.ROOT));
                     break;
                  case "commandevent":
                     out.add("[player] " + arg);
                     r.warnings.add(where + ": [commandevent] convertido a [player].");
                     break;
                  default:
                     r.unsupported.add(where + ": acción no soportada: " + raw);
               }
            }
         } else {
            r.unsupported.add(where + ": acción sin etiqueta: " + raw);
         }
      }

      return out;
   }

   private void requirements(ConfigurationSection sec, List<String> out, List<String> deny, Menu.Item it, String key, Importer.Report r, String label) {
      ConfigurationSection reqs = sec.getConfigurationSection("requirements");
      if (reqs == null) {
         r.warnings.add("'" + key + "': " + label + " sin 'requirements'.");
      } else {
         int total = reqs.getKeys(false).size();
         int min = sec.getInt("minimum_requirements", total);
         if (sec.contains("minimum_requirements")) {
            if (min == 1 && total > 1) {
               it.reqMode = "OR";
            } else if (min < total) {
               r.warnings.add("'" + key + "': minimum_requirements=" + min + " no equivale a AND/OR; se usó AND.");
            }
         }

         for (String name : reqs.getKeys(false)) {
            ConfigurationSection q = reqs.getConfigurationSection(name);
            if (q != null) {
               String type = q.getString("type", "").toLowerCase(Locale.ROOT).trim();
               boolean neg = type.startsWith("!");
               String base = neg ? type.substring(1) : type;
               String pre = neg ? "!" : "";
               String line = switch (base) {
                  case "has permission" -> pre + "permission: " + q.getString("permission");
                  case "has money" -> pre + "money: " + q.getString("amount");
                  case "has item" -> pre + "item: " + q.getString("material") + " " + q.getInt("amount", 1);
                  case "has exp" -> pre + "xp: " + (q.getBoolean("level", false) ? "levels " : "points ") + q.getString("amount");
                  case "is near" -> null;
                  case "string equals", "string equals ignorecase" -> pre + "placeholder: " + q.getString("input") + " == " + q.getString("output");
                  case "string contains" -> pre + "placeholder: " + q.getString("input") + " contains " + q.getString("output");
                  case "==", "!=", ">=", "<=", ">", "<" -> pre + "placeholder: " + q.getString("input") + " " + base + " " + q.getString("output");
                  default -> null;
               };
               if (line != null && !line.contains("null")) {
                  out.add(line);
               } else {
                  r.unsupported.add("'" + key + "': requisito '" + name + "' (tipo '" + type + "') no soportado.");
               }

               if (q.contains("deny_commands") && deny != null) {
                  deny.addAll(this.actions(q.getStringList("deny_commands"), r, key + "." + name));
               }
            }
         }

         if (deny != null && sec.contains("deny_commands")) {
            deny.addAll(this.actions(sec.getStringList("deny_commands"), r, key + ".deny"));
         }
      }
   }
}
