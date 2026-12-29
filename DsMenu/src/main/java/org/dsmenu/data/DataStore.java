package org.dsmenu.data;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.dsmenu.DsMenuPlugin;

/**
 * Datos persistentes por jugador (idea del sistema "data" de CommandPanels).
 * Se guardan por UUID en data.yml; en memoria con mapas concurrentes y guardado asíncrono.
 */
public final class DataStore {
   private final DsMenuPlugin plugin;
   private final File file;
   private final Map<UUID, Map<String, String>> values = new ConcurrentHashMap<>();
   private final Map<UUID, String> names = new ConcurrentHashMap<>();
   private final AtomicBoolean dirty = new AtomicBoolean();

   public DataStore(DsMenuPlugin plugin) {
      this.plugin = plugin;
      this.file = new File(plugin.getDataFolder(), "data.yml");
   }

   public void load() {
      this.values.clear();
      this.names.clear();
      YamlConfiguration y = YamlConfiguration.loadConfiguration(this.file);
      ConfigurationSection players = y.getConfigurationSection("players");
      if (players != null) {
         for (String k : players.getKeys(false)) {
            UUID id;
            try {
               id = UUID.fromString(k);
            } catch (IllegalArgumentException var10) {
               continue;
            }

            String name = players.getString(k + ".name");
            if (name != null) {
               this.names.put(id, name);
            }

            ConfigurationSection d = players.getConfigurationSection(k + ".data");
            if (d != null) {
               Map<String, String> m = new ConcurrentHashMap<>();

               for (String key : d.getKeys(false)) {
                  String v = d.getString(key);
                  if (v != null) {
                     m.put(key, v);
                  }
               }

               this.values.put(id, m);
            }
         }
      }
   }

   private static String key(String k) {
      return k.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
   }

   public UUID resolve(String name) {
      Player online = Bukkit.getPlayerExact(name);
      if (online != null) {
         return online.getUniqueId();
      } else {
         for (Map.Entry<UUID, String> e : this.names.entrySet()) {
            if (e.getValue().equalsIgnoreCase(name)) {
               return e.getKey();
            }
         }

         OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(name);
         return op == null ? null : op.getUniqueId();
      }
   }

   public void remember(Player p) {
      String prev = this.names.put(p.getUniqueId(), p.getName());
      if (!p.getName().equals(prev)) {
         this.dirty.set(true);
      }
   }

   public String get(UUID id, String k) {
      Map<String, String> m = this.values.get(id);
      return m == null ? null : m.get(key(k));
   }

   public String get(String player, String k) {
      UUID id = this.resolve(player);
      return id == null ? null : this.get(id, k);
   }

   public Set<String> keys(UUID id) {
      Map<String, String> m = this.values.get(id);
      return m == null ? Set.of() : Set.copyOf(m.keySet());
   }

   /** @param overwrite si es false, solo se escribe cuando la clave no existe (igual que CommandPanels). */
   public void set(UUID id, String k, String v, boolean overwrite) {
      Map<String, String> m = this.values.computeIfAbsent(id, x -> new ConcurrentHashMap<>());
      if (overwrite) {
         m.put(key(k), v);
      } else {
         m.putIfAbsent(key(k), v);
      }

      this.dirty.set(true);
   }

   public void del(UUID id, String k) {
      Map<String, String> m = this.values.get(id);
      if (m != null && m.remove(key(k)) != null) {
         this.dirty.set(true);
      }
   }

   public void clear(UUID id) {
      if (this.values.remove(id) != null) {
         this.dirty.set(true);
      }
   }

   /** Operación matemática: "+5", "-2", "*1.5", "/3" o "=10". Valor ausente = 0. */
   public boolean math(UUID id, String k, String expr) {
      String e = expr.replace(" ", "");
      if (e.length() < 2) {
         return false;
      } else {
         BigDecimal n;
         try {
            n = new BigDecimal(e.substring(1));
         } catch (NumberFormatException var10) {
            return false;
         }

         BigDecimal cur;
         try {
            String c = this.get(id, k);
            cur = c == null ? BigDecimal.ZERO : new BigDecimal(c.trim());
         } catch (NumberFormatException var9) {
            cur = BigDecimal.ZERO;
         }

         BigDecimal out;
         switch (e.charAt(0)) {
            case '*':
               out = cur.multiply(n);
               break;
            case '+':
               out = cur.add(n);
               break;
            case '-':
               out = cur.subtract(n);
               break;
            case '/':
               if (n.signum() == 0) {
                  return false;
               }

               out = cur.divide(n, MathContext.DECIMAL64);
               break;
            case '=':
               out = n;
               break;
            default:
               return false;
         }

         out = out.stripTrailingZeros();
         this.set(id, k, out.scale() <= 0 ? out.toBigInteger().toString() : out.toPlainString(), true);
         return true;
      }
   }

   public void saveAsync() {
      if (this.dirty.getAndSet(false)) {
         String snapshot = this.snapshot();
         org.dsmenu.util.Tasks.async(() -> this.write(snapshot));
      }
   }

   public void saveSync() {
      this.dirty.set(false);
      this.write(this.snapshot());
   }

   private String snapshot() {
      YamlConfiguration y = new YamlConfiguration();
      this.names.forEach((id, n) -> y.set("players." + id + ".name", n));
      this.values.forEach((id, m) -> m.forEach((k, v) -> y.set("players." + id + ".data." + k, v)));
      return y.saveToString();
   }

   private synchronized void write(String content) {
      try {
         this.plugin.getDataFolder().mkdirs();
         Path tmp = new File(this.file.getPath() + ".tmp").toPath();
         Files.writeString(tmp, content, StandardCharsets.UTF_8);

         try {
            Files.move(tmp, this.file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (AtomicMoveNotSupportedException var4) {
            Files.move(tmp, this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException var5) {
         this.plugin.getLogger().warning("No se pudo guardar data.yml: " + var5.getMessage());
      }
   }
}
