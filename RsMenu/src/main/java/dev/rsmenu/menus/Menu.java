package dev.rsmenu.menus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Modelo de menú. Base: formato de ArkMenu. Añadidos de CommandPanels: tipo dialog, condiciones
 * lógicas, requisitos de apertura, acciones al clicar fuera, relleno "fill", componentes de objeto
 * (item-model, encantamientos, cuero, pociones, trims, banners...) y formularios de Bedrock.
 */
public final class Menu {
   public static final int FILL = -1;
   private static final Set<String> KNOWN = Set.of(
      "type",
      "title",
      "rows",
      "inventory-type",
      "open-command",
      "aliases",
      "permission",
      "conditions",
      "open-requirements",
      "open-deny-actions",
      "lock",
      "open-sound",
      "update-ticks",
      "open-actions",
      "close-actions",
      "outside-actions",
      "bedrock",
      "items"
   );
   public String id;
   public String type = "inventory";
   public String title = "<gradient:#00C6FF:#0072FF><bold>Menú</bold></gradient>";
   public int rows = 3;
   public String inventoryType;
   public String openCommand;
   public List<String> aliases = new ArrayList<>();
   public String permission;
   public String conditions;
   public List<String> openReq = new ArrayList<>();
   public List<String> openDeny = new ArrayList<>();
   public boolean lock = true;
   public String openSound;
   public int updateTicks = 0;
   public List<String> openActions = new ArrayList<>();
   public List<String> closeActions = new ArrayList<>();
   public List<String> outsideActions = new ArrayList<>();
   public String bedrock;
   public final Map<String, Menu.Item> items = new LinkedHashMap<>();
   public final Map<String, Object> extra = new LinkedHashMap<>();

   public boolean isDialog() {
      return "dialog".equalsIgnoreCase(this.type);
   }

   public int size() {
      return this.rows * 9;
   }

   public int pages() {
      int p = 1;

      for (Menu.Item i : this.items.values()) {
         p = Math.max(p, i.page);
      }

      return p;
   }

   /** Objeto que se ve en el editor para un slot (el de mayor prioridad). */
   public Menu.Item itemAt(int slot) {
      Menu.Item found = null;

      for (Menu.Item i : this.items.values()) {
         if (i.slots.contains(slot) && (found == null || i.priority >= found.priority)) {
            found = i;
         }
      }

      return found;
   }

   /** Objetos ordenados de menor a mayor prioridad (el último que se pinta gana). */
   public List<Menu.Item> byPriority() {
      List<Menu.Item> l = new ArrayList<>(this.items.values());
      l.sort(Comparator.comparingInt(i -> i.priority));
      return l;
   }

   public String uniqueKey(String base) {
      String b = base.replaceAll("[^A-Za-z0-9_-]", "_");
      String k = b;
      int n = 2;

      while (this.items.containsKey(k)) {
         k = b + "-" + n++;
      }

      return k;
   }

   public static Menu load(String id, ConfigurationSection c) {
      Menu m = new Menu();
      m.id = id;
      m.type = c.getString("type", "inventory").toLowerCase(Locale.ROOT);
      m.title = c.getString("title", m.title);
      m.rows = Math.max(1, Math.min(6, c.getInt("rows", 3)));
      m.inventoryType = c.getString("inventory-type");
      m.openCommand = c.getString("open-command");
      m.aliases = new ArrayList<>(c.getStringList("aliases"));
      m.permission = c.getString("permission");
      m.conditions = c.getString("conditions");
      m.openReq = new ArrayList<>(c.getStringList("open-requirements"));
      m.openDeny = new ArrayList<>(c.getStringList("open-deny-actions"));
      m.lock = c.getBoolean("lock", true);
      m.openSound = c.getString("open-sound");
      m.updateTicks = c.getInt("update-ticks", 0);
      m.openActions = new ArrayList<>(c.getStringList("open-actions"));
      m.closeActions = new ArrayList<>(c.getStringList("close-actions"));
      m.outsideActions = new ArrayList<>(c.getStringList("outside-actions"));
      m.bedrock = c.getString("bedrock");
      ConfigurationSection is = c.getConfigurationSection("items");
      if (is != null) {
         for (String k : is.getKeys(false)) {
            ConfigurationSection s = is.getConfigurationSection(k);
            if (s != null) {
               m.items.put(k, Menu.Item.load(k, s));
            }
         }
      }

      for (String kx : c.getKeys(false)) {
         if (!KNOWN.contains(kx)) {
            m.extra.put(kx, plain(c.get(kx)));
         }
      }

      return m;
   }

   public YamlConfiguration toYaml() {
      YamlConfiguration y = new YamlConfiguration();
      if (!"inventory".equals(this.type)) {
         y.set("type", this.type);
      }

      y.set("title", this.title);
      y.set("rows", this.rows);
      setIf(y, "inventory-type", this.inventoryType);
      setIf(y, "open-command", this.openCommand);
      setList(y, "aliases", this.aliases);
      setIf(y, "permission", this.permission);
      setIf(y, "conditions", this.conditions);
      setList(y, "open-requirements", this.openReq);
      setList(y, "open-deny-actions", this.openDeny);
      y.set("lock", this.lock);
      setIf(y, "open-sound", this.openSound);
      if (this.updateTicks > 0) {
         y.set("update-ticks", this.updateTicks);
      }

      setList(y, "open-actions", this.openActions);
      setList(y, "close-actions", this.closeActions);
      setList(y, "outside-actions", this.outsideActions);
      setIf(y, "bedrock", this.bedrock);
      this.extra.forEach(y::set);

      for (Menu.Item i : this.items.values()) {
         i.save(y, "items." + i.key);
      }

      return y;
   }

   public Menu copy() {
      return load(this.id, this.toYaml());
   }

   static boolean notBlank(String s) {
      return s != null && !s.isBlank();
   }

   static void setIf(ConfigurationSection y, String k, String v) {
      if (notBlank(v)) {
         y.set(k, v);
      }
   }

   static void setList(ConfigurationSection y, String k, List<String> v) {
      if (v != null && !v.isEmpty()) {
         y.set(k, new ArrayList<>(v));
      }
   }

   static Object plain(Object o) {
      if (!(o instanceof ConfigurationSection cs)) {
         return o;
      } else {
         Map<String, Object> m = new LinkedHashMap<>();

         for (String k : cs.getKeys(false)) {
            m.put(k, plain(cs.get(k)));
         }

         return m;
      }
   }

   /** Admite: 5 · "0-8" · "1,2,3" · [0, "9-17"] · "fill" (rellena los huecos vacíos). */
   public static void parseSlots(Object o, List<Integer> out) {
      if (o != null) {
         if (o instanceof Collection<?> col) {
            for (Object x : col) {
               parseSlots(x, out);
            }
         } else {
            for (String part : String.valueOf(o).split(",")) {
               part = part.trim();
               if (part.equalsIgnoreCase("fill")) {
                  if (!out.contains(FILL)) {
                     out.add(FILL);
                  }
               } else if (!part.isEmpty()) {
                  try {
                     int dash = part.indexOf('-', 1);
                     if (dash > 0) {
                        int a = Integer.parseInt(part.substring(0, dash).trim());
                        int b = Integer.parseInt(part.substring(dash + 1).trim());

                        for (int i = Math.max(0, Math.min(a, b)); i <= Math.max(a, b) && i < 54; i++) {
                           out.add(i);
                        }
                     } else {
                        int v = Integer.parseInt(part);
                        if (v >= 0 && v < 54) {
                           out.add(v);
                        }
                     }
                  } catch (NumberFormatException var10) {
                  }
               }
            }
         }
      }
   }

   public static final class Item {
      private static final Set<String> KNOWN = Set.of(
         "slot",
         "slots",
         "priority",
         "material",
         "texture",
         "skull-owner",
         "amount",
         "name",
         "lore",
         "glow",
         "hide-tooltip",
         "hide-attributes",
         "custom-model-data",
         "item-model",
         "tooltip-style",
         "leather-color",
         "potion-color",
         "potion",
         "armor-trim",
         "banner",
         "enchantments",
         "damage",
         "page",
         "conditions",
         "actions",
         "left-actions",
         "right-actions",
         "shift-left-actions",
         "shift-right-actions",
         "middle-actions",
         "deny-actions",
         "view-requirements",
         "click-requirements",
         "requirements-mode"
      );
      public String key;
      public List<Integer> slots = new ArrayList<>();
      public int priority = 0;
      public String material = "STONE";
      public String texture;
      public String skullOwner;
      public int amount = 1;
      public String name;
      public List<String> lore = new ArrayList<>();
      public boolean glow;
      public boolean hideTooltip;
      public boolean hideAttributes = true;
      public String customModelData;
      public String itemModel;
      public String tooltipStyle;
      public String leatherColor;
      public String potionColor;
      public String potion;
      public String armorTrim;
      public List<String> banner = new ArrayList<>();
      public List<String> enchantments = new ArrayList<>();
      public int damage = 0;
      public int page = 0;
      public String conditions;
      public List<String> actions = new ArrayList<>();
      public List<String> left = new ArrayList<>();
      public List<String> right = new ArrayList<>();
      public List<String> shiftLeft = new ArrayList<>();
      public List<String> shiftRight = new ArrayList<>();
      public List<String> middle = new ArrayList<>();
      public List<String> deny = new ArrayList<>();
      public List<String> viewReq = new ArrayList<>();
      public List<String> clickReq = new ArrayList<>();
      public String reqMode = "AND";
      /** Claves no reconocidas (y propiedades de diálogo: type, width, tooltip, url, initial...). */
      public final Map<String, Object> extra = new LinkedHashMap<>();

      public boolean isFill() {
         return this.slots.contains(FILL);
      }

      public String extraString(String k, String def) {
         Object v = this.extra.get(k);
         return v == null ? def : String.valueOf(v);
      }

      public List<String> extraList(String k) {
         Object v = this.extra.get(k);
         List<String> out = new ArrayList<>();
         if (v instanceof Collection<?> c) {
            c.forEach(x -> out.add(String.valueOf(x)));
         } else if (v != null) {
            out.add(String.valueOf(v));
         }

         return out;
      }

      public static Menu.Item load(String key, ConfigurationSection s) {
         Menu.Item i = new Menu.Item();
         i.key = key;
         if (s.contains("slots")) {
            Menu.parseSlots(s.get("slots"), i.slots);
         }

         if (s.contains("slot")) {
            Menu.parseSlots(s.get("slot"), i.slots);
         }

         i.priority = s.getInt("priority", 0);
         i.material = s.getString("material", "STONE");
         i.texture = s.getString("texture");
         i.skullOwner = s.getString("skull-owner");
         i.amount = Math.max(1, s.getInt("amount", 1));
         i.name = s.getString("name");
         i.lore = new ArrayList<>(s.getStringList("lore"));
         i.glow = s.getBoolean("glow", false);
         i.hideTooltip = s.getBoolean("hide-tooltip", false);
         i.hideAttributes = s.getBoolean("hide-attributes", true);
         i.customModelData = s.getString("custom-model-data");
         i.itemModel = s.getString("item-model");
         i.tooltipStyle = s.getString("tooltip-style");
         i.leatherColor = s.getString("leather-color");
         i.potionColor = s.getString("potion-color");
         i.potion = s.getString("potion");
         i.armorTrim = s.getString("armor-trim");
         i.banner = new ArrayList<>(s.getStringList("banner"));
         i.enchantments = new ArrayList<>(s.getStringList("enchantments"));
         i.damage = s.getInt("damage", 0);
         i.page = s.getInt("page", 0);
         i.conditions = s.getString("conditions");
         i.actions = new ArrayList<>(s.getStringList("actions"));
         i.left = new ArrayList<>(s.getStringList("left-actions"));
         i.right = new ArrayList<>(s.getStringList("right-actions"));
         i.shiftLeft = new ArrayList<>(s.getStringList("shift-left-actions"));
         i.shiftRight = new ArrayList<>(s.getStringList("shift-right-actions"));
         i.middle = new ArrayList<>(s.getStringList("middle-actions"));
         i.deny = new ArrayList<>(s.getStringList("deny-actions"));
         i.viewReq = new ArrayList<>(s.getStringList("view-requirements"));
         i.clickReq = new ArrayList<>(s.getStringList("click-requirements"));
         i.reqMode = s.getString("requirements-mode", "AND");

         for (String k : s.getKeys(false)) {
            if (!KNOWN.contains(k)) {
               i.extra.put(k, Menu.plain(s.get(k)));
            }
         }

         return i;
      }

      void save(ConfigurationSection y, String p) {
         List<Object> sl = new ArrayList<>();

         for (int x : this.slots) {
            sl.add(x == FILL ? "fill" : x);
         }

         if (sl.size() == 1) {
            y.set(p + ".slot", sl.get(0));
         } else if (!sl.isEmpty()) {
            y.set(p + ".slots", sl);
         }

         if (this.priority != 0) {
            y.set(p + ".priority", this.priority);
         }

         y.set(p + ".material", this.material);
         Menu.setIf(y, p + ".texture", this.texture);
         Menu.setIf(y, p + ".skull-owner", this.skullOwner);
         if (this.amount != 1) {
            y.set(p + ".amount", this.amount);
         }

         if (this.name != null) {
            y.set(p + ".name", this.name);
         }

         Menu.setList(y, p + ".lore", this.lore);
         if (this.glow) {
            y.set(p + ".glow", true);
         }

         if (this.hideTooltip) {
            y.set(p + ".hide-tooltip", true);
         }

         if (!this.hideAttributes) {
            y.set(p + ".hide-attributes", false);
         }

         Menu.setIf(y, p + ".custom-model-data", this.customModelData);
         Menu.setIf(y, p + ".item-model", this.itemModel);
         Menu.setIf(y, p + ".tooltip-style", this.tooltipStyle);
         Menu.setIf(y, p + ".leather-color", this.leatherColor);
         Menu.setIf(y, p + ".potion-color", this.potionColor);
         Menu.setIf(y, p + ".potion", this.potion);
         Menu.setIf(y, p + ".armor-trim", this.armorTrim);
         Menu.setList(y, p + ".banner", this.banner);
         Menu.setList(y, p + ".enchantments", this.enchantments);
         if (this.damage != 0) {
            y.set(p + ".damage", this.damage);
         }

         if (this.page != 0) {
            y.set(p + ".page", this.page);
         }

         Menu.setIf(y, p + ".conditions", this.conditions);
         Menu.setList(y, p + ".actions", this.actions);
         Menu.setList(y, p + ".left-actions", this.left);
         Menu.setList(y, p + ".right-actions", this.right);
         Menu.setList(y, p + ".shift-left-actions", this.shiftLeft);
         Menu.setList(y, p + ".shift-right-actions", this.shiftRight);
         Menu.setList(y, p + ".middle-actions", this.middle);
         Menu.setList(y, p + ".deny-actions", this.deny);
         Menu.setList(y, p + ".view-requirements", this.viewReq);
         Menu.setList(y, p + ".click-requirements", this.clickReq);
         if (!"AND".equalsIgnoreCase(this.reqMode)) {
            y.set(p + ".requirements-mode", this.reqMode);
         }

         this.extra.forEach((k, v) -> y.set(p + "." + k, v));
      }

      public Menu.Item copy() {
         YamlConfiguration y = new YamlConfiguration();
         this.save(y, "i");
         return load(this.key, y.getConfigurationSection("i"));
      }

      /** Todas las listas de acciones del objeto (para validar). */
      public List<String> allActions() {
         List<String> all = new ArrayList<>(this.actions);
         all.addAll(this.left);
         all.addAll(this.right);
         all.addAll(this.shiftLeft);
         all.addAll(this.shiftRight);
         all.addAll(this.middle);
         all.addAll(this.deny);
         return all;
      }
   }
}
