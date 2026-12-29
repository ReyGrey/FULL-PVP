package org.dsmenu.editor;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.dsmenu.DsMenuPlugin;
import org.dsmenu.util.Tasks;
import org.dsmenu.util.Text;

/** Entrada de texto del editor: diálogo nativo con campo de texto, o chat como alternativa (de ArkMenu). */
public final class ChatInput implements Listener {
   private final DsMenuPlugin plugin;
   private final Map<UUID, ChatInput.Request> active = new ConcurrentHashMap<>();
   private final Map<UUID, String> pending = new ConcurrentHashMap<>();
   private final Set<UUID> dialogMode = ConcurrentHashMap.newKeySet();
   private volatile boolean dialogsBroken;

   public ChatInput(DsMenuPlugin plugin) {
      this.plugin = plugin;
   }

   public boolean isActive(UUID id) {
      return this.active.containsKey(id);
   }

   public void begin(Player p, ChatInput.Request r) {
      UUID id = p.getUniqueId();
      this.active.put(id, r);
      this.pending.remove(id);
      this.dialogMode.remove(id);
      p.closeInventory();
      if (this.plugin.getConfig().getBoolean("use-dialogs", true) && !this.dialogsBroken && this.showDialog(p, r, r.current(), null)) {
         this.dialogMode.add(id);
      } else {
         this.plugin.msg(p, "<aqua>" + r.prompt());
         if (r.current() != null && !r.current().isBlank()) {
            p.sendMessage(
               Component.text("  Valor actual (clic para copiar): ", NamedTextColor.GRAY)
                  .append(Component.text(r.current(), NamedTextColor.WHITE).clickEvent(ClickEvent.copyToClipboard(r.current())))
            );
         }

         this.plugin
            .msg(p, "<gray>Escribe el valor en el chat. Escribe <white>cancelar</white> para descartar. <dark_gray>(\"-\" quita el valor en campos opcionales)");
      }
   }

   private boolean showDialog(Player p, ChatInput.Request r, String value, String error) {
      try {
         List<DialogBody> body = new ArrayList<>();
         body.add(DialogBody.plainMessage(this.plugin.text().parse(null, "<aqua>" + Text.escape(r.prompt()))));
         if (error != null) {
            body.add(DialogBody.plainMessage(Component.text("✘ " + error, NamedTextColor.RED)));
         }

         if (r.preview() && value != null && !value.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text("Vista previa: ", NamedTextColor.GRAY).append(this.plugin.text().parse(p, value))));
         }

         body.add(
            DialogBody.plainMessage(
               Component.text(
                  r.preview()
                     ? "Admite MiniMessage y códigos &. \"-\" deja el campo vacío si es opcional."
                     : "\"-\" quita el valor si el campo es opcional.",
                  NamedTextColor.DARK_GRAY
               )
            )
         );
         DialogInput input = DialogInput.text("value", Component.text("Valor")).width(320).initial(value == null ? "" : value).maxLength(4000).build();
         ClickCallback.Options opts = ClickCallback.Options.builder().build();
         ActionButton save = ActionButton.create(Component.text("✔ Guardar", NamedTextColor.GREEN), null, 150, DialogAction.customClick((view, audience) -> {
            String v = view.getText("value");
            Tasks.player(p, () -> this.submit(p, v == null ? "" : v));
         }, opts));
         ActionButton back = ActionButton.create(
            Component.text("← Volver", NamedTextColor.GOLD), null, 150, DialogAction.customClick((view, audience) -> Tasks.player(p, () -> this.cancel(p)), opts)
         );
         Dialog dialog = Dialog.create(
            b -> b.empty()
               .base(DialogBase.builder(Component.text("DsMenu · Editar", NamedTextColor.AQUA)).canCloseWithEscape(true).body(body).inputs(List.of(input)).build())
               .type(DialogType.confirmation(save, back))
         );
         p.showDialog(dialog);
         return true;
      } catch (Throwable var11) {
         this.dialogsBroken = true;
         this.plugin.getLogger().warning("Diálogos nativos no disponibles, se usará el chat: " + var11);
         return false;
      }
   }

   private void submit(Player p, String raw) {
      ChatInput.Request r = this.active.get(p.getUniqueId());
      if (r != null && p.isOnline()) {
         String v = raw.trim();
         String err = r.error() == null ? null : r.error().apply(v);
         if (err != null) {
            if (!this.showDialog(p, r, v, err)) {
               this.plugin.msg(p, "<red>✘ " + Text.escape(err));
            }
         } else {
            String w = r.warn() == null ? null : r.warn().apply(v);
            if (w != null) {
               this.plugin.msg(p, "<yellow>⚠ Advertencia de etiquetas: <gray>" + Text.escape(w));
            }

            this.finish(p, r, v);
         }
      }
   }

   private void finish(Player p, ChatInput.Request r, String v) {
      UUID id = p.getUniqueId();
      this.active.remove(id);
      this.pending.remove(id);
      this.dialogMode.remove(id);
      r.accept().accept(v);
      if (r.back() != null) {
         r.back().run();
      }
   }

   @EventHandler(priority = EventPriority.LOWEST)
   public void onChat(AsyncChatEvent e) {
      Player p = e.getPlayer();
      UUID id = p.getUniqueId();
      if (this.active.containsKey(id) && !this.dialogMode.contains(id)) {
         e.setCancelled(true);
         String msg = PlainTextComponentSerializer.plainText().serialize(e.message());
         Tasks.player(p, () -> this.handle(p, msg));
      }
   }

   private void handle(Player p, String msg) {
      ChatInput.Request r = this.active.get(p.getUniqueId());
      if (r != null) {
         String v = msg.trim();
         if (v.equalsIgnoreCase("cancelar") || v.equalsIgnoreCase("cancel")) {
            this.cancel(p);
         } else {
            String err = r.error() == null ? null : r.error().apply(v);
            if (err != null) {
               this.plugin.msg(p, "<red>✘ " + Text.escape(err));
            } else {
               this.pending.put(p.getUniqueId(), v);
               if (r.preview()) {
                  p.sendMessage(Component.text("  Vista previa: ", NamedTextColor.GRAY).append(this.plugin.text().parse(p, v)));
               } else {
                  p.sendMessage(Component.text("  Valor: ", NamedTextColor.GRAY).append(Component.text(v, NamedTextColor.WHITE)));
               }

               String w = r.warn() == null ? null : r.warn().apply(v);
               if (w != null) {
                  this.plugin.msg(p, "<yellow>⚠ Advertencia de etiquetas: <gray>" + Text.escape(w));
               }

               p.sendMessage(
                  Component.text("  ")
                     .append(Component.text("[✔ Aceptar]", NamedTextColor.GREEN).clickEvent(ClickEvent.runCommand("/dsmenu input accept")))
                     .append(Component.text("  "))
                     .append(Component.text("[✘ Cancelar]", NamedTextColor.RED).clickEvent(ClickEvent.runCommand("/dsmenu input cancel")))
                     .append(Component.text("  o escribe otro valor", NamedTextColor.DARK_GRAY))
               );
            }
         }
      }
   }

   public void accept(Player p) {
      ChatInput.Request r = this.active.get(p.getUniqueId());
      String v = this.pending.get(p.getUniqueId());
      if (r == null) {
         this.plugin.msg(p, "<gray>No hay nada que aceptar.");
      } else if (v == null) {
         this.plugin.msg(p, "<gray>Escribe primero un valor en el chat.");
      } else {
         this.finish(p, r, v);
      }
   }

   public void cancel(Player p) {
      UUID id = p.getUniqueId();
      ChatInput.Request r = this.active.remove(id);
      this.pending.remove(id);
      this.dialogMode.remove(id);
      if (r != null && r.back() != null) {
         r.back().run();
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      UUID id = e.getPlayer().getUniqueId();
      this.active.remove(id);
      this.pending.remove(id);
      this.dialogMode.remove(id);
   }

   public record Request(
      String prompt, String current, Function<String, String> error, Function<String, String> warn, boolean preview, Consumer<String> accept, Runnable back
   ) {
   }
}
