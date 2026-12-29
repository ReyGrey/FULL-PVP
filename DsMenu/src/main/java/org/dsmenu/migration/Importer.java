package org.dsmenu.migration;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.dsmenu.menus.Menu;

/** Conversor de un formato de menús externo a DsMenu. */
public interface Importer {
   /** Carpeta por defecto dentro de plugins/. */
   String defaultPath();

   String name();

   /** @return null si el archivo no es un menú de este formato (se ignora). */
   Importer.Result convert(String fileName, YamlConfiguration y);

   final class Report {
      public final List<String> converted = new ArrayList<>();
      public final List<String> warnings = new ArrayList<>();
      public final List<String> unsupported = new ArrayList<>();
   }

   record Result(Menu menu, Importer.Report report) {
   }
}
