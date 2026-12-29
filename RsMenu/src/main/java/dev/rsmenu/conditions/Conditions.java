package dev.rsmenu.conditions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import dev.rsmenu.RsMenuPlugin;

/**
 * Requisitos en formato "clave: valor" (ArkMenu) + requisitos que consumen (CommandPanels: [vault], [xp], [item], [data])
 * + expresiones lógicas (CommandPanels "conditions").
 */
public final class Conditions {
   public static final Set<String> KEYS = Set.of(
      "permission",
      "world",
      "gamemode",
      "money",
      "item",
      "placeholder",
      "xp",
      "level",
      "data",
      "expression",
      "take-money",
      "take-xp",
      "take-item",
      "take-data"
   );
   private static final String[] OPS = new String[]{"==", "!=", ">=", "<=", ">", "<", " contains "};
   private final RsMenuPlugin plugin;
   private final Set<String> warned = ConcurrentHashMap.newKeySet();
   private final Map<String, Expression.Node> cache = new ConcurrentHashMap<>();

   public Conditions(RsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   public void clearCache() {
      this.cache.clear();
   }

   /** Evalúa una expresión lógica ($AND/$OR...). Vacía = true. */
   public boolean expression(Player p, String expr) {
      if (expr == null || expr.isBlank()) {
         return true;
      } else {
         Expression.Node n = this.cache.get(expr);
         if (n == null) {
            try {
               n = Expression.compile(expr);
            } catch (RuntimeException var5) {
               if (this.warned.add("expr:" + expr)) {
                  this.plugin.getLogger().warning("Condición mal formada '" + expr + "': " + var5.getMessage());
               }

               return false;
            }

            this.cache.put(expr, n);
         }

         return n.eval(p, (pl, tok) -> this.plugin.text().plain(pl, tok));
      }
   }

   /** Solo comprueba (no consume nada). Útil para requisitos de vista. */
   public boolean test(Player p, List<String> reqs, String mode) {
      return this.evaluate(p, reqs, mode, false);
   }

   /** Comprueba y, si se cumple, consume lo indicado por los requisitos take-*. */
   public boolean testAndConsume(Player p, List<String> reqs, String mode) {
      return this.evaluate(p, reqs, mode, true);
   }

   private boolean evaluate(Player p, List<String> reqs, String mode, boolean consume) {
      if (reqs != null && !reqs.isEmpty()) {
         boolean or = "OR".equalsIgnoreCase(mode);
         List<String> passed = new ArrayList<>();
         boolean result = !or;

         for (String r : reqs) {
            boolean ok = this.check(p, r);
            if (ok) {
               passed.add(r);
            }

            if (or && ok) {
               result = true;
               break;
            }

            if (!or && !ok) {
               result = false;
               break;
            }
         }

         if (result && consume) {
            for (String r : passed) {
               this.consume(p, r);
            }
         }

         return result;
      } else {
         return true;
      }
   }

   public static String validate(String r) {
      int i = r.indexOf(':');
      if (i < 0) {
         return "Formato: clave: valor (claves: " + String.join(", ", KEYS) + ")";
      } else {
         String k = r.substring(0, i).trim().toLowerCase(Locale.ROOT);
         if (k.startsWith("!")) {
            k = k.substring(1);
         }

         if (!KEYS.contains(k)) {
            return "Requisito desconocido: " + k;
         } else {
            return k.equals("expression") ? Expression.validate(r.substring(i + 1).trim()) : null;
         }
      }
   }

   private boolean check(Player p, String r) {
      int i = r.indexOf(':');
      if (i < 0) {
         return false;
      } else {
         String key = r.substring(0, i).trim().toLowerCase(Locale.ROOT);
         String raw = r.substring(i + 1).trim();
         boolean neg = key.startsWith("!");
         if (neg) {
            key = key.substring(1);
         }

         if (key.equals("expression")) {
            return neg != this.expression(p, raw);
         } else {
            String val = this.plugin.text().resolve(p, raw);

            boolean ok = switch (key) {
               case "permission" -> p.hasPermission(val);
               case "world" -> p.getWorld().getName().equalsIgnoreCase(val);
               case "gamemode" -> p.getGameMode().name().equalsIgnoreCase(val);
               case "money", "take-money" -> {
                  Double amt = num(val);
                  yield amt != null && this.plugin.integrations().hasMoney(p, amt);
               }
               case "item", "take-item" -> this.countItem(p, val) >= amountArg(val);
               case "placeholder" -> this.compare(val);
               case "level" -> {
                  Double n = num(val);
                  yield n != null && p.getLevel() >= n;
               }
               case "xp", "take-xp" -> this.hasXp(p, val);
               case "data", "take-data" -> this.hasData(p, val);
               default -> {
                  if (this.warned.add(key)) {
                     this.plugin.getLogger().warning("Requisito desconocido: " + key);
                  }

                  yield false;
               }
            };
            return neg != ok;
         }
      }
   }

   private void consume(Player p, String r) {
      int i = r.indexOf(':');
      String key = r.substring(0, i).trim().toLowerCase(Locale.ROOT);
      String val = this.plugin.text().resolve(p, r.substring(i + 1).trim());
      switch (key) {
         case "take-money":
            Double amt = num(val);
            if (amt != null) {
               this.plugin.integrations().withdraw(p, amt);
            }
            break;
         case "take-item":
            Material m = Material.matchMaterial(val.trim().split("\\s+")[0]);
            if (m != null) {
               this.removeItems(p, m, amountArg(val));
            }
            break;
         case "take-xp":
            String[] a = val.trim().split("\\s+");
            if (a.length == 2) {
               Double n = num(a[1]);
               if (n != null) {
                  if (a[0].equalsIgnoreCase("levels")) {
                     p.setLevel(Math.max(0, p.getLevel() - n.intValue()));
                  } else {
                     int total = totalXp(p);
                     p.setExp(0.0F);
                     p.setLevel(0);
                     p.setTotalExperience(0);
                     p.giveExp(Math.max(0, total - n.intValue()));
                  }
               }
            }
            break;
         case "take-data":
            String[] d = val.trim().split("\\s+");
            if (d.length == 2 && num(d[1]) != null) {
               this.plugin.data().math(p.getUniqueId(), d[0], "-" + d[1]);
            }
      }
   }

   private static Double num(String s) {
      try {
         return Double.parseDouble(s.trim());
      } catch (Exception var2) {
         return null;
      }
   }

   private static int amountArg(String val) {
      String[] a = val.trim().split("\\s+");
      if (a.length > 1) {
         try {
            return Math.max(1, Integer.parseInt(a[1]));
         } catch (NumberFormatException var3) {
         }
      }

      return 1;
   }

   private int countItem(Player p, String val) {
      Material m = Material.matchMaterial(val.trim().split("\\s+")[0]);
      if (m == null) {
         return 0;
      } else {
         int have = 0;

         for (ItemStack st : p.getInventory().getStorageContents()) {
            if (st != null && st.getType() == m) {
               have += st.getAmount();
            }
         }

         return have;
      }
   }

   private void removeItems(Player p, Material m, int amount) {
      int left = amount;
      ItemStack[] c = p.getInventory().getStorageContents();

      for (int i = 0; i < c.length && left > 0; i++) {
         ItemStack st = c[i];
         if (st != null && st.getType() == m) {
            int take = Math.min(left, st.getAmount());
            st.setAmount(st.getAmount() - take);
            left -= take;
            c[i] = st.getAmount() <= 0 ? null : st;
         }
      }

      p.getInventory().setStorageContents(c);
   }

   private boolean hasXp(Player p, String val) {
      String[] a = val.trim().split("\\s+");
      if (a.length != 2) {
         return false;
      } else {
         Double n = num(a[1]);
         if (n == null) {
            return false;
         } else {
            return a[0].equalsIgnoreCase("levels") ? p.getLevel() >= n : totalXp(p) >= n;
         }
      }
   }

   private boolean hasData(Player p, String val) {
      String[] a = val.trim().split("\\s+");
      if (a.length != 2) {
         return false;
      } else {
         Double need = num(a[1]);
         String cur = this.plugin.data().get(p.getUniqueId(), a[0]);
         Double have = cur == null ? Double.valueOf(0.0) : num(cur);
         return need != null && have != null && have >= need;
      }
   }

   private static int xpAtLevel(int level) {
      if (level <= 16) {
         return level * level + 6 * level;
      } else {
         return level <= 31 ? (int)(2.5 * level * level - 40.5 * level + 360.0) : (int)(4.5 * level * level - 162.5 * level + 2220.0);
      }
   }

   private static int xpToNext(int level) {
      if (level <= 15) {
         return 2 * level + 7;
      } else {
         return level <= 30 ? 5 * level - 38 : 9 * level - 158;
      }
   }

   private static int totalXp(Player p) {
      return xpAtLevel(p.getLevel()) + Math.round(xpToNext(p.getLevel()) * p.getExp());
   }

   private boolean compare(String s) {
      for (String op : OPS) {
         int idx = s.indexOf(op);
         if (idx >= 0) {
            String l = s.substring(0, idx).trim();
            String rr = s.substring(idx + op.length()).trim();
            Double a = num(l);
            Double b = num(rr);
            String o = op.trim();
            if (a != null && b != null) {
               return switch (o) {
                  case "==" -> a.equals(b);
                  case "!=" -> !a.equals(b);
                  case ">=" -> a >= b;
                  case "<=" -> a <= b;
                  case ">" -> a > b;
                  case "<" -> a < b;
                  default -> false;
               };
            }

            return switch (o) {
               case "==" -> l.equals(rr);
               case "!=" -> !l.equals(rr);
               case "contains" -> l.contains(rr);
               default -> false;
            };
         }
      }

      return false;
   }
}
