package dev.rsmenu.menus;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.body.ItemDialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import dev.rsmenu.RsMenuPlugin;
import dev.rsmenu.util.Tasks;
import dev.rsmenu.util.Text;

/**
 * Menús de tipo "dialog": diálogos nativos de Minecraft 1.21.6+ (idea de los paneles dialog de CommandPanels).
 * El orden de los componentes lo da su "slot". Tipos: text, item, input, boolean, range, option, button.
 * Los valores introducidos se guardan y se leen con %rsmenu_session_&lt;id&gt;%.
 */
final class DialogRenderer {
   private final RsMenuPlugin plugin;

   DialogRenderer(RsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   static String inputId(String key) {
      String k = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
      return k.isEmpty() ? "input" : k;
   }

   private static int firstSlot(Menu.Item it) {
      return it.slots.stream().filter(s -> s >= 0).findFirst().orElse(Integer.MAX_VALUE);
   }

   private int intOf(Player p, Menu.Item it, String k, int def) {
      try {
         return (int)Double.parseDouble(this.plugin.text().resolve(p, it.extraString(k, String.valueOf(def))).trim());
      } catch (NumberFormatException var6) {
         return def;
      }
   }

   private float floatOf(Player p, Menu.Item it, String k, float def) {
      try {
         return Float.parseFloat(this.plugin.text().resolve(p, it.extraString(k, String.valueOf(def))).trim());
      } catch (NumberFormatException var6) {
         return def;
      }
   }

   boolean show(Player p, Menu m) {
      try {
         List<Menu.Item> order = new ArrayList<>(m.items.values());
         order.sort(Comparator.comparingInt(DialogRenderer::firstSlot));
         List<DialogBody> bodies = new ArrayList<>();
         List<DialogInput> inputs = new ArrayList<>();
         List<ActionButton> buttons = new ArrayList<>();
         List<String[]> inputIds = new ArrayList<>();
         List<Menu.Item> buttonItems = new ArrayList<>();
         ClickCallback.Options opts = ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(30L)).build();

         for (Menu.Item it : order) {
            if (this.plugin.menus().visible(p, it, 0)) {
               String type = it.extraString("type", "button").toLowerCase(Locale.ROOT);
               String id = inputId(it.key);
               switch (type) {
                  case "text":
                     bodies.add(DialogBody.plainMessage(this.plugin.text().parse(p, this.joined(it)), this.intOf(p, it, "width", 200)));
                     break;
                  case "item":
                     String desc = it.extraString("text", "");
                     ItemDialogBody.Builder b = DialogBody.item(this.plugin.items().build(p, it))
                        .width(this.intOf(p, it, "width", 16))
                        .height(this.intOf(p, it, "height", 16));
                     if (!desc.isEmpty()) {
                        b.description(DialogBody.plainMessage(this.plugin.text().parse(p, desc)));
                     }

                     bodies.add(b.build());
                     break;
                  case "input":
                     TextDialogInput.Builder tb = DialogInput.text(id, this.plugin.text().parse(p, it.name == null ? it.key : it.name))
                        .initial(this.plugin.text().resolve(p, it.extraString("initial", "")))
                        .width(this.intOf(p, it, "width", 200))
                        .maxLength(this.intOf(p, it, "max-length", 256));
                     if (it.extra.containsKey("multiline-rows")) {
                        tb.multiline(TextDialogInput.MultilineOptions.create(this.intOf(p, it, "multiline-rows", 3), this.intOf(p, it, "multiline-height", 64)));
                     }

                     inputs.add(tb.build());
                     inputIds.add(new String[]{id, it.key});
                     break;
                  case "boolean":
                     inputs.add(
                        DialogInput.bool(id, this.plugin.text().parse(p, it.name == null ? it.key : it.name))
                           .initial(Boolean.parseBoolean(this.plugin.text().resolve(p, it.extraString("initial", "false")).trim()))
                           .build()
                     );
                     inputIds.add(new String[]{id, it.key});
                     break;
                  case "range":
                     float start = this.floatOf(p, it, "start", 1.0F);
                     float end = this.floatOf(p, it, "end", 10.0F);
                     float init = Math.max(Math.min(start, end), Math.min(Math.max(start, end), this.floatOf(p, it, "initial", start)));
                     inputs.add(
                        DialogInput.numberRange(id, this.plugin.text().parse(p, it.name == null ? it.key : it.name), start, end)
                           .initial(init)
                           .step(this.floatOf(p, it, "step", 1.0F))
                           .width(this.intOf(p, it, "width", 200))
                           .build()
                     );
                     inputIds.add(new String[]{id, it.key});
                     break;
                  case "option":
                     String initial = this.plugin.text().resolve(p, it.extraString("initial", ""));
                     List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
                     boolean any = false;

                     for (String o : it.extraList("options")) {
                        boolean sel = !any && o.equalsIgnoreCase(initial);
                        any |= sel;
                        entries.add(SingleOptionDialogInput.OptionEntry.create(o, this.plugin.text().parse(p, o), sel));
                     }

                     if (!entries.isEmpty()) {
                        inputs.add(
                           DialogInput.singleOption(id, this.plugin.text().parse(p, it.name == null ? it.key : it.name), entries)
                              .width(this.intOf(p, it, "width", 200))
                              .build()
                        );
                        inputIds.add(new String[]{id, it.key});
                     }
                     break;
                  default:
                     buttonItems.add(it);
               }
            }
         }

         for (Menu.Item it : buttonItems) {
            buttons.add(this.button(p, m, it, inputIds, opts));
         }

         boolean exit = Boolean.parseBoolean(String.valueOf(m.extra.getOrDefault("exit-button", "false")));
         ActionButton exitButton = exit && !buttons.isEmpty() ? buttons.remove(buttons.size() - 1) : null;
         int columns = 1;

         try {
            columns = Math.max(1, Integer.parseInt(String.valueOf(m.extra.getOrDefault("columns", "1"))));
         } catch (NumberFormatException var20) {
         }

         boolean escapable = Boolean.parseBoolean(String.valueOf(m.extra.getOrDefault("escapable", "true")));
         DialogBase base = DialogBase.builder(this.plugin.text().parse(p, m.title)).canCloseWithEscape(escapable).body(bodies).inputs(inputs).build();
         DialogType type;
         if (buttons.isEmpty() && exitButton == null) {
            type = DialogType.notice();
         } else if (buttons.isEmpty()) {
            type = DialogType.notice(exitButton);
         } else {
            type = DialogType.multiAction(buttons, exitButton, columns);
         }

         Dialog dialog = Dialog.create(f -> f.empty().base(base).type(type));
         this.plugin.menus().closeForSwitch(p);
         p.showDialog(dialog);
         return true;
      } catch (Throwable var21) {
         this.plugin.getLogger().warning("No se pudo mostrar el diálogo '" + m.id + "' (¿servidor anterior a 1.21.6?): " + var21);
         return false;
      }
   }

   private String joined(Menu.Item it) {
      List<String> l = new ArrayList<>();
      if (it.name != null) {
         l.add(it.name);
      }

      l.addAll(it.lore);
      return String.join("\n", l);
   }

   private ActionButton button(Player p, Menu m, Menu.Item it, List<String[]> inputIds, ClickCallback.Options opts) {
      String url = it.extraString("url", "");
      String clip = it.extraString("clipboard", "");
      DialogAction action;
      if (!url.isEmpty()) {
         action = DialogAction.staticAction(ClickEvent.openUrl(this.plugin.text().resolve(p, url)));
      } else if (!clip.isEmpty()) {
         action = DialogAction.staticAction(ClickEvent.copyToClipboard(this.plugin.text().resolve(p, clip)));
      } else {
         List<String[]> ids = List.copyOf(inputIds);
         action = DialogAction.customClick((view, audience) -> {
            if (audience instanceof Player pl) {
               List<String[]> values = new ArrayList<>();

               for (String[] pair : ids) {
                  String id = pair[0];
                  String v = view.getText(id);
                  if (v == null) {
                     Float f = view.getFloat(id);
                     Boolean b = view.getBoolean(id);
                     v = f != null ? (f == Math.rint(f) ? String.valueOf(f.intValue()) : String.valueOf(f)) : (b != null ? String.valueOf(b) : null);
                  }

                  if (v != null) {
                     values.add(new String[]{pair[1], v});
                  }
               }

               Tasks.player(pl, () -> {
                  for (String[] kv : values) {
                     NamespacedKey k = Text.sessionKey(this.plugin, kv[0]);
                     if (k != null) {
                        pl.getPersistentDataContainer().set(k, PersistentDataType.STRING, kv[1]);
                     }
                  }

                  this.plugin.menus().click(pl, it, MenuManager.ClickKind.LEFT);
               });
            }
         }, opts);
      }

      String tooltip = it.extraString("tooltip", "");
      ActionButton.Builder b = ActionButton.builder(this.plugin.text().parse(p, it.name == null ? it.key : it.name))
         .width(Math.max(1, Math.min(1024, this.intOf(p, it, "width", 150))))
         .action(action);
      if (!tooltip.isEmpty()) {
         b.tooltip(this.plugin.text().parse(p, tooltip));
      }

      return b.build();
   }
}
