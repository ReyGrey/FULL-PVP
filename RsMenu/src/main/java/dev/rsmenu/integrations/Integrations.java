package dev.rsmenu.integrations;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.IntConsumer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import dev.rsmenu.RsMenuPlugin;

/**
 * Integraciones opcionales: PlaceholderAPI, Vault, Floodgate (Bedrock), HeadDatabase, ItemsAdder y Nexo.
 * Todas son "softdepend": si el plugin no está, la función correspondiente se desactiva sin errores.
 */
public final class Integrations {
   private final RsMenuPlugin plugin;
   private PapiHook papi;
   private FloodgateHook floodgate;
   private Class<?> ecoClass;
   private boolean vaultWarned;

   public Integrations(RsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   public void init() {
      this.shutdown();
      if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
         try {
            this.papi = new PapiHook(this.plugin);
            this.plugin.getLogger().info("PlaceholderAPI detectado (expansión %rsmenu_...% registrada).");
         } catch (Throwable var3) {
            this.plugin.getLogger().warning("PlaceholderAPI presente pero no utilizable: " + var3);
         }
      } else {
         this.plugin.getLogger().info("PlaceholderAPI no instalado: solo placeholders integrados.");
      }

      if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
         try {
            this.floodgate = new FloodgateHook();
            this.plugin.getLogger().info("Floodgate detectado: formularios de Bedrock activados.");
         } catch (Throwable var2) {
            this.plugin.getLogger().warning("Floodgate presente pero no utilizable: " + var2);
         }
      }

      this.plugin
         .getLogger()
         .info(
            Bukkit.getPluginManager().isPluginEnabled("Vault")
               ? "Vault detectado (la economía se resuelve al usarla)."
               : "Vault no instalado: requisitos/acciones de dinero desactivados."
         );
   }

   public void shutdown() {
      if (this.papi != null) {
         try {
            this.papi.unregister();
         } catch (Throwable var2) {
         }

         this.papi = null;
      }

      this.floodgate = null;
   }

   public String papi(Player p, String s) {
      if (this.papi == null) {
         return s;
      } else {
         try {
            return this.papi.apply(p, s);
         } catch (Throwable var4) {
            return s;
         }
      }
   }

   public boolean isBedrock(Player p) {
      try {
         return this.floodgate != null && this.floodgate.isBedrock(p);
      } catch (Throwable var3) {
         return false;
      }
   }

   public boolean sendBedrockForm(Player p, String title, String content, List<String> buttons, IntConsumer onClick, Runnable onClose) {
      try {
         return this.floodgate != null && this.floodgate.sendSimple(p, title, content, buttons, onClick, onClose);
      } catch (Throwable var8) {
         this.plugin.getLogger().warning("No se pudo enviar el formulario de Bedrock: " + var8);
         return false;
      }
   }

   private Object economy() {
      try {
         if (this.ecoClass == null) {
            this.ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
         }

         RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(this.ecoClass);
         return rsp == null ? null : rsp.getProvider();
      } catch (Throwable var2) {
         if (!this.vaultWarned) {
            this.vaultWarned = true;
            this.plugin.getLogger().warning("Economía (Vault) no disponible.");
         }

         return null;
      }
   }

   public boolean hasMoney(Player p, double amount) {
      Object eco = this.economy();
      if (eco == null) {
         return false;
      } else {
         try {
            return (Boolean)this.ecoClass.getMethod("has", OfflinePlayer.class, double.class).invoke(eco, p, amount);
         } catch (Throwable var6) {
            return false;
         }
      }
   }

   public boolean withdraw(Player p, double amount) {
      return this.transaction(p, amount, "withdrawPlayer");
   }

   public boolean deposit(Player p, double amount) {
      return this.transaction(p, amount, "depositPlayer");
   }

   private boolean transaction(Player p, double amount, String method) {
      Object eco = this.economy();
      if (eco != null && !(amount <= 0.0)) {
         try {
            Object r = this.ecoClass.getMethod(method, OfflinePlayer.class, double.class).invoke(eco, p, amount);
            return (Boolean)r.getClass().getMethod("transactionSuccess").invoke(r);
         } catch (Throwable var7) {
            return false;
         }
      } else {
         return false;
      }
   }

   /**
    * Objetos de plugins externos por reflexión (sin dependencias de compilación).
    * @param source hdb | itemsadder | nexo
    */
   public ItemStack externalItem(String source, String id) {
      try {
         switch (source) {
            case "hdb":
               if (Bukkit.getPluginManager().isPluginEnabled("HeadDatabase")) {
                  Object api = Class.forName("me.arcaniax.hdb.api.HeadDatabaseAPI").getConstructor().newInstance();
                  return (ItemStack)api.getClass().getMethod("getItemHead", String.class).invoke(api, id);
               }
               break;
            case "itemsadder":
               if (Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")) {
                  Object cs = Class.forName("dev.lone.itemsadder.api.CustomStack").getMethod("getInstance", String.class).invoke(null, id);
                  if (cs != null) {
                     return ((ItemStack)cs.getClass().getMethod("getItemStack").invoke(cs)).clone();
                  }
               }
               break;
            case "nexo":
               if (Bukkit.getPluginManager().isPluginEnabled("Nexo")) {
                  Object b = Class.forName("com.nexomc.nexo.api.NexoItems").getMethod("itemFromId", String.class).invoke(null, id);
                  if (b != null) {
                     Method build = b.getClass().getMethod("build");
                     return (ItemStack)build.invoke(b);
                  }
               }
         }
      } catch (Throwable var6) {
         this.plugin.getLogger().warning("No se pudo crear el objeto [" + source + "] " + id + ": " + var6);
      }

      return null;
   }
}
