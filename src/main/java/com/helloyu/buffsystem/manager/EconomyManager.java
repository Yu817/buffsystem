package com.helloyu.buffsystem.manager;

import com.helloyu.buffsystem.Buff;
import net.milkbowl.vault.economy.Economy;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

public class EconomyManager {
    private final Buff plugin;
    private Economy vaultEconomy = null;
    private PlayerPointsAPI playerPointsAPI = null;
    private boolean hasVault = false;
    private boolean hasPlayerPoints = false;

    public EconomyManager(Buff plugin) {
        this.plugin = plugin;
        setupEconomy();
    }

    private void setupEconomy() {
        if (this.plugin.getServer().getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> rsp = this.plugin.getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp != null) {
                this.vaultEconomy = rsp.getProvider();
                this.hasVault = true;
                this.plugin.getLogger().info("成功連接到 Vault 經濟系統");
            }
        }
        Plugin ppPlugin = this.plugin.getServer().getPluginManager().getPlugin("PlayerPoints");
        if (ppPlugin instanceof PlayerPoints) {
            this.playerPointsAPI = ((PlayerPoints) ppPlugin).getAPI();
            this.hasPlayerPoints = true;
            this.plugin.getLogger().info("成功連接到 PlayerPoints 系統");
        }
    }

    // --- 新增方法 ---
    /**
     * 取得玩家的金幣餘額
     */
    public double getVaultBalance(Player player) {
        if (hasVault) {
            return vaultEconomy.getBalance(player);
        }
        return 0;
    }

    // --- 新增方法 ---
    /**
     * 取得玩家的極光幣餘額
     */
    public int getPointsBalance(Player player) {
        if (hasPlayerPoints) {
            return playerPointsAPI.look(player.getUniqueId());
        }
        return 0;
    }

    public boolean hasEnough(Player player, double vaultAmount, int pointsAmount) {
        boolean hasEnoughVault = (vaultAmount <= 0) || (this.hasVault && this.vaultEconomy.has(player, vaultAmount));
        boolean hasEnoughPoints = (pointsAmount <= 0) || (this.hasPlayerPoints && this.playerPointsAPI.look(player.getUniqueId()) >= pointsAmount);
        return hasEnoughVault && hasEnoughPoints;
    }

    public boolean takeMoney(Player player, double vaultAmount, int pointsAmount) {
        if (!hasEnough(player, vaultAmount, pointsAmount)) {
            return false;
        }
        if (vaultAmount > 0) {
            if (!this.hasVault || !this.vaultEconomy.withdrawPlayer(player, vaultAmount).transactionSuccess()) {
                return false;
            }
        }
        if (pointsAmount > 0) {
            if (!this.hasPlayerPoints || !this.playerPointsAPI.take(player.getUniqueId(), pointsAmount)) {
                if (vaultAmount > 0 && this.hasVault) {
                    this.vaultEconomy.depositPlayer(player, vaultAmount);
                }
                return false;
            }
        }
        return true;
    }
}
