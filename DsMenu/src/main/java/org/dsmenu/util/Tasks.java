package org.dsmenu.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Programación de tareas compatible con Paper y Folia (planificadores por región/entidad).
 */
public final class Tasks {
   private static Plugin plugin;

   private Tasks() {
   }

   public static void init(Plugin p) {
      plugin = p;
   }

   /** Ejecuta en el hilo del jugador (siguiente tick). */
   public static void player(Player p, Runnable r) {
      p.getScheduler().run(plugin, t -> r.run(), null);
   }

   /** Ejecuta en el hilo del jugador tras {@code ticks} ticks. */
   public static void playerLater(Player p, long ticks, Runnable r) {
      p.getScheduler().runDelayed(plugin, t -> r.run(), null, Math.max(1L, ticks));
   }

   /** Tarea repetitiva ligada al jugador; se cancela sola si el jugador se desconecta. */
   public static ScheduledTask playerTimer(Player p, long delay, long period, Consumer<ScheduledTask> c) {
      return p.getScheduler().runAtFixedRate(plugin, c, null, Math.max(1L, delay), Math.max(1L, period));
   }

   public static void global(Runnable r) {
      Bukkit.getGlobalRegionScheduler().run(plugin, t -> r.run());
   }

   public static ScheduledTask globalTimer(long delay, long period, Runnable r) {
      return Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> r.run(), Math.max(1L, delay), Math.max(1L, period));
   }

   public static void async(Runnable r) {
      Bukkit.getAsyncScheduler().runNow(plugin, t -> r.run());
   }

   public static ScheduledTask asyncTimer(long delaySeconds, long periodSeconds, Runnable r) {
      return Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> r.run(), delaySeconds, periodSeconds, TimeUnit.SECONDS);
   }
}
