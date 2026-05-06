package com.helloyu.buffsystem.config;

import com.helloyu.buffsystem.Buff;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public class ConfigManager {
    private final Buff plugin;
    private FileConfiguration buffConfig;
    private File buffConfigFile;

    public ConfigManager(Buff plugin) {
        this.plugin = plugin;
        setupConfigs();
    }

    private void setupConfigs() {
        this.buffConfigFile = new File(this.plugin.getDataFolder(), "buff.yml");
        if (!this.buffConfigFile.exists()) {
            this.plugin.saveResource("buff.yml", false);
        }
        this.buffConfig = YamlConfiguration.loadConfiguration(this.buffConfigFile);
    }

    public FileConfiguration getBuffConfig() {
        return this.buffConfig;
    }

    public void reloadBuffConfig() {
        this.buffConfig = YamlConfiguration.loadConfiguration(this.buffConfigFile);
    }

    public void saveBuffConfig() {
        try {
            this.buffConfig.save(this.buffConfigFile);
        } catch (IOException e) {
            this.plugin.getLogger().log(Level.SEVERE, "无法保存buff.yml配置文件", e);
        }
    }

    public String getMessage(String key) {
        return this.buffConfig.getString("messages." + key, "§c消息未找到: " + key).replace("&", "§");
    }

    public String getCurrencyType() {
        return this.buffConfig.getString("currency-type", "vault");
    }
}
