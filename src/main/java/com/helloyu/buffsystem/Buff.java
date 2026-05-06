package com.helloyu.buffsystem;

import com.helloyu.buffsystem.command.BuffAdminCommand;
import com.helloyu.buffsystem.command.BuffCommand;
import com.helloyu.buffsystem.config.ConfigManager;
import com.helloyu.buffsystem.gui.BuffShopGUI;
import com.helloyu.buffsystem.listener.GUIListener;
import com.helloyu.buffsystem.listener.PlayerConnectionListener;
import com.helloyu.buffsystem.manager.BuffManager;
import com.helloyu.buffsystem.manager.DatabaseManager; // 新增 import
import com.helloyu.buffsystem.manager.EconomyManager;
import com.helloyu.buffsystem.manager.PlayerBuffManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

public final class Buff extends JavaPlugin {
    private ConfigManager configManager;
    private EconomyManager economyManager;
    private BuffManager buffManager;
    private PlayerBuffManager playerBuffManager;
    private BuffShopGUI buffShopGUI;
    private DatabaseManager databaseManager; // 新增欄位

    @Override
    public void onEnable() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        this.configManager = new ConfigManager(this);
        // --- 初始化 DatabaseManager ---
        this.databaseManager = new DatabaseManager(this);
        
        this.economyManager = new EconomyManager(this);
        this.buffManager = new BuffManager(this);
        this.playerBuffManager = new PlayerBuffManager(this);
        this.buffShopGUI = new BuffShopGUI(this);
        
        Bukkit.getPluginManager().registerEvents(new GUIListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PlayerConnectionListener(this), this);

        getCommand("buff").setExecutor(new BuffCommand(this));
        getCommand("buffadmin").setExecutor(new BuffAdminCommand(this));

        new BukkitRunnable() {
            @Override
            public void run() {
                playerBuffManager.checkExpiredBuffs();
            }
        }.runTaskTimer(this, 20L, 20L);

        getLogger().info("BuffSystem 插件已啟用！");
    }

    @Override
    public void onDisable() {
        // --- 關閉資料庫連線 ---
        if (this.databaseManager != null) {
            this.databaseManager.close();
        }
        getLogger().info("BuffSystem 插件已禁用！");
    }

    // Getters
    public ConfigManager getConfigManager() { return this.configManager; }
    public EconomyManager getEconomyManager() { return this.economyManager; }
    public BuffManager getBuffManager() { return this.buffManager; }
    public PlayerBuffManager getPlayerBuffManager() { return this.playerBuffManager; }
    public BuffShopGUI getBuffShopGUI() { return this.buffShopGUI; }
    public DatabaseManager getDatabaseManager() { return this.databaseManager; } // 新增 Getter
}
