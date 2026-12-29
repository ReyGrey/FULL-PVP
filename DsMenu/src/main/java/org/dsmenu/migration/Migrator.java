package org.dsmenu.migration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.dsmenu.DsMenuPlugin;
import org.dsmenu.menus.Menu;
import org.dsmenu.storage.Storage;

/** Migración en dos pasos (vista previa + informe, luego confirmar), de ArkMenu, con más formatos. */
public final class Migrator {
   private final DsMenuPlugin plugin;
   private final Map<String, Migrator.Pending> pending = new ConcurrentHashMap<>();

   public Migrator(DsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   private static Importer importer(String source) {
      return switch (source) {
         case "deluxemenus", "deluxe", "dm" -> new DeluxeImporter();
         case "commandpanels", "cp" -> new CommandPanelsImporter();
         default -> null;
      };
   }

   public void analyze(CommandSender sender, String source, String pathArg) {
      Importer imp = importer(source);
      if (imp == null) {
         this.plugin.msg(sender, "<red>Formato desconocido: <white>" + source + "<red>. Usa <white>deluxemenus</white> o <white>commandpanels</white>.");
         return;
      }

      File plugins = this.plugin.getDataFolder().getAbsoluteFile().getParentFile();
      File server = plugins.getParentFile();
      File base = new File(pathArg == null ? imp.defaultPath() : pathArg);
      if (!base.isAbsolute()) {
         base = new File(plugins, base.getPath());
      }

      Path norm = base.getAbsoluteFile().toPath().normalize();
      if (!norm.startsWith(server.toPath().normalize())) {
         this.plugin.msg(sender, "<red>La ruta debe estar dentro de la carpeta del servidor.");
         return;
      }

      List<File> files = new ArrayList<>();
      if (Files.isDirectory(norm)) {
         try (Stream<Path> walk = Files.walk(norm, 6)) {
            walk.filter(Files::isRegularFile).filter(x -> x.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.ya?ml$")).forEach(x -> files.add(x.toFile()));
         } catch (IOException var17) {
            this.plugin.msg(sender, "<red>No se pudo leer la carpeta: " + var17.getMessage());
            return;
         }
      } else if (Files.isRegularFile(norm)) {
         files.add(norm.toFile());
      }

      if (files.isEmpty()) {
         this.plugin.msg(sender, "<red>No se encontraron archivos YAML en <white>" + norm);
         return;
      }

      files.sort(Comparator.comparing(File::getName));
      List<Importer.Result> results = new ArrayList<>();
      StringBuilder report = new StringBuilder("Informe de migración " + imp.name() + " -> DsMenu\n\n");

      for (File f : files) {
         try {
            Importer.Result res = imp.convert(f.getName(), YamlConfiguration.loadConfiguration(f));
            Importer.Report r = res.report();
            report.append("== ").append(f.getName()).append(" -> ").append(res.menu() == null ? "(omitido)" : res.menu().id).append('\n');
            r.converted.forEach(x -> report.append("  [OK] ").append(x).append('\n'));
            r.warnings.forEach(x -> report.append("  [AVISO] ").append(x).append('\n'));
            r.unsupported.forEach(x -> report.append("  [NO COMPATIBLE] ").append(x).append('\n'));
            report.append('\n');
            if (res.menu() == null) {
               this.plugin.msg(sender, "<white>" + f.getName() + "<gray>: <dark_gray>omitido (" + (r.unsupported.isEmpty() ? "-" : r.unsupported.get(0)) + ")");
            } else {
               results.add(res);
               this.plugin
                  .msg(
                     sender,
                     "<white>"
                        + f.getName()
                        + "<gray>: <green>"
                        + res.menu().items.size()
                        + " objetos<gray>, <yellow>"
                        + r.warnings.size()
                        + " avisos<gray>, <red>"
                        + r.unsupported.size()
                        + " no compatibles"
                  );
            }
         } catch (Exception var16) {
            report.append("== ").append(f.getName()).append(": ERROR ").append(var16).append("\n\n");
            this.plugin.msg(sender, "<red>" + f.getName() + ": error al analizar (" + var16.getClass().getSimpleName() + ")");
         }
      }

      try {
         File dir = new File(this.plugin.getDataFolder(), "migration-reports");
         dir.mkdirs();
         File out = new File(dir, source + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".txt");
         Files.writeString(out.toPath(), report.toString(), StandardCharsets.UTF_8);
         this.plugin.msg(sender, "<gray>Informe completo: <white>" + out.getPath());
      } catch (IOException var15) {
         this.plugin.msg(sender, "<red>No se pudo escribir el informe.");
      }

      this.pending.put(sender.getName(), new Migrator.Pending(results, files));
      this.plugin
         .msg(sender, "<gray>Esto es una vista previa: nada se ha importado. Usa <white>/dsmenu migrate confirm</white> o <white>/dsmenu migrate cancel</white>.");
   }

   public void confirm(CommandSender sender) {
      Migrator.Pending p = this.pending.remove(sender.getName());
      if (p == null) {
         this.plugin.msg(sender, "<red>No hay una migración pendiente.");
         return;
      }

      String ts = "migration-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());

      for (File f : p.sources()) {
         try {
            this.plugin.storage().copyToBackup(f, ts);
         } catch (IOException var12) {
            this.plugin.getLogger().warning("Respaldo de " + f + ": " + var12);
         }
      }

      int ok = 0;

      for (Importer.Result res : p.results()) {
         Menu m = res.menu();
         if (!Storage.validId(m.id)) {
            m.id = Storage.sanitize(m.id);
         }

         String base = m.id;
         String nid = base;

         for (int n = 1; this.plugin.menus().exists(nid); n++) {
            nid = base + "-importado" + (n > 1 ? "-" + n : "");
         }

         m.id = nid;

         try {
            this.plugin.menus().save(m);
            ok++;
            this.plugin.msg(sender, "<green>Importado: <white>" + m.id);
         } catch (IOException var11) {
            this.plugin.msg(sender, "<red>Error guardando " + m.id + ": " + var11.getMessage());
         }
      }

      this.plugin
         .msg(sender, "<gray>" + ok + " menú(s) importado(s). Originales intactos; respaldo en <white>backups/" + ts + "</white>. Revisa los avisos del informe.");
   }

   public void cancel(CommandSender sender) {
      this.plugin.msg(sender, this.pending.remove(sender.getName()) != null ? "<gray>Migración descartada." : "<gray>No había migración pendiente.");
   }

   private record Pending(List<Importer.Result> results, List<File> sources) {
   }
}
