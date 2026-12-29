package org.dsmenu.conditions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Condiciones lógicas al estilo CommandPanels:
 * <pre>%player_name% $HASPERM vip.kit $AND ( %player_level% $ATLEAST 10 $OR $NOT %world% $EQUALS lobby )</pre>
 * Operadores: $EQUALS $NOTEQUALS $ATLEAST $ATMOST $GREATER $LESS $CONTAINS $HASPERM ·
 * Lógicos: $AND $OR $NOT y paréntesis.
 */
public final class Expression {
   private static final Pattern NUM = Pattern.compile("-?\\d+(\\.\\d+)?");
   private static final List<String> OPS = List.of("$EQUALS", "$NOTEQUALS", "$ATLEAST", "$ATMOST", "$GREATER", "$LESS", "$CONTAINS", "$HASPERM");
   private final List<String> tokens;
   private int index;

   private Expression(String input) {
      this.tokens = new ArrayList<>();

      for (String part : input.replace("(", " ( ").replace(")", " ) ").trim().split("\\s+")) {
         if (!part.isEmpty()) {
            this.tokens.add(part);
         }
      }
   }

   /** Compila la expresión. Lanza IllegalArgumentException si la sintaxis es incorrecta. */
   public static Expression.Node compile(String input) {
      Expression e = new Expression(input);
      Expression.Node n = e.parseOr();
      if (e.index < e.tokens.size()) {
         throw new IllegalArgumentException("Sobra: '" + e.tokens.get(e.index) + "'");
      } else {
         return n;
      }
   }

   /** null si es válida, o el mensaje de error. */
   public static String validate(String input) {
      if (input != null && !input.isBlank()) {
         try {
            compile(input);
            return null;
         } catch (RuntimeException var2) {
            return "Condición mal formada: " + var2.getMessage();
         }
      } else {
         return null;
      }
   }

   private Expression.Node parseOr() {
      Expression.Node left = this.parseAnd();

      while (this.match("$OR")) {
         Expression.Node l = left;
         Expression.Node r = this.parseAnd();
         left = (p, res) -> l.eval(p, res) || r.eval(p, res);
      }

      return left;
   }

   private Expression.Node parseAnd() {
      Expression.Node left = this.parsePrimary();

      while (this.match("$AND")) {
         Expression.Node l = left;
         Expression.Node r = this.parsePrimary();
         left = (p, res) -> l.eval(p, res) && r.eval(p, res);
      }

      return left;
   }

   private Expression.Node parsePrimary() {
      if (this.match("$NOT")) {
         Expression.Node n = this.parsePrimary();
         return (p, res) -> !n.eval(p, res);
      } else if (this.match("(")) {
         Expression.Node n = this.parseOr();
         if (!this.match(")")) {
            throw new IllegalArgumentException("falta ')'");
         } else {
            return n;
         }
      } else {
         String left = this.next();
         String op = this.next().toUpperCase(Locale.ROOT);
         if (!OPS.contains(op)) {
            throw new IllegalArgumentException("operador desconocido '" + op + "'");
         } else {
            String right = this.next();
            return (p, res) -> compare(p, res.apply(p, left), op, res.apply(p, right));
         }
      }
   }

   private boolean match(String t) {
      if (this.index < this.tokens.size() && this.tokens.get(this.index).equalsIgnoreCase(t)) {
         this.index++;
         return true;
      } else {
         return false;
      }
   }

   private String next() {
      if (this.index >= this.tokens.size()) {
         throw new IllegalArgumentException("expresión incompleta");
      } else {
         return this.tokens.get(this.index++);
      }
   }

   private static Double num(String s) {
      Matcher m = NUM.matcher(s);
      return m.find() ? Double.parseDouble(m.group()) : null;
   }

   private static boolean compare(Player p, String l, String op, String r) {
      l = l.replaceAll("\\s+", "_");
      r = r.replaceAll("\\s+", "_");
      switch (op) {
         case "$EQUALS":
            return l.equalsIgnoreCase(r);
         case "$NOTEQUALS":
            return !l.equalsIgnoreCase(r);
         case "$CONTAINS":
            return l.toLowerCase(Locale.ROOT).contains(r.toLowerCase(Locale.ROOT));
         case "$HASPERM":
            Player t = l.equalsIgnoreCase(p.getName()) ? p : Bukkit.getPlayerExact(l);
            return t != null && t.hasPermission(r);
         default:
            Double a = num(l);
            Double b = num(r);
            if (a != null && b != null) {
               return switch (op) {
                  case "$ATLEAST" -> a >= b;
                  case "$ATMOST" -> a <= b;
                  case "$GREATER" -> a > b;
                  case "$LESS" -> a < b;
                  default -> false;
               };
            } else {
               return false;
            }
      }
   }

   @FunctionalInterface
   public interface Node {
      /** @param resolver convierte un token (con placeholders) en texto plano. */
      boolean eval(Player p, BiFunction<Player, String, String> resolver);
   }
}
