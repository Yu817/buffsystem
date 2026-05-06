package com.helloyu.buffsystem.gui;

import com.helloyu.buffsystem.Buff;
import com.helloyu.buffsystem.data.BuffData;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class BuffShopGUI {
    private final Buff plugin;
    private final int pageSize = 45;

    public BuffShopGUI(Buff plugin) {
        this.plugin = plugin;
    }

    public void openShop(Player player, int page) {
        List<BuffData> allBuffs = this.plugin.getBuffManager().getBuffsList();
        int totalPages = allBuffs.isEmpty() ? 0 : (int) Math.ceil(allBuffs.size() / (double) pageSize) - 1;
        page = Math.max(0, Math.min(page, totalPages));

        String title = ChatColor.translateAlternateColorCodes('&', this.plugin.getConfigManager().getBuffConfig().getString("gui.title", "&6&lBuff 商店"));
        int guiSize = this.plugin.getConfigManager().getBuffConfig().getInt("gui.size", 54);
        Inventory inventory = Bukkit.createInventory(null, guiSize, title + " - 第" + (page + 1) + "頁");

        int startIndex = page * pageSize;
        int endIndex = Math.min(startIndex + pageSize, allBuffs.size());

        for (int i = startIndex; i < endIndex; i++) {
            BuffData buffData = allBuffs.get(i);
            ItemStack item = createBuffItem(buffData, player);
            inventory.setItem(i - startIndex, item);
        }

        addControlButtons(inventory, page, totalPages);
        player.openInventory(inventory);
    }

    private ItemStack createBuffItem(BuffData buffData, Player player) {
        ItemStack item = new ItemStack(buffData.getMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(buffData.getName());
            List<String> finalLore = new ArrayList<>(buffData.getLore());

            String priceLine = getPriceLine(buffData);
            if (!priceLine.isEmpty()) {
                finalLore.add(priceLine);
            }
            finalLore.add("");

            // isBuffActive 仍然是我們判斷插件內部狀態的依據
            if (this.plugin.getPlayerBuffManager().isBuffActive(player.getUniqueId(), buffData.getId())) {
                finalLore.add(ChatColor.GREEN + "✓ 已啟用");

                // --- 這是關鍵修正 ---
                // 直接從玩家身上讀取實際的藥水效果剩餘時間
                int remainingSeconds = 0;
                PotionEffect activeEffect = getPrimaryEffectFromPlayer(player, buffData);
                if (activeEffect != null) {
                    // PotionEffect.getDuration() 返回的是剩餘刻數 (ticks)
                    remainingSeconds = activeEffect.getDuration() / 20;
                }

                if (remainingSeconds > 0) {
                    finalLore.add(ChatColor.GRAY + "剩餘時間: " + ChatColor.YELLOW + formatDuration(remainingSeconds));
                }
                // 如果 activeEffect 為 null (例如喝了牛奶)，則不顯示時間，等待下一秒的 checkExpiredBuffs 任務更新狀態
                
            } else {
                boolean hasEnoughVault = (buffData.getPriceVault() <= 0) || (plugin.getEconomyManager().getVaultBalance(player) >= buffData.getPriceVault());
                boolean hasEnoughPoints = (buffData.getPricePoints() <= 0) || (plugin.getEconomyManager().getPointsBalance(player) >= buffData.getPricePoints());

                if (hasEnoughVault && hasEnoughPoints) {
                    finalLore.add(ChatColor.YELLOW + "▶ 點擊購買並啟用");
                } else {
                    if (!hasEnoughVault) {
                        finalLore.add(ChatColor.RED + "✗ 金幣不足");
                    }
                    if (!hasEnoughPoints) {
                        finalLore.add(ChatColor.RED + "✗ 極光幣不足");
                    }
                }
            }

            meta.setLore(finalLore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 從玩家身上獲取指定 Buff 的主要藥水效果。
     * 對於組合包，它會檢查在 buff.yml 中被定義為 'effect' 的那個效果。
     * @return PotionEffect 物件，如果玩家身上沒有該效果則返回 null。
     */
    private PotionEffect getPrimaryEffectFromPlayer(Player player, BuffData buffData) {
        PotionEffectType primaryType = buffData.getEffect();
        if (primaryType == null) return null;

        // 從玩家所有啟用的效果中尋找匹配的類型
        return player.getActivePotionEffects().stream()
                .filter(effect -> effect.getType().equals(primaryType))
                .findFirst()
                .orElse(null);
    }
    
    private String getPriceLine(BuffData buffData) {
        double vaultPrice = buffData.getPriceVault();
        int pointsPrice = buffData.getPricePoints();
        
        if (vaultPrice > 0 && pointsPrice > 0) {
            return ChatColor.GRAY + "價格: " + ChatColor.GOLD + (int)vaultPrice + " 金幣 " + ChatColor.GRAY + "+ " + ChatColor.AQUA + pointsPrice + " 極光幣";
        } else if (vaultPrice > 0) {
            return ChatColor.GRAY + "價格: " + ChatColor.GOLD + (int)vaultPrice + " 金幣";
        } else if (pointsPrice > 0) {
            return ChatColor.GRAY + "價格: " + ChatColor.AQUA + pointsPrice + " 極光幣";
        }
        return "";
    }

    private void addControlButtons(Inventory inventory, int currentPage, int totalPages) {
        ConfigurationSection guiSection = this.plugin.getConfigManager().getBuffConfig().getConfigurationSection("gui");
        if (guiSection == null) return;

        if (currentPage > 0) {
            setButtonItem(inventory, guiSection.getConfigurationSection("previous-page-item"));
        }
        if (currentPage < totalPages) {
            setButtonItem(inventory, guiSection.getConfigurationSection("next-page-item"));
        }
        setButtonItem(inventory, guiSection.getConfigurationSection("close-item"));
        setButtonItem(inventory, guiSection.getConfigurationSection("clear-effects-item"));
    }

    private void setButtonItem(Inventory inv, ConfigurationSection itemSection) {
        if (itemSection == null) return;
        try {
            Material material = Material.valueOf(itemSection.getString("material", "STONE").toUpperCase());
            int slot = itemSection.getInt("slot");
            String name = ChatColor.translateAlternateColorCodes('&', itemSection.getString("name", ""));
            List<String> lore = itemSection.getStringList("lore").stream()
                                           .map(s -> ChatColor.translateAlternateColorCodes('&', s))
                                           .collect(Collectors.toList());

            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(name);
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(slot, item);
        } catch (Exception e) {
            this.plugin.getLogger().warning("讀取 GUI 按鈕設定時出錯: " + itemSection.getName() + " - " + e.getMessage());
        }
    }

    private String formatDuration(int seconds) {
        if (seconds < 0) return "0秒";
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long remainingSeconds = seconds % 60;
        
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("天 ");
        if (hours > 0) sb.append(hours).append("小時 ");
        if (minutes > 0) sb.append(minutes).append("分 ");
        if (remainingSeconds > 0 || sb.length() == 0) sb.append(remainingSeconds).append("秒");
        
        return sb.toString().trim();
    }
}
