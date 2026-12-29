package org.dsmenu;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.File;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.dsmenu.actions.Actions;
import org.dsmenu.conditions.Conditions;
import org.dsmenu.core.DsMenuCommand;
import org.dsmenu.core.Navigation;
import org.dsmenu.data.DataStore;
import org.dsmenu.editor.ChatInput;
import org.dsmenu.editor.Editor;
import org.dsmenu.integrations.Integrations;
import org.dsmenu.menus.ItemFactory;
import org.dsmenu.menus.MenuListener;
import org.dsmenu.menus.MenuManager;
import org.dsmenu.migration.Migrator;
import org.dsmenu.storage.Storage;
import org.dsmenu.util.Tasks;
import org.dsmenu.util.Text;

/**
 * DsMenu: fusión de ArkMenu (editor visual in-game, MiniMessage, migración desde DeluxeMenus)
 * y CommandPanels (diálogos nativos, formularios Bedrock, condiciones lógicas, datos por jugador,
 * componentes de objeto y más acciones/requisitos).
 */
public final class DsMenuPlugin extends JavaPlugin {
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
         for (String r : new String[]{"menus/ejemplo.yml", "menus/tienda.yml", "menus/apodo.yml"}) {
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
      PluginCommand c = this.getCommand("dsmenu");
      if (c != null) {
         DsMenuCommand ex = new DsMenuCommand(this);
         c.setExecutor(ex);
         c.setTabCompleter(ex);
      }

      this.menus.loadAll();
      long every = Math.max(10L, this.getConfig().getLong("data-save-seconds", 60L));
      this.dataSaver = Tasks.asyncTimer(every, every, () -> this.data.saveAsync());
      this.getLogger().info("DsMenu " + this.getPluginMeta().getVersion() + " activado.");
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
      this.integrations.init();
      this.menus.loadAll();
   }

   public String message(String key, String def) {
      return this.getConfig().getString("messages." + key, def);
   }

   public void msg(CommandSender to, String mm) {
      Player p = to instanceof Player pl ? pl : null;
      to.sendMessage(this.text.parse(p, this.getConfig().getString("prefix", "<aqua>DsMenu <dark_gray>» <gray>") + mm));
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
