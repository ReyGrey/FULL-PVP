package org.dsmenu.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Historial de menús por jugador para [back]/[previous]. */
public final class Navigation {
   private final Map<UUID, Deque<String>> stacks = new ConcurrentHashMap<>();

   public void push(UUID id, String menuId) {
      Deque<String> d = this.stacks.computeIfAbsent(id, k -> new ArrayDeque<>());
      synchronized (d) {
         if (d.size() >= 20) {
            d.removeLast();
         }

         d.push(menuId);
      }
   }

   public String pop(UUID id) {
      Deque<String> d = this.stacks.get(id);
      if (d == null) {
         return null;
      } else {
         synchronized (d) {
            return d.poll();
         }
      }
   }

   public void clear(UUID id) {
      this.stacks.remove(id);
   }
}
