package dev.rsmenu.util;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte códigos de color clásicos (&amp;a, §a, &amp;#RRGGBB, &amp;x&amp;R&amp;R...) a etiquetas MiniMessage.
 * Basado en el TextFormatter de CommandPanels y el conversor de ArkMenu.
 */
public final class Legacy {
   private static final Pattern MOJANG_HEX = Pattern.compile("(?i)[&§]x[&§]([0-9a-f])[&§]([0-9a-f])[&§]([0-9a-f])[&§]([0-9a-f])[&§]([0-9a-f])[&§]([0-9a-f])");
   private static final Pattern HASH_HEX = Pattern.compile("(?i)[&§]#([0-9a-f]{6})");
   private static final Pattern SIMPLE = Pattern.compile("(?i)[&§]([0-9a-fk-or])");
   private static final Map<Character, String> COLORS = Map.ofEntries(
      Map.entry('0', "black"),
      Map.entry('1', "dark_blue"),
      Map.entry('2', "dark_green"),
      Map.entry('3', "dark_aqua"),
      Map.entry('4', "dark_red"),
      Map.entry('5', "dark_purple"),
      Map.entry('6', "gold"),
      Map.entry('7', "gray"),
      Map.entry('8', "dark_gray"),
      Map.entry('9', "blue"),
      Map.entry('a', "green"),
      Map.entry('b', "aqua"),
      Map.entry('c', "red"),
      Map.entry('d', "light_purple"),
      Map.entry('e', "yellow"),
      Map.entry('f', "white"),
      Map.entry('k', "obfuscated"),
      Map.entry('l', "bold"),
      Map.entry('m', "strikethrough"),
      Map.entry('n', "underlined"),
      Map.entry('o', "italic"),
      Map.entry('r', "reset")
   );

   private Legacy() {
   }

   public static boolean hasCodes(String s) {
      return s != null && (s.indexOf('&') >= 0 || s.indexOf('§') >= 0);
   }

   public static String toMiniMessage(String s) {
      if (!hasCodes(s)) {
         return s;
      }

      String out = replace(MOJANG_HEX, s, m -> "<#" + (m.group(1) + m.group(2) + m.group(3) + m.group(4) + m.group(5) + m.group(6)).toLowerCase() + ">");
      out = replace(HASH_HEX, out, m -> "<#" + m.group(1).toLowerCase() + ">");
      return replace(SIMPLE, out, m -> "<" + COLORS.getOrDefault(Character.toLowerCase(m.group(1).charAt(0)), "reset") + ">");
   }

   private static String replace(Pattern p, String in, java.util.function.Function<Matcher, String> f) {
      Matcher m = p.matcher(in);
      StringBuilder sb = new StringBuilder();

      while (m.find()) {
         m.appendReplacement(sb, Matcher.quoteReplacement(f.apply(m)));
      }

      m.appendTail(sb);
      return sb.toString();
   }
}
