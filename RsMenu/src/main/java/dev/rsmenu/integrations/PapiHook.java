package dev.rsmenu.integrations;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import dev.rsmenu.RsMenuPlugin;

/** Solo se carga si PlaceholderAPI está activo (evita NoClassDefFoundError). */
final class PapiHook {
   private final Expansion expansion;

   PapiHook(RsMenuPlugin plugin) {
      this.expansion = new Expansion(plugin);
      this.expansion.register();
   }

   String apply(Player p, String s) {
      return PlaceholderAPI.setPlaceholders(p, s);
   }

   void unregister() {
      this.expansion.unregister();
   }

   private static final class Expansion extends PlaceholderExpansion {
      private final RsMenuPlugin plugin;

      Expansion(RsMenuPlugin plugin) {
         this.plugin = plugin;
      }

      @Override
      public String getIdentifier() {
         return "rsmenu";
      }

      @Override
      public String getAuthor() {
         return "RsMenu";
      }

      @Override
      public String getVersion() {
         return this.plugin.getPluginMeta().getVersion();
      }

      @Override
      public boolean persist() {
         return true;
      }

      @Override
      public String onRequest(OfflinePlayer player, String params) {
         Player online = player == null ? null : player.getPlayer();
         if (params.startsWith("data_") && online == null && player != null && !params.contains(",")) {
            String v = this.plugin.data().get(player.getUniqueId(), params.substring(5));
            return v == null ? "" : v;
         } else {
            return this.plugin.text().own(online, params);
         }
      }
   }
}
