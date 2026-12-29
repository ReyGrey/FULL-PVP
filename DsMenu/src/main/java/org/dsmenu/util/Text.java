package org.dsmenu.util;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.dsmenu.DsMenuPlugin;

/**
 * Texto: placeholders integrados, placeholders propios de DsMenu, PlaceholderAPI,
 * MiniMessage y códigos de color clásicos (&amp;a, &amp;#RRGGBB).
 */
public final class Text {
   private static final MiniMessage MM = MiniMessage.miniMessage();
   private static final MiniMessage STRICT = MiniMessage.builder().strict(true).build();
   private static final Pattern OWN = Pattern.compile("%dsmenu_([a-z]+)_([^%]+)%");
   private final DsMenuPlugin plugin;

   public Text(DsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   public static String escape(String s) {
      return MM.escapeTags(s == null ? "" : s);
   }

   /** Sustituye placeholders (integrados, DsMenu y PlaceholderAPI). No toca el formato. */
   public String resolve(Player p, String s) {
      if (s == null) {
         return "";
      } else if (p == null || s.indexOf('%') < 0) {
         return s;
      } else {
         s = s.replace("%player%", p.getName())
            .replace("%player_name%", p.getName())
            .replace("%ping%", String.valueOf(p.getPing()))
            .replace("%player_ping%", String.valueOf(p.getPing()))
            .replace("%world%", p.getWorld().getName())
            .replace("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
            .replace("%max_players%", String.valueOf(Bukkit.getMaxPlayers()));
         if (s.contains("%dsmenu_")) {
            Matcher m = OWN.matcher(s);
            StringBuilder sb = new StringBuilder();

            while (m.find()) {
               String v = this.own(p, m.group(1) + "_" + m.group(2));
               m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? m.group() : v));
            }

            m.appendTail(sb);
            s = sb.toString();
         }

         return s.indexOf('%') >= 0 ? this.plugin.integrations().papi(p, s) : s;
      }
   }

   /**
    * Placeholders propios: data_&lt;clave&gt;[,jugador], session_&lt;clave&gt;, random_&lt;min&gt;,&lt;max&gt;.
    * Los usa también la expansión de PlaceholderAPI (%dsmenu_...%).
    */
   public String own(Player p, String params) {
      if (params.startsWith("data_")) {
         String rest = params.substring(5);
         int comma = rest.lastIndexOf(',');
         if (comma > 0) {
            String v = this.plugin.data().get(rest.substring(comma + 1), rest.substring(0, comma));
            return v == null ? "" : v;
         } else {
            String v = p == null ? null : this.plugin.data().get(p.getUniqueId(), rest);
            return v == null ? "" : v;
         }
      } else if (params.startsWith("session_")) {
         if (p == null) {
            return "";
         } else {
            NamespacedKey k = sessionKey(this.plugin, params.substring(8));
            String v = k == null ? null : p.getPersistentDataContainer().get(k, PersistentDataType.STRING);
            return v == null ? "" : v;
         }
      } else if (params.startsWith("random_")) {
         String[] a = params.substring(7).split(",");
         if (a.length != 2) {
            return "0";
         } else {
            try {
               int min = (int)Double.parseDouble(a[0].trim());
               int max = (int)Double.parseDouble(a[1].trim());
               return String.valueOf(min >= max ? min : ThreadLocalRandom.current().nextInt(min, max + 1));
            } catch (NumberFormatException var7) {
               return "0";
            }
         }
      } else {
         return null;
      }
   }

   public static NamespacedKey sessionKey(DsMenuPlugin plugin, String key) {
      String k = key.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
      return k.isEmpty() ? null : new NamespacedKey(plugin, "s_" + k);
   }

   /** Resuelve placeholders y convierte a componente (MiniMessage + códigos clásicos). */
   public Component parse(Player p, String s) {
      String r = Legacy.toMiniMessage(this.resolve(p, s));

      Component c;
      try {
         c = MM.deserialize(r);
      } catch (Exception var6) {
         c = Component.text(r);
      }

      return c.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
   }

   /** Texto plano sin formato (para comparaciones). */
   public String plain(Player p, String s) {
      return PlainTextComponentSerializer.plainText().serialize(this.parse(p, s));
   }

   /** Texto con códigos § (para formularios de Bedrock). */
   public String legacy(Player p, String s) {
      return LegacyComponentSerializer.legacySection().serialize(this.parse(p, s));
   }

   /** Devuelve null si el MiniMessage es válido, o el error. */
   public String validate(String s) {
      try {
         STRICT.deserialize(Legacy.toMiniMessage(s));
         return null;
      } catch (Exception var5) {
         String m = String.valueOf(var5.getMessage());
         int nl = m.indexOf(10);
         return nl > 0 ? m.substring(0, nl) : m;
      }
   }
}
