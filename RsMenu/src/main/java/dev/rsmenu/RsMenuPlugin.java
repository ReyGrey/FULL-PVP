package dev.rsmenu;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.File;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import dev.rsmenu.actions.Actions;
import dev.rsmenu.conditions.Conditions;
import dev.rsmenu.core.RsMenuCommand;
import dev.rsmenu.core.Navigation;
import dev.rsmenu.data.DataStore;
import dev.rsmenu.editor.ChatInput;
import dev.rsmenu.editor.Editor;
import dev.rsmenu.integrations.Integrations;
import dev.rsmenu.menus.ItemFactory;
import dev.rsmenu.menus.MenuListener;
import dev.rsmenu.menus.MenuManager;
import dev.rsmenu.migration.Migrator;
import dev.rsmenu.storage.Storage;
import dev.rsmenu.util.Style;
import dev.rsmenu.util.Tasks;
import dev.rsmenu.util.Text;

/**
 * RsMenu: fusión de ArkMenu (editor visual in-game, MiniMessage, migración desde DeluxeMenus)
 * y CommandPanels (diálogos nativos, formularios Bedrock, condiciones lógicas, datos por jugador,
 * componentes de objeto y más acciones/requisitos).
 */
public final class RsMenuPlugin extends JavaPlugin {
   private final Style style = new Style();
   private Text text;
   private Integrations integrations;
   private Conditions conditions;
   private Actions actions;
   private Storage storage;
   private DataStore data;
   private ItemFactory items;
   private MenuManager menus;
   private Navigation nav;
   private ChatInput chat;
   private Editor editor;
   private Migrator migrator;
   private ScheduledTask dataSaver;

   @Override
   public void onEnable() {
      Tasks.init(this);
      this.saveDefaultConfig();
      this.style.load(this.getConfig());
      File menusDir = new File(this.getDataFolder(), "menus");
      boolean first = !menusDir.exists();
      this.text = new Text(this);
      this.integrations = new Integrations(this);
      this.conditions = new Conditions(this);
      this.actions = new Actions(this);
      this.storage = new Storage(this);
      this.data = new DataStore(this);
      this.data.load();
      this.items = new ItemFactory(this);
      if (first) {
         for (String r : new String[]{"menus/ejemplo.yml", "menus/tienda.yml", "menus/apodo.yml", "menus/modalidades.yml"}) {
            this.saveResource(r, false);
         }
      }

      this.menus = new MenuManager(this);
      this.nav = new Navigation();
      this.chat = new ChatInput(this);
      this.editor = new Editor(this, this.chat);
      this.migrator = new Migrator(this);
      this.integrations.init();
      this.getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
      this.getServer().getPluginManager().registerEvents(new MenuListener(this), this);
      this.getServer().getPluginManager().registerEvents(this.chat, this);
      this.getServer().getPluginManager().registerEvents(this.editor, this);
      PluginCommand c = this.getCommand("rsmenu");
      if (c != null) {
         RsMenuCommand ex = new RsMenuCommand(this);
         c.setExecutor(ex);
         c.setTabCompleter(ex);
      }

      this.menus.loadAll();
      long every = Math.max(10L, this.getConfig().getLong("data-save-seconds", 60L));
      this.dataSaver = Tasks.asyncTimer(every, every, () -> this.data.saveAsync());
      this.getLogger().info("RsMenu " + this.getPluginMeta().getVersion() + " activado.");
   }

   @Override
   public void onDisable() {
      if (this.dataSaver != null) {
         this.dataSaver.cancel();
      }

      if (this.editor != null) {
         this.editor.shutdown();
      }

      if (this.menus != null) {
         this.menus.shutdown();
      }

      if (this.data != null) {
         this.data.saveSync();
      }

      if (this.integrations != null) {
         this.integrations.shutdown();
      }

      this.getServer().getMessenger().unregisterOutgoingPluginChannel(this);
   }

   public void reload() {
      this.reloadConfig();
      this.style.load(this.getConfig());
      this.integrations.init();
      this.menus.loadAll();
   }

   public String message(String key, String def) {
      return this.getConfig().getString("messages." + key, def);
   }

   public void msg(CommandSender to, String mm) {
      Player p = to instanceof Player pl ? pl : null;
      to.sendMessage(this.text.parse(p, this.style.message(mm)));
   }

   public Style style() {
      return this.style;
   }

   public Text text() {
      return this.text;
   }

   public Integrations integrations() {
      return this.integrations;
   }

   public Conditions conditions() {
      return this.conditions;
   }

   public Actions actions() {
      return this.actions;
   }

   public Storage storage() {
      return this.storage;
   }

   public DataStore data() {
      return this.data;
   }

   public ItemFactory items() {
      return this.items;
   }

   public MenuManager menus() {
      return this.menus;
   }

   public Navigation nav() {
      return this.nav;
   }

   public ChatInput chat() {
      return this.chat;
   }

   public Editor editor() {
      return this.editor;
   }

   public Migrator migrator() {
      return this.migrator;
   }
}
