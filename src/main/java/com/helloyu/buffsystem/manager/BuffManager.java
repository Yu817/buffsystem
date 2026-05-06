package com.helloyu.buffsystem.manager;

import com.helloyu.buffsystem.Buff;
import com.helloyu.buffsystem.data.BuffData;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.potion.PotionEffectType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class BuffManager {
    private final Buff plugin;
    private final Map<String, BuffData> buffs = new HashMap<>();

    public BuffManager(Buff plugin) {
        this.plugin = plugin;
        loadBuffs();
    }

    public void loadBuffs() {
        this.buffs.clear();
        ConfigurationSection buffsSection = this.plugin.getConfigManager().getBuffConfig().getConfigurationSection("buffs");
        if (buffsSection == null) {
            this.plugin.getLogger().warning("設定檔中未找到 'buffs' 區塊！");
            return;
        }
        for (String buffId : buffsSection.getKeys(false)) {
            ConfigurationSection buffSection = buffsSection.getConfigurationSection(buffId);
            if (buffSection != null) {
                try {
                    String name = buffSection.getString("name", "§f未命名Buff").replace("&", "§");
                    String materialName = buffSection.getString("material", "STONE");
                    String effectName = buffSection.getString("effect", "SPEED");
                    int amplifier = buffSection.getInt("amplifier", 0);
                    int duration = buffSection.getInt("duration", 600);
                    // 讀取新的價格欄位
                    double priceVault = buffSection.getDouble("price-vault", 0);
                    int pricePoints = buffSection.getInt("price-points", 0);
                    List<String> lore = buffSection.getStringList("lore").stream()
                                                   .map(s -> s.replace("&", "§"))
                                                   .collect(Collectors.toList());

                    Material material;
                    try {
                        material = Material.valueOf(materialName.toUpperCase());
                    } catch (IllegalArgumentException e) {
                        this.plugin.getLogger().warning("無效的材質名稱: " + materialName + " (Buff ID: " + buffId + ")");
                        material = Material.STONE;
                    }

                    PotionEffectType effect = PotionEffectType.getByName(effectName.toUpperCase());
                    if (effect == null && !buffId.endsWith("_combo")) {
                        this.plugin.getLogger().warning("無效的藥水效果: " + effectName + " (Buff ID: " + buffId + ")");
                        effect = PotionEffectType.SPEED; // Fallback
                    }

                    BuffData buffData = new BuffData(buffId, name, material, effect, amplifier, duration, priceVault, pricePoints, lore);
                    this.buffs.put(buffId, buffData);
                } catch (Exception e) {
                    this.plugin.getLogger().warning("載入 Buff 設定時發生錯誤: " + buffId + " - " + e.getMessage());
                }
            }
        }
        this.plugin.getLogger().info("已載入 " + this.buffs.size() + " 個 Buff 設定");
    }

    public BuffData getBuff(String id) {
        return this.buffs.get(id);
    }

    public List<BuffData> getBuffsList() {
        return new ArrayList<>(this.buffs.values());
    }

    public void reloadBuffs() {
        loadBuffs();
    }
}