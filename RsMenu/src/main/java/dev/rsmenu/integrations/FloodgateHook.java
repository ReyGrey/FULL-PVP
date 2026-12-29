package dev.rsmenu.integrations;

import java.util.List;
import java.util.function.IntConsumer;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;

/** Solo se carga si Floodgate está activo. Envía formularios nativos de Bedrock. */
final class FloodgateHook {
   boolean isBedrock(Player p) {
      return FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId());
   }

   boolean sendSimple(Player p, String title, String content, List<String> buttons, IntConsumer onClick, Runnable onClose) {
      SimpleForm.Builder b = SimpleForm.builder().title(title).content(content == null ? "" : content);

      for (String s : buttons) {
         b.button(s);
      }

      b.validResultHandler(r -> onClick.accept(r.clickedButtonId()));
      b.closedOrInvalidResultHandler(onClose);
      return FloodgateApi.getInstance().sendForm(p.getUniqueId(), b.build());
   }
}
