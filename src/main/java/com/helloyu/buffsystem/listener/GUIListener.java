package com.helloyu.buffsystem.listener;

import com.helloyu.buffsystem.Buff;
import com.helloyu.buffsystem.data.BuffData;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class GUIListener implements Listener {
    private final Buff plugin;

    public GUIListener(Buff plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;

        String viewTitle = event.getView().getTitle();
        String configTitle = ChatColor.translateAlternateColorCodes('&', plugin.getConfigManager().getBuffConfig().getString("gui.title", "一個不可能匹配的標題"));

        if (!viewTitle.startsWith(configTitle)) {
            return;
        }

        event.setCancelled(true);

        Player player = (Player) event.getWhoClicked();
        ItemStack clickedItem = event.getCurrentItem();
        if (clickedItem == null || !clickedItem.hasItemMeta()) return;

        String itemName = clickedItem.getItemMeta().getDisplayName();
        int currentPage = getPageFromTitle(viewTitle);

        if (isControlButton(itemName)) {
            handleControlClick(player, itemName, currentPage);
        } else if (event.getSlot() < 45 && event.isLeftClick()) {
            handleBuffPurchase(player, event.getSlot(), currentPage);
        }
    }

    private int getPageFromTitle(String title) {
        if (title.contains(" - 第")) {
            try {
                String pageStr = title.substring(title.lastIndexOf("第") + 1, title.lastIndexOf("頁"));
                return Integer.parseInt(pageStr) - 1;
            } catch (Exception e) {
                // Fallback
            }
        }
        return 0;
    }

    private boolean isControlButton(String itemName) {
        ConfigurationSection guiSection = plugin.getConfigManager().getBuffConfig().getConfigurationSection("gui");
        if (guiSection == null) return false;

        String prevPageName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("previous-page-item.name", ""));
        String nextPageName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("next-page-item.name", ""));
        String closeName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("close-item.name", ""));
        String clearEffectsName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("clear-effects-item.name", ""));

        return itemName.equals(prevPageName) || itemName.equals(nextPageName) || itemName.equals(closeName) || itemName.equals(clearEffectsName);
    }

    private void handleControlClick(Player player, String itemName, int currentPage) {
        ConfigurationSection guiSection = plugin.getConfigManager().getBuffConfig().getConfigurationSection("gui");
        if (guiSection == null) return;

        String prevPageName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("previous-page-item.name", ""));
        String nextPageName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("next-page-item.name", ""));
        String closeName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("close-item.name", ""));
        String clearEffectsName = ChatColor.translateAlternateColorCodes('&', guiSection.getString("clear-effects-item.name", ""));

        if (itemName.equals(prevPageName) && currentPage > 0) {
            plugin.getBuffShopGUI().openShop(player, currentPage - 1);
        } else if (itemName.equals(nextPageName)) {
            plugin.getBuffShopGUI().openShop(player, currentPage + 1);
        } else if (itemName.equals(closeName)) {
            player.closeInventory();
        } else if (itemName.equals(clearEffectsName)) {
            // 修正：調用 PlayerBuffManager.clearAllBuffs 來清除所有 Buff
            plugin.getPlayerBuffManager().clearAllBuffs(player);
            // 刷新 GUI 以顯示更新後的狀態
            plugin.getBuffShopGUI().openShop(player, currentPage);
        }
    }

    private void handleBuffPurchase(Player player, int slot, int page) {
        int buffIndex = (page * 45) + slot;
        List<BuffData> allBuffs = plugin.getBuffManager().getBuffsList();
        if (buffIndex >= allBuffs.size()) return;

        BuffData buffData = allBuffs.get(buffIndex);

        if (plugin.getPlayerBuffManager().isBuffActive(player.getUniqueId(), buffData.getId())) {
            player.sendMessage(plugin.getConfigManager().getMessage("buff-already-active"));
            return;
        }
        
        double vaultPrice = buffData.getPriceVault();
        int pointsPrice = buffData.getPricePoints();

        if (!plugin.getEconomyManager().hasEnough(player, vaultPrice, pointsPrice)) {
            if (vaultPrice > 0 && plugin.getEconomyManager().getVaultBalance(player) < vaultPrice) {
                String msg = plugin.getConfigManager().getMessage("insufficient-vault")
                    .replace("{required}", String.valueOf((int)vaultPrice))
                    .replace("{current}", String.valueOf((int)plugin.getEconomyManager().getVaultBalance(player)));
                player.sendMessage(msg);
            }
            if (pointsPrice > 0 && plugin.getEconomyManager().getPointsBalance(player) < pointsPrice) {
                String msg = plugin.getConfigManager().getMessage("insufficient-points")
                    .replace("{required}", String.valueOf(pointsPrice))
                    .replace("{current}", String.valueOf(plugin.getEconomyManager().getPointsBalance(player)));
                player.sendMessage(msg);
            }
            return;
        }

        if (plugin.getEconomyManager().takeMoney(player, vaultPrice, pointsPrice)) {
            plugin.getPlayerBuffManager().activateBuff(player, buffData);
            plugin.getBuffShopGUI().openShop(player, page);
        } else {
            player.sendMessage(plugin.getConfigManager().getMessage("purchase-failed"));
        }
    }
}