package dev.rsmenu.menus;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BannerPatternLayers;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ItemArmorTrim;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionType;
import dev.rsmenu.RsMenuPlugin;

/**
 * Construye ItemStacks. Une el constructor de ArkMenu (nombre/lore/cabezas/brillo) con los componentes
 * de CommandPanels (item-model, tooltip-style, cuero, pociones, trims, banners, encantamientos, daño,
 * objetos de HeadDatabase/ItemsAdder/Nexo y "[mc] material[componentes]").
 */
public final class ItemFactory {
   private static final Set<DataComponentType> HIDDEN_ATTRIBUTES = Set.of(
      DataComponentTypes.POTION_CONTENTS,
      DataComponentTypes.ENCHANTMENTS,
      DataComponentTypes.ATTRIBUTE_MODIFIERS,
      DataComponentTypes.DYED_COLOR,
      DataComponentTypes.TRIM,
      DataComponentTypes.BANNER_PATTERNS,
      DataComponentTypes.FIREWORKS,
      DataComponentTypes.JUKEBOX_PLAYABLE,
      DataComponentTypes.BUNDLE_CONTENTS,
      DataComponentTypes.CONTAINER,
      DataComponentTypes.CONTAINER_LOOT,
      DataComponentTypes.STORED_ENCHANTMENTS,
      DataComponentTypes.UNBREAKABLE
   );
   private final RsMenuPlugin plugin;
   private final Set<String> warned = ConcurrentHashMap.newKeySet();

   public ItemFactory(RsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   private void warnOnce(String msg) {
      if (this.warned.add(msg)) {
         this.plugin.getLogger().warning(msg);
      }
   }

   public void clearWarnings() {
      this.warned.clear();
   }

   /** Comprueba el material sin construir el objeto (para el editor). null = válido. */
   public static String validateMaterial(String raw) {
      if (raw == null || raw.isBlank()) {
         return "material vacío";
      } else {
         String t = raw.trim();
         if (t.startsWith("[")) {
            int e = t.indexOf(']');
            String tag = e > 0 ? t.substring(1, e).toLowerCase(Locale.ROOT) : "";
            return Set.of("head", "hdb", "itemsadder", "nexo", "mc").contains(tag) ? null : "etiqueta de material desconocida: " + tag;
         } else if (t.indexOf('%') >= 0) {
            return null;
         } else {
            Material m = Material.matchMaterial(t);
            return m != null && m.isItem() && !m.isAir() ? null : "material desconocido (" + t + ")";
         }
      }
   }

   public ItemStack build(Player p, Menu.Item it) {
      ItemStack st = this.base(p, it);
      st.setAmount(Math.max(1, Math.min(99, it.amount)));
      ItemMeta meta = st.getItemMeta();
      if (meta == null) {
         return st;
      } else {
         if (it.name != null) {
            meta.displayName(this.plugin.text().parse(p, it.name));
         }

         if (!it.lore.isEmpty()) {
            List<Component> lore = new ArrayList<>();

            for (String l : it.lore) {
               for (String line : this.plugin.text().resolve(p, l).split("\\\\n|\n")) {
                  lore.add(this.plugin.text().parse(null, line));
               }
            }

            meta.lore(lore);
         }

         if (it.glow) {
            meta.setEnchantmentGlintOverride(true);
         }

         if (st.getType() == Material.PLAYER_HEAD && meta instanceof SkullMeta sm) {
            if (it.texture != null && !it.texture.isBlank()) {
               sm.setPlayerProfile(textured(it.texture.trim()));
            } else if (it.skullOwner != null && !it.skullOwner.isBlank()) {
               this.owner(sm, p, this.plugin.text().resolve(p, it.skullOwner));
            }
         }

         st.setItemMeta(meta);
         this.components(p, it, st);
         return st;
      }
   }

   private ItemStack base(Player p, Menu.Item it) {
      String raw = this.plugin.text().resolve(p, it.material == null ? "" : it.material).trim();
      if (raw.startsWith("[")) {
         int e = raw.indexOf(']');
         String tag = e > 0 ? raw.substring(1, e).toLowerCase(Locale.ROOT) : "";
         String arg = e > 0 ? raw.substring(e + 1).trim() : "";
         ItemStack out = null;
         switch (tag) {
            case "head":
               out = new ItemStack(Material.PLAYER_HEAD);
               SkullMeta sm = (SkullMeta)out.getItemMeta();
               if (arg.length() > 16) {
                  sm.setPlayerProfile(textured(arg));
               } else if (!arg.isEmpty()) {
                  this.owner(sm, p, arg);
               }

               out.setItemMeta(sm);
               break;
            case "hdb":
            case "itemsadder":
            case "nexo":
               out = this.plugin.integrations().externalItem(tag, arg);
               if (out == null) {
                  this.warnOnce("Objeto externo no disponible: " + raw + " (objeto '" + it.key + "').");
               }
               break;
            case "mc":
               out = this.vanilla(arg, it.key);
         }

         return out == null ? new ItemStack(Material.BARRIER) : out;
      } else {
         Material m = Material.matchMaterial(raw);
         if (m == null || m.isAir() || !m.isItem()) {
            if (p != null) {
               this.warnOnce("Material desconocido '" + it.material + "' en el objeto '" + it.key + "'.");
            }

            m = Material.BARRIER;
         }

         return new ItemStack(m);
      }
   }

   /** "[mc] diamond_sword[enchantment_glint_override=true]": componentes vanilla en formato de comando. */
   @SuppressWarnings("deprecation")
   private ItemStack vanilla(String arg, String key) {
      int b = arg.indexOf('[');
      String id = b >= 0 ? arg.substring(0, b) : arg;
      Material m = Material.matchMaterial(id.trim());
      if (m != null && m.isItem()) {
         ItemStack st = new ItemStack(m);
         if (b >= 0) {
            try {
               st = Bukkit.getUnsafe().modifyItemStack(st, m.getKey().asString() + arg.substring(b));
            } catch (Exception var7) {
               this.warnOnce("Componentes no válidos en '" + key + "': " + var7.getMessage());
            }
         }

         return st;
      } else {
         this.warnOnce("Material [mc] desconocido en '" + key + "': " + id);
         return null;
      }
   }

   private static PlayerProfile textured(String base64) {
      PlayerProfile prof = Bukkit.createProfile(UUID.nameUUIDFromBytes(base64.getBytes(StandardCharsets.UTF_8)), null);
      prof.setProperty(new ProfileProperty("textures", base64));
      return prof;
   }

   private void owner(SkullMeta sm, Player viewer, String owner) {
      if (viewer != null && owner.equalsIgnoreCase(viewer.getName())) {
         sm.setPlayerProfile(viewer.getPlayerProfile());
      } else if (!owner.contains("%") && owner.matches("[A-Za-z0-9_]{1,16}")) {
         Player online = Bukkit.getPlayerExact(owner);
         sm.setPlayerProfile(online != null ? online.getPlayerProfile() : Bukkit.createProfile(owner));
      }
   }

   private void components(Player p, Menu.Item it, ItemStack st) {
      TooltipDisplay.Builder td = null;
      if (it.hideTooltip) {
         td = TooltipDisplay.tooltipDisplay().hideTooltip(true);
      } else if (it.hideAttributes) {
         td = TooltipDisplay.tooltipDisplay().hiddenComponents(HIDDEN_ATTRIBUTES);
      }

      if (td != null) {
         st.setData(DataComponentTypes.TOOLTIP_DISPLAY, td.build());
      }

      try {
         if (notBlank(it.customModelData)) {
            String v = this.plugin.text().resolve(p, it.customModelData).trim();

            CustomModelData cmd;
            try {
               cmd = CustomModelData.customModelData().addFloat(Float.parseFloat(v)).build();
            } catch (NumberFormatException var13) {
               cmd = CustomModelData.customModelData().addString(v).build();
            }

            st.setData(DataComponentTypes.CUSTOM_MODEL_DATA, cmd);
         }

         if (notBlank(it.itemModel)) {
            NamespacedKey k = NamespacedKey.fromString(this.plugin.text().resolve(p, it.itemModel).trim().toLowerCase(Locale.ROOT));
            if (k != null) {
               st.setData(DataComponentTypes.ITEM_MODEL, k);
            }
         }

         if (notBlank(it.tooltipStyle)) {
            NamespacedKey k = NamespacedKey.fromString(this.plugin.text().resolve(p, it.tooltipStyle).trim().toLowerCase(Locale.ROOT));
            if (k != null) {
               st.setData(DataComponentTypes.TOOLTIP_STYLE, k);
            }
         }

         if (notBlank(it.leatherColor)) {
            Color c = color(this.plugin.text().resolve(p, it.leatherColor));
            if (c != null) {
               st.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(c));
            }
         }

         if (notBlank(it.potion) || notBlank(it.potionColor)) {
            PotionContents.Builder pc = PotionContents.potionContents();
            if (notBlank(it.potion)) {
               try {
                  pc.potion(PotionType.valueOf(this.plugin.text().resolve(p, it.potion).trim().split("\\s+")[0].toUpperCase(Locale.ROOT)));
               } catch (IllegalArgumentException var12) {
                  this.warnOnce("Poción desconocida en '" + it.key + "': " + it.potion);
               }
            }

            Color c = notBlank(it.potionColor) ? color(this.plugin.text().resolve(p, it.potionColor)) : null;
            if (c != null) {
               pc.customColor(c);
            }

            st.setData(DataComponentTypes.POTION_CONTENTS, pc.build());
         }

         if (notBlank(it.armorTrim)) {
            String[] t = this.plugin.text().resolve(p, it.armorTrim).trim().toLowerCase(Locale.ROOT).split("\\s+");
            if (t.length == 2) {
               TrimMaterial tm = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL).get(key(t[0]));
               TrimPattern tp = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN).get(key(t[1]));
               if (tm != null && tp != null) {
                  st.setData(DataComponentTypes.TRIM, ItemArmorTrim.itemArmorTrim(new ArmorTrim(tm, tp)).build());
               } else {
                  this.warnOnce("armor-trim no válido en '" + it.key + "': " + it.armorTrim + " (formato: <material> <patrón>)");
               }
            }
         }

         if (!it.banner.isEmpty()) {
            List<Pattern> patterns = new ArrayList<>();

            for (String line : it.banner) {
               String[] d = this.plugin.text().resolve(p, line).split("[,\\s]+");
               if (d.length >= 2) {
                  PatternType pt = RegistryAccess.registryAccess().getRegistry(RegistryKey.BANNER_PATTERN).get(key(d[1].toLowerCase(Locale.ROOT)));

                  try {
                     if (pt != null) {
                        patterns.add(new Pattern(DyeColor.valueOf(d[0].toUpperCase(Locale.ROOT)), pt));
                     }
                  } catch (IllegalArgumentException var11) {
                  }
               }
            }

            if (!patterns.isEmpty()) {
               st.setData(DataComponentTypes.BANNER_PATTERNS, BannerPatternLayers.bannerPatternLayers().addAll(patterns).build());
            }
         }

         if (!it.enchantments.isEmpty()) {
            Map<Enchantment, Integer> map = new HashMap<>();
            Registry<Enchantment> reg = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);

            for (String line : it.enchantments) {
               String[] v = this.plugin.text().resolve(p, line).trim().toLowerCase(Locale.ROOT).split("\\s+");
               Enchantment en = reg.get(key(v[0]));
               if (en == null) {
                  this.warnOnce("Encantamiento desconocido en '" + it.key + "': " + line);
               } else {
                  int lvl = 1;

                  try {
                     lvl = v.length > 1 ? Integer.parseInt(v[1]) : 1;
                  } catch (NumberFormatException var10) {
                  }

                  map.put(en, Math.max(1, Math.min(255, lvl)));
               }
            }

            if (!map.isEmpty()) {
               st.setData(DataComponentTypes.ENCHANTMENTS, ItemEnchantments.itemEnchantments(map));
            }
         }

         if (it.damage == -1) {
            st.setData(DataComponentTypes.UNBREAKABLE);
         } else if (it.damage > 0 && st.getType().getMaxDurability() > 0) {
            st.setData(DataComponentTypes.DAMAGE, Math.min(it.damage, st.getType().getMaxDurability() - 1));
         }
      } catch (RuntimeException var14) {
         this.warnOnce("Error aplicando componentes al objeto '" + it.key + "': " + var14);
      }
   }

   private static NamespacedKey key(String s) {
      return s.contains(":") ? NamespacedKey.fromString(s) : NamespacedKey.minecraft(s);
   }

   private static boolean notBlank(String s) {
      return s != null && !s.isBlank();
   }

   /** "R,G,B" o "#RRGGBB". */
   private static Color color(String s) {
      String t = s.trim();

      try {
         if (t.startsWith("#") && t.length() == 7) {
            return Color.fromRGB(Integer.parseInt(t.substring(1), 16));
         } else {
            String[] rgb = t.split("\\s*,\\s*");
            return rgb.length == 3 ? Color.fromRGB(Integer.parseInt(rgb[0]), Integer.parseInt(rgb[1]), Integer.parseInt(rgb[2])) : null;
         }
      } catch (IllegalArgumentException var3) {
         return null;
      }
   }
}
