package dev.rsmenu.menus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.entity.Player;
import dev.rsmenu.RsMenuPlugin;
import dev.rsmenu.util.Tasks;

/**
 * Convierte automáticamente un menú de inventario en un formulario de Bedrock (Floodgate).
 * Cada objeto visible con acciones se convierte en un botón. CommandPanels obligaba a escribir
 * un panel aparte para Bedrock; aquí basta con "bedrock: auto" (o la opción global).
 */
final class BedrockForms {
   private final RsMenuPlugin plugin;

   BedrockForms(RsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   boolean show(Player p, Menu m) {
      if (m.isDialog()) {
         return false;
      } else {
         List<Menu.Item> buttons = new ArrayList<>();

         for (Menu.Item it : m.byPriority()) {
            if (!it.isFill() && !it.allActions().isEmpty() && this.plugin.menus().visible(p, it, 1)) {
               buttons.removeIf(b -> b.slots.equals(it.slots));
               buttons.add(it);
            }
         }

         buttons.sort(Comparator.comparingInt(it -> it.slots.isEmpty() ? Integer.MAX_VALUE : it.slots.get(0)));
         if (buttons.isEmpty()) {
            return false;
         } else {
            List<String> labels = new ArrayList<>();

            for (Menu.Item it : buttons) {
               String label = it.name == null ? it.key : this.plugin.text().legacy(p, it.name);
               if (!it.lore.isEmpty() && this.plugin.getConfig().getBoolean("bedrock-show-first-lore-line", true)) {
                  label = label + "\n§r" + this.plugin.text().legacy(p, it.lore.get(0));
               }

               labels.add(label);
            }

            this.plugin.menus().closeForSwitch(p);
            String content = String.valueOf(m.extra.getOrDefault("bedrock-content", ""));
            return this.plugin
               .integrations()
               .sendBedrockForm(
                  p,
                  this.plugin.text().legacy(p, m.title),
                  content.isEmpty() ? "" : this.plugin.text().legacy(p, content),
                  labels,
                  idx -> Tasks.player(p, () -> {
                     if (p.isOnline() && idx >= 0 && idx < buttons.size()) {
                        this.plugin.menus().click(p, buttons.get(idx), MenuManager.ClickKind.LEFT);
                     }
                  }),
                  () -> Tasks.player(p, () -> {
                     if (p.isOnline()) {
                        this.plugin.nav().clear(p.getUniqueId());
                        this.plugin.actions().run(p, m.closeActions);
                     }
                  })
               );
         }
      }
   }
}
