package dev.rsmenu.util;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Diseño de RsMenu, sacado de modalidades.yml (repo ReyGrey/Tareas):
 * <pre>
 * título   &lt;dark_gray&gt;  &lt;st&gt;  &lt;/st&gt;ʚ Texto &lt;dark_gray&gt;ɞ&lt;st&gt;  &lt;/st&gt;
 * botón    &lt;gradient:#FFBB32:#FFD85A:#FFBB32&gt; Texto &lt;/gradient&gt;
 * línea    &lt;#FFD85A&gt; &lt;st&gt;  &lt;/st&gt;ʚ &lt;white&gt;Etiqueta &lt;#FFD85A&gt;valor
 * cabecera &lt;dark_gray&gt;  @ Drakion Network
 * mensajes &lt;#7EFF62&gt;&lt;b&gt;[!]&lt;/b&gt;&lt;#9EFF9D&gt; ... · &lt;dark_gray&gt;[&lt;#29C9E9&gt;Drakion&lt;dark_gray&gt;] &lt;white&gt;...
 * </pre>
 * Todos los colores, la marca y los símbolos se pueden cambiar en config.yml (sección design).
 */
public final class Style {
   public String brand = "Drakion Network";
   public String tag = "RsMenu";
   public String open = "ʚ";
   public String close = "ɞ";
   public String info = "ℹ";
   /** Dorado: botones normales y relleno. */
   public String gold1 = "#FFBB32";
   public String gold2 = "#FFD85A";
   /** Azul: navegación (volver, páginas) e información. */
   public String blue1 = "#68AFFF";
   public String blue2 = "#99C9FF";
   public String blue3 = "#7294DE";
   /** Rojo: cerrar, borrar, errores. */
   public String red1 = "#FF6262";
   public String red2 = "#FF9D9D";
   /** Verde: guardar, crear, éxito. */
   public String green1 = "#7EFF62";
   public String green2 = "#9EFF9D";
   /** Cian: etiqueta de los mensajes informativos. */
   public String cyan = "#29C9E9";
   public String decorMaterial = "YELLOW_STAINED_GLASS_PANE";
   public String clickSound = "block.lever.click";
   public String openSound = "block.bamboo_wood_trapdoor.close";
   public String successSound = "entity.player.levelup";

   public void load(FileConfiguration c) {
      ConfigurationSection d = c.getConfigurationSection("design");
      if (d != null) {
         this.brand = d.getString("brand", this.brand);
         this.tag = d.getString("tag", this.tag);
         this.open = d.getString("symbols.open", this.open);
         this.close = d.getString("symbols.close", this.close);
         this.info = d.getString("symbols.info", this.info);
         this.gold1 = d.getString("colors.primary", this.gold1);
         this.gold2 = d.getString("colors.primary-light", this.gold2);
         this.blue1 = d.getString("colors.navigation", this.blue1);
         this.blue2 = d.getString("colors.navigation-light", this.blue2);
         this.blue3 = d.getString("colors.navigation-dark", this.blue3);
         this.red1 = d.getString("colors.danger", this.red1);
         this.red2 = d.getString("colors.danger-light", this.red2);
         this.green1 = d.getString("colors.success", this.green1);
         this.green2 = d.getString("colors.success-light", this.green2);
         this.cyan = d.getString("colors.tag", this.cyan);
         this.decorMaterial = d.getString("decor-material", this.decorMaterial);
         this.clickSound = d.getString("sounds.click", this.clickSound);
         this.openSound = d.getString("sounds.open", this.openSound);
         this.successSound = d.getString("sounds.success", this.successSound);
      }
   }

   private static String grad(String a, String b, String text) {
      return "<gradient:" + a + ":" + b + ":" + a + "> " + text + " </gradient>";
   }

   private String strike(String color) {
      return "<" + color + "> <st>  </st>" + this.open + " ";
   }

   // ---------- Títulos y nombres ----------

   /** Título de inventario: "  ──ʚ Texto ɞ──". */
   public String title(String text) {
      return "<dark_gray>  <st>  </st>" + this.open + " " + text + " <dark_gray>" + this.close + "<st>  </st> ";
   }

   public String button(String text) {
      return grad(this.gold1, this.gold2, text);
   }

   public String nav(String text) {
      return grad(this.blue1, this.blue2, text);
   }

   public String danger(String text) {
      return grad(this.red1, this.red2, text);
   }

   public String success(String text) {
      return grad(this.green1, this.green2, text);
   }

   /** Botón de cerrar: "──ʚ Cerrar Inventario ɞ──" en rojo. */
   public String closeName(String text) {
      return this.strike(this.red1) + text + " " + this.close + "<st>  </st> ";
   }

   public String decorName() {
      return this.button("@ " + this.brand);
   }

   // ---------- Lore ----------

   public String brandLine() {
      return "<dark_gray>  @ " + this.brand + " ";
   }

   /** "──ʚ Etiqueta valor" con el color de acento indicado. */
   public String line(String accent, String label, String value) {
      return this.strike(accent) + "<white>" + label + (value == null ? "" : " <" + accent + ">" + value) + " ";
   }

   public String line(String label, String value) {
      return this.line(this.gold2, label, value);
   }

   /** Indicación de uso ("Click para ir") en azul. */
   public String hint(String text) {
      return this.strike(this.blue3) + "<white>" + text + " ";
   }

   public String text(String text) {
      return "<white>  " + text + " ";
   }

   public String header(String text) {
      return grad(this.gold1, this.gold2, this.info + " " + text);
   }

   /** Lore completo con la cabecera de marca y líneas en blanco, como en modalidades.yml. */
   public List<String> framed(List<String> body) {
      List<String> out = new ArrayList<>();
      out.add(this.brandLine());
      out.add("");
      out.addAll(body);
      out.add("");
      return out;
   }

   // ---------- Mensajes ----------

   public String ok(String text) {
      return "<" + this.green1 + "><b>[!]</b><" + this.green2 + "> " + text;
   }

   public String error(String text) {
      return "<" + this.red1 + "><b>[!]</b><" + this.red2 + "> " + text;
   }

   public String warn(String text) {
      return "<" + this.gold1 + "><b>[!]</b><" + this.gold2 + "> " + text;
   }

   public String infoMsg(String text) {
      return "<dark_gray>[<" + this.cyan + ">" + this.tag + "<dark_gray>] <white>" + text;
   }

   /** Viñeta para listas dentro de mensajes (errores de guardado, ayuda...). */
   public String bullet(String accent, String text) {
      return this.strike(accent) + "<white>" + text;
   }

   /**
    * Da formato a los mensajes internos del plugin según su color inicial:
    * &lt;red&gt; = error, &lt;green&gt; = éxito, &lt;yellow&gt; = aviso; el resto, mensaje informativo.
    * Los colores interiores se traducen a la paleta del diseño.
    */
   public String message(String mm) {
      if (mm.startsWith("<red>")) {
         return this.error(mm.substring(5).replace("<red>", "<" + this.red2 + ">").replace("<gray>", "<" + this.red2 + ">"));
      } else if (mm.startsWith("<green>")) {
         return this.ok(mm.substring(7).replace("<green>", "<" + this.green2 + ">").replace("<gray>", "<" + this.green2 + ">"));
      } else if (mm.startsWith("<yellow>")) {
         return this.warn(mm.substring(8).replace("<yellow>", "<" + this.gold2 + ">").replace("<gray>", "<" + this.gold2 + ">"));
      } else {
         String body = mm.startsWith("<gray>") ? mm.substring(6) : mm;
         body = body.replace("<white>", "<" + this.cyan + ">")
            .replace("</white>", "<white>")
            .replace("<gray>", "<white>")
            .replace("<aqua>", "<" + this.cyan + ">")
            .replace("<green>", "<" + this.green2 + ">")
            .replace("<red>", "<" + this.red2 + ">");
         return this.infoMsg(body);
      }
   }
}
