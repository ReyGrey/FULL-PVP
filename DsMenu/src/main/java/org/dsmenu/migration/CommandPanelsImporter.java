package org.dsmenu.migration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.dsmenu.menus.Menu;
import org.dsmenu.storage.Storage;
import org.dsmenu.util.Legacy;

/**
 * CommandPanels (formato v2, 4.x) -> DsMenu. Convierte paneles "inventory" y "dialog".
 * Los paneles "floodgate" no se importan: DsMenu genera el formulario de Bedrock automáticamente.
 */
public final class CommandPanelsImporter implements Importer {
   private static final Set<String> PANEL_KEYS = Set.of(
      "title",
      "type",
      "conditions",
      "command",
      "aliases",
      "rows",
      "floodgate",
      "update-delay",
      "inventory-lock",
      "open",
      "close",
      "outside",
      "layout",
      "items",
      "columns",
      "escapable",
      "has-exit-button"
   );
   private static final Set<String> ITEM_KEYS = Set.of(
      "material",
      "stack",
      "name",
      "lore",
      "attributes",
      "tooltip",
      "animate",
      "conditions",
      "actions",
      "left-click",
      "right-click",
      "shift-left-click",
      "shift-right-click",
      "damage",
      "item-model",
      "custom-model-data",
      "leather-color",
      "armor-trim",
      "potion-color",
      "potion",
      "tooltip-style",
      "banner",
      "enchantments",
      "type"
   );
   /** Propiedades de los componentes de diálogo que se copian tal cual. */
   private static final List<String> DIALOG_PROPS = List.of(
      "type", "width", "height", "tooltip", "url", "clipboard", "initial", "max-length", "start", "end", "step", "options", "multiline-rows", "multiline-height", "text"
   );
   private static final Pattern ITEM_ARGS = Pattern.compile("(\\w+)=((\"[^\"]*\")|\\S+)");

   @Override
   public String defaultPath() {
      return "CommandPanels/panels";
   }

   @Override
   public String name() {
      return "CommandPanels";
   }

   private static String mm(String s) {
      return s == null ? null : Legacy.toMiniMessage(s);
   }

   @Override
   public Importer.Result convert(String fileName, YamlConfiguration original) {
      YamlConfiguration y = new YamlConfiguration();

      try {
         y.loadFromString(original.saveToString().replace("%commandpanels_", "%dsmenu_"));
      } catch (InvalidConfigurationException var13) {
         y = original;
      }

      String type = y.getString("type", "inventory").toLowerCase(Locale.ROOT);
      Importer.Report r = new Importer.Report();
      Menu m = new Menu();
      m.id = Storage.sanitize(fileName.replaceFirst("(?i)\\.ya?ml$", ""));
      if (type.equals("floodgate")) {
         r.unsupported.add("Panel de tipo floodgate: no se importa. DsMenu crea el formulario de Bedrock automáticamente a partir del menú de inventario (opción 'bedrock').");
         return new Importer.Result(null, r);
      } else if (!type.equals("inventory") && !type.equals("dialog")) {
         r.unsupported.add("Tipo de panel desconocido: " + type);
         return new Importer.Result(null, r);
      } else {
         m.type = type;
         m.title = mm(y.getString("title", m.id));
         m.conditions = blankToNull(y.getString("conditions"));
         String cmd = y.getString("command", "").trim();
         if (!cmd.isEmpty()) {
            if (cmd.contains(" ")) {
               r.warnings.add("command '" + cmd + "' tiene espacios: solo se usa la primera palabra.");
            }

            m.openCommand = cmd.split("\\s+")[0].replace("/", "");
         }

         m.aliases.addAll(y.getStringList("aliases"));
         r.converted.add("título, condiciones, comando y alias");
         this.commandSection(y.getConfigurationSection("open"), m.openReq, m.openActions, m.openDeny, r, "open");
         if (type.equals("inventory")) {
            String rows = y.getString("rows", "1").trim();
            if (rows.matches("\\d+")) {
               m.rows = Math.max(1, Math.min(6, Integer.parseInt(rows)));
            } else {
               m.inventoryType = rows.toUpperCase(Locale.ROOT);
               r.converted.add("rows '" + rows + "' -> inventory-type");
            }

            m.lock = Boolean.parseBoolean(y.getString("inventory-lock", "false"));
            List<String> closeReq = new ArrayList<>();
            this.commandSection(y.getConfigurationSection("close"), closeReq, m.closeActions, new ArrayList<>(), r, "close");
            List<String> outReq = new ArrayList<>();
            this.commandSection(y.getConfigurationSection("outside"), outReq, m.outsideActions, new ArrayList<>(), r, "outside");
            if (!closeReq.isEmpty() || !outReq.isEmpty()) {
               r.unsupported.add("Requisitos en close/outside: DsMenu no los admite (se ignoraron).");
            }

            if (!y.getString("floodgate", "").isBlank()) {
               m.bedrock = "auto";
               r.warnings.add("floodgate: " + y.getString("floodgate") + " -> bedrock: auto (formulario generado a partir de este menú).");
            }
         } else {
            m.rows = 1;

            for (String k : List.of("columns", "escapable")) {
               if (y.contains(k)) {
                  m.extra.put(k, y.getString(k));
               }
            }

            if (y.contains("has-exit-button")) {
               m.extra.put("exit-button", y.getString("has-exit-button"));
            }

            if (!y.getString("floodgate", "").isBlank()) {
               r.warnings.add("floodgate en un diálogo: los jugadores de Bedrock verán el diálogo normal si su cliente lo soporta.");
            }
         }

         this.items(y, m, r, type.equals("dialog"));
         if (type.equals("inventory")) {
            if (y.contains("update-delay")) {
               try {
                  m.updateTicks = Math.max(0, Integer.parseInt(y.getString("update-delay", "0").trim()));
               } catch (NumberFormatException var12) {
                  r.warnings.add("update-delay no numérico: " + y.getString("update-delay"));
               }
            } else if (this.usesPlaceholders(m)) {
               m.updateTicks = 20;
               r.converted.add("update-delay por defecto de CommandPanels (20 ticks) porque hay placeholders");
            }
         }

         for (String kx : y.getKeys(false)) {
            if (!PANEL_KEYS.contains(kx)) {
               r.unsupported.add("clave de panel sin equivalente: " + kx);
            }
         }

         return new Importer.Result(m, r);
      }
   }

   private boolean usesPlaceholders(Menu m) {
      for (Menu.Item it : m.items.values()) {
         if (it.name != null && it.name.contains("%") || it.lore.stream().anyMatch(l -> l.contains("%")) || it.material.contains("%")) {
            return true;
         }
      }

      return false;
   }

   private static String blankToNull(String s) {
      return s != null && !s.isBlank() ? s : null;
   }

   private void items(YamlConfiguration y, Menu m, Importer.Report r, boolean dialog) {
      ConfigurationSection items = y.getConfigurationSection("items");
      ConfigurationSection layout = y.getConfigurationSection("layout");
      if (items == null) {
         r.warnings.add("El panel no tiene sección 'items'.");
      } else {
         Map<String, TreeMap<Integer, List<Integer>>> placement = new LinkedHashMap<>();
         if (layout != null) {
            for (String slotKey : layout.getKeys(false)) {
               int slot;
               if (slotKey.equalsIgnoreCase("fill")) {
                  slot = Menu.FILL;
               } else {
                  try {
                     slot = Integer.parseInt(slotKey.trim());
                  } catch (NumberFormatException var16) {
                     r.unsupported.add("layout: slot '" + slotKey + "' no numérico (¿placeholder?).");
                     continue;
                  }
               }

               List<String> ids = layout.getStringList(slotKey);

               for (int i = 0; i < ids.size(); i++) {
                  int prio = ids.size() - i;
                  placement.computeIfAbsent(ids.get(i), k -> new TreeMap<>()).computeIfAbsent(prio, k -> new ArrayList<>()).add(slot);
               }
            }
         }

         for (String id : items.getKeys(false)) {
            ConfigurationSection s = items.getConfigurationSection(id);
            if (s != null) {
               Menu.Item base = this.item(id, s, r, dialog);
               TreeMap<Integer, List<Integer>> where = placement.get(id);
               if (where == null) {
                  if (!dialog) {
                     r.warnings.add("'" + id + "' no aparece en layout (se importa sin slot).");
                  }

                  base.key = m.uniqueKey(id);
                  m.items.put(base.key, base);
               } else {
                  boolean first = true;

                  for (Map.Entry<Integer, List<Integer>> e : where.descendingMap().entrySet()) {
                     Menu.Item it = first ? base : base.copy();
                     it.key = m.uniqueKey(first ? id : id + "-p" + e.getKey());
                     it.slots = new ArrayList<>(e.getValue());
                     it.priority = e.getKey() - 1;
                     m.items.put(it.key, it);
                     first = false;
                  }
               }
            }
         }

         r.converted.add(m.items.size() + " objeto(s)");
      }
   }

   private Menu.Item item(String id, ConfigurationSection s, Importer.Report r, boolean dialog) {
      Menu.Item it = new Menu.Item();
      it.key = id;
      String mat = s.getString("material", dialog ? "PAPER" : "STONE").trim();
      if (mat.toLowerCase(Locale.ROOT).startsWith("[mmo]")) {
         r.unsupported.add("'" + id + "': material MMOItems no soportado (" + mat + "), se usa BARRIER.");
         mat = "BARRIER";
      }

      it.material = mat;
      String stack = s.getString("stack", "1").trim();

      try {
         it.amount = Math.max(1, (int)Double.parseDouble(stack));
      } catch (NumberFormatException var10) {
         r.unsupported.add("'" + id + "': stack con placeholder no soportado (" + stack + ").");
      }

      String name = s.getString("name", "");
      it.name = name.isEmpty() ? null : mm(name);

      for (String l : s.getStringList("lore")) {
         it.lore.add(mm(l));
      }

      it.hideAttributes = !Boolean.parseBoolean(s.getString("attributes", "false"));
      it.hideTooltip = !Boolean.parseBoolean(s.getString("tooltip", "true")) && !dialog;
      it.conditions = blankToNull(s.getString("conditions"));
      String dmg = s.getString("damage", "0").trim();
      if (dmg.equals("-1")) {
         it.damage = -1;
      } else {
         try {
            it.damage = Math.max(0, Integer.parseInt(dmg));
         } catch (NumberFormatException var9) {
            r.unsupported.add("'" + id + "': damage con placeholder no soportado.");
         }
      }

      it.itemModel = s.getString("item-model");
      it.customModelData = s.getString("custom-model-data");
      it.leatherColor = s.getString("leather-color");
      it.armorTrim = s.getString("armor-trim");
      it.potionColor = s.getString("potion-color");
      it.potion = s.getString("potion");
      it.tooltipStyle = s.getString("tooltip-style");
      it.banner.addAll(s.getStringList("banner"));
      it.enchantments.addAll(s.getStringList("enchantments"));
      if (!s.getString("animate", "").isBlank()) {
         r.unsupported.add("'" + id + "': animate no soportado (usa update-ticks y placeholders).");
      }

      List<String> anyReq = new ArrayList<>();
      this.commandSection(s.getConfigurationSection("actions"), anyReq, it.actions, it.deny, r, id + ".actions");
      List<String> reqSources = new ArrayList<>();
      if (!anyReq.isEmpty()) {
         reqSources.add("actions");
      }

      String[][] clicks = new String[][]{{"left-click", "L"}, {"right-click", "R"}, {"shift-left-click", "SL"}, {"shift-right-click", "SR"}};

      for (String[] c : clicks) {
         List<String> req = new ArrayList<>();
         List<String> target = switch (c[1]) {
            case "L" -> it.left;
            case "R" -> it.right;
            case "SL" -> it.shiftLeft;
            default -> it.shiftRight;
         };
         this.commandSection(s.getConfigurationSection(c[0]), req, target, it.deny, r, id + "." + c[0]);
         if (!req.isEmpty()) {
            reqSources.add(c[0]);
            if (anyReq.isEmpty()) {
               anyReq.addAll(req);
            } else if (!anyReq.equals(req)) {
               r.unsupported.add("'" + id + "': requisitos distintos por tipo de clic (" + c[0] + "); solo se aplicaron los de " + reqSources.get(0) + ".");
            }
         }
      }

      if (!it.actions.isEmpty() && (!it.left.isEmpty() || !it.right.isEmpty() || !it.shiftLeft.isEmpty() || !it.shiftRight.isEmpty())) {
         r.warnings.add("'" + id + "': en CommandPanels 'actions' sustituye a los clics específicos; en DsMenu se ejecutan ambos. Revísalo.");
      }

      it.clickReq.addAll(anyReq);
      if (reqSources.size() == 1 && !reqSources.get(0).equals("actions")) {
         r.warnings.add("'" + id + "': requisitos de " + reqSources.get(0) + " aplicados a todos los clics.");
      }

      if (dialog) {
         for (String k : DIALOG_PROPS) {
            if (s.contains(k)) {
               it.extra.put(k, s.isList(k) ? new ArrayList<>(s.getStringList(k)) : s.getString(k));
            }
         }

         if ("text".equalsIgnoreCase(s.getString("type", ""))) {
            it.material = "PAPER";
         }
      }

      for (String k : s.getKeys(false)) {
         if (!ITEM_KEYS.contains(k) && !(dialog && DIALOG_PROPS.contains(k)) && !k.equals("placeholder")) {
            r.unsupported.add("'" + id + "': propiedad sin equivalente: " + k);
         }
      }

      return it;
   }

   /** Sección {requirements, commands, fail} de CommandPanels. */
   private void commandSection(ConfigurationSection sec, List<String> req, List<String> cmds, List<String> fail, Importer.Report r, String where) {
      if (sec != null) {
         for (String x : sec.getStringList("requirements")) {
            String line = this.requirement(x, r, where);
            if (line != null) {
               req.add(line);
            }
         }

         cmds.addAll(this.commands(sec.getStringList("commands"), r, where));
         List<String> f = this.commands(sec.getStringList("fail"), r, where + ".fail");
         if (!f.isEmpty() && !fail.containsAll(f)) {
            fail.addAll(f);
         }
      }
   }

   private String requirement(String raw, Importer.Report r, String where) {
      String t = raw.trim();
      String[] parts = t.split("\\s+", 2);
      String tag = parts[0].toLowerCase(Locale.ROOT);
      String args = parts.length > 1 ? parts[1].trim() : "";
      switch (tag) {
         case "[vault]":
            return "take-money: " + args;
         case "[xp]":
            return "take-xp: " + args;
         case "[data]":
            return "take-data: " + args;
         case "[conditions]":
            return "expression: " + args;
         case "[item]":
            Map<String, String> map = new LinkedHashMap<>();
            Matcher mt = ITEM_ARGS.matcher(args);

            while (mt.find()) {
               map.put(mt.group(1).toLowerCase(Locale.ROOT), mt.group(2).replaceAll("^\"|\"$", ""));
            }

            if (!map.containsKey("material")) {
               r.unsupported.add(where + ": [item] sin material: " + raw);
               return null;
            } else {
               for (String k : List.of("model", "custom", "source")) {
                  if (map.containsKey(k)) {
                     r.unsupported.add(where + ": [item] " + k + "= no soportado (se ignora): " + raw);
                  }
               }

               boolean remove = Boolean.parseBoolean(map.getOrDefault("remove", "true"));
               return (remove ? "take-item: " : "item: ") + map.get("material") + " " + map.getOrDefault("amount", "1");
            }
         default:
            r.unsupported.add(where + ": requisito no soportado: " + raw);
            return null;
      }
   }

   private List<String> commands(List<String> in, Importer.Report r, String where) {
      List<String> out = new ArrayList<>();

      for (String raw : in) {
         String t = raw.trim();
         String[] parts = t.split("\\s+", 2);
         String tag = parts[0].toLowerCase(Locale.ROOT);
         String args = parts.length > 1 ? parts[1].trim() : "";
         switch (tag) {
            case "[msg]":
               out.add("[message] " + mm(args));
               break;
            case "[open]":
               out.add("[open] " + Storage.sanitize(args));
               break;
            case "[previous]":
               out.add("[back]");
               break;
            case "[close]":
            case "[refresh]":
               out.add(tag);
               break;
            case "[teleport]":
               if (args.contains("player=")) {
                  r.unsupported.add(where + ": [teleport] player= no soportado (se teletransporta a quien hace clic).");
               }

               out.add("[teleport] " + args.replaceAll("\\s*player=\\S+", ""));
               break;
            case "[console]":
            case "[chat]":
            case "[sound]":
            case "[stopsound]":
            case "[server]":
            case "[give]":
            case "[grant]":
            case "[session]":
            case "[data]":
            case "[delay]":
               out.add(tag + " " + args);
               break;
            default:
               r.unsupported.add(where + ": comando no soportado: " + raw);
         }
      }

      return out;
   }
}
