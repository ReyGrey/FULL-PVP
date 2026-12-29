package org.dsmenu.storage;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import org.dsmenu.DsMenuPlugin;
import org.dsmenu.menus.Menu;

/** Ficheros de menús con escritura atómica y copias de seguridad rotativas (de ArkMenu). */
public final class Storage {
   private final DsMenuPlugin plugin;
   private final File dir;
   private final File backups;

   public Storage(DsMenuPlugin plugin) {
      this.plugin = plugin;
      this.dir = new File(plugin.getDataFolder(), "menus");
      this.backups = new File(plugin.getDataFolder(), "backups");
      this.dir.mkdirs();
      this.backups.mkdirs();
   }

   public static boolean validId(String id) {
      return id != null && id.matches("[a-z0-9_-]{1,40}");
   }

   public static String sanitize(String s) {
      String r = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "-");
      return r.isEmpty() ? "menu" : (r.length() > 40 ? r.substring(0, 40) : r);
   }

   public File dir() {
      return this.dir;
   }

   public File file(String id) {
      return new File(this.dir, id + ".yml");
   }

   public File[] files() {
      File[] f = this.dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".yml"));
      return f == null ? new File[0] : f;
   }

   public void save(Menu m) throws IOException {
      File f = this.file(m.id);
      if (f.exists()) {
         this.backup(f, m.id);
      }

      Path tmp = Paths.get(f.getPath() + ".tmp");
      Files.writeString(tmp, m.toYaml().saveToString(), StandardCharsets.UTF_8);

      try {
         Files.move(tmp, f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException var5) {
         Files.move(tmp, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
      }
   }

   public void delete(String id) throws IOException {
      File f = this.file(id);
      if (f.exists()) {
         this.backup(f, id);
         Files.delete(f.toPath());
      }
   }

   private void backup(File f, String id) throws IOException {
      String ts = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date());
      Files.copy(f.toPath(), new File(this.backups, id + "__" + ts + ".yml").toPath(), StandardCopyOption.REPLACE_EXISTING);
      File[] mine = this.backups.listFiles((d, n) -> n.startsWith(id + "__"));
      int max = this.plugin.getConfig().getInt("max-backups", 20);
      if (mine != null && mine.length > max) {
         Arrays.sort(mine, Comparator.comparing(File::getName));

         for (int i = 0; i < mine.length - max; i++) {
            mine[i].delete();
         }
      }
   }

   public void copyToBackup(File source, String subfolder) throws IOException {
      File d = new File(this.backups, subfolder);
      d.mkdirs();
      Files.copy(source.toPath(), new File(d, source.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
   }
}
