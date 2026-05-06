package com.helloyu.buffsystem.manager;

import com.helloyu.buffsystem.Buff;
import com.helloyu.buffsystem.data.BuffData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class PlayerBuffManager {
    private final Buff plugin;
    private final Map<UUID, Set<String>> activeBuffs = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Long>> buffEndTimes = new ConcurrentHashMap<>();
    
    private final Set<UUID> playersLoadingData = ConcurrentHashMap.newKeySet();

    public PlayerBuffManager(Buff plugin) {
        this.plugin = plugin;
    }

    public void loadPlayerFromDatabase(Player player) {
        UUID playerUUID = player.getUniqueId();
        playersLoadingData.add(playerUUID);

        plugin.getDatabaseManager().loadPlayerBuffsAsync(playerUUID).thenAccept(buffs -> {
            plugin.getLogger().info("為玩家 " + player.getName() + " 載入 Buff 資料: " + buffs);
            if (buffs.isEmpty()) {
                playersLoadingData.remove(playerUUID);
                return;
            }

            Set<String> playerActiveBuffs = new HashSet<>(buffs.keySet());
            this.activeBuffs.put(playerUUID, playerActiveBuffs);
            this.buffEndTimes.put(playerUUID, new ConcurrentHashMap<>(buffs));

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (PotionEffect effect : player.getActivePotionEffects()) {
                    player.removePotionEffect(effect.getType());
                }
                reapplyActiveBuffs(player);
                playersLoadingData.remove(playerUUID);
            }, 20L);
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.SEVERE, "[BuffSync] 為玩家 " + player.getName() + " 載入資料時發生嚴重錯誤！", ex);
            playersLoadingData.remove(playerUUID);
            return null;
        });
    }

    public void unloadPlayerFromCache(Player player) {
        UUID playerUUID = player.getUniqueId();
        activeBuffs.remove(playerUUID);
        buffEndTimes.remove(playerUUID);
        playersLoadingData.remove(playerUUID);
    }
    
    public void activateBuff(Player player, BuffData buffData) {
        UUID playerUUID = player.getUniqueId();
        String buffId = buffData.getId();

        Set<String> playerActiveBuffs = this.activeBuffs.computeIfAbsent(playerUUID, k -> new HashSet<>());
        if (playerActiveBuffs.contains(buffId)) {
            player.sendMessage(this.plugin.getConfigManager().getMessage("buff-already-active"));
            return;
        }

        int durationTicks = buffData.getDuration() * 20;
        long endTime = System.currentTimeMillis() + (buffData.getDuration() * 1000L);
        
        if (isComboBuffer(buffId)) {
            applyComboEffects(player, buffData, durationTicks);
        } else {
            applyMainEffect(player, buffData, durationTicks);
        }
        
        playerActiveBuffs.add(buffId);
        this.buffEndTimes.computeIfAbsent(playerUUID, k -> new ConcurrentHashMap<>()).put(buffId, endTime);
        
        plugin.getDatabaseManager().savePlayerBuffAsync(playerUUID, buffId, endTime);

        player.sendMessage(this.plugin.getConfigManager().getMessage("buff-activated").replace("{buff}", buffData.getName()));
    }

    public void reapplyActiveBuffs(Player player) {
        UUID playerUUID = player.getUniqueId();
        Set<String> activeBuffIds = activeBuffs.getOrDefault(playerUUID, Collections.emptySet());
        if (activeBuffIds.isEmpty()) {
            plugin.getLogger().info("玩家 " + player.getName() + " 無活躍 Buff，無需重新應用。");
            return;
        }

        long currentTime = System.currentTimeMillis();
        for (String buffId : new HashSet<>(activeBuffIds)) {
            BuffData buffData = plugin.getBuffManager().getBuff(buffId);
            if (buffData == null) {
                plugin.getLogger().warning("無法為玩家 " + player.getName() + " 找到 Buff 資料: " + buffId);
                continue;
            }
            long endTime = getBuffEndTime(playerUUID, buffId);
            long remainingMillis = endTime - currentTime;
            if (remainingMillis > 0) {
                int remainingTicks = (int) (remainingMillis / 50);
                if (isComboBuffer(buffId)) {
                    applyComboEffects(player, buffData, remainingTicks);
                } else {
                    applyMainEffect(player, buffData, remainingTicks);
                }
                plugin.getLogger().info("為玩家 " + player.getName() + " 重新應用 Buff: " + buffId + ", 剩餘時間: " + remainingMillis + "ms");
                if (isComboBuffer(buffId)) {
                    verifyComboEffects(player, buffData);
                } else {
                    verifyMainEffect(player, buffData);
                }
            } else {
                activeBuffs.get(playerUUID).remove(buffId);
                buffEndTimes.get(playerUUID).remove(buffId);
                plugin.getDatabaseManager().removePlayerBuffAsync(playerUUID, buffId);
                plugin.getLogger().info("移除過期 Buff: player=" + playerUUID + ", buffId=" + buffId);
                player.sendMessage(plugin.getConfigManager().getMessage("buff-expired").replace("{buff}", buffData.getName()));
            }
        }
    }

    public void checkExpiredBuffs() {
        long currentTime = System.currentTimeMillis();
        for (UUID playerUUID : this.buffEndTimes.keySet()) {
            if (playersLoadingData.contains(playerUUID)) {
                continue;
            }

            Player player = Bukkit.getPlayer(playerUUID);
            if (player == null || !player.isOnline()) {
                continue;
            }

            Map<String, Long> playerEndTimes = this.buffEndTimes.get(playerUUID);
            if (playerEndTimes == null) continue;

            Iterator<Map.Entry<String, Long>> iterator = playerEndTimes.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, Long> buffEntry = iterator.next();
                String buffId = buffEntry.getKey();
                long endTime = buffEntry.getValue();

                if (currentTime >= endTime) {
                    Set<String> playerActiveBuffs = this.activeBuffs.get(playerUUID);
                    if (playerActiveBuffs != null) {
                        playerActiveBuffs.remove(buffId);
                    }
                    iterator.remove();
                    plugin.getDatabaseManager().removePlayerBuffAsync(playerUUID, buffId);

                    BuffData buffData = plugin.getBuffManager().getBuff(buffId);
                    if (buffData != null) {
                        player.sendMessage(plugin.getConfigManager().getMessage("buff-expired").replace("{buff}", buffData.getName()));
                    }
                }
            }
        }
    }

    public void clearBuffEffectsOnQuit(Player player) {
        UUID playerUUID = player.getUniqueId();
        Set<String> activeBuffIds = activeBuffs.getOrDefault(playerUUID, Collections.emptySet());
        if (activeBuffIds.isEmpty()) return;
        for (String buffId : new HashSet<>(activeBuffIds)) {
            BuffData buffData = plugin.getBuffManager().getBuff(buffId);
            if (buffData == null) continue;
            if (isComboBuffer(buffId)) {
                removeComboEffects(player, buffData);
            } else {
                if (buffData.getEffect() != null) {
                    player.removePotionEffect(buffData.getEffect());
                }
            }
            plugin.getLogger().info("為玩家 " + player.getName() + " 清除 Buff 效果: " + buffId);
        }
    }

    public void clearAllBuffs(Player player) {
        UUID playerUUID = player.getUniqueId();
        Set<String> activeBuffIds = activeBuffs.getOrDefault(playerUUID, Collections.emptySet());
        if (activeBuffIds.isEmpty()) {
            player.sendMessage(plugin.getConfigManager().getMessage("no-buffs-to-clear"));
            return;
        }

        for (String buffId : new HashSet<>(activeBuffIds)) {
            BuffData buffData = plugin.getBuffManager().getBuff(buffId);
            if (buffData == null) continue;
            if (isComboBuffer(buffId)) {
                removeComboEffects(player, buffData);
            } else {
                if (buffData.getEffect() != null) {
                    player.removePotionEffect(buffData.getEffect());
                }
            }
            plugin.getLogger().info("為玩家 " + player.getName() + " 清除 Buff 效果: " + buffId);
        }

        activeBuffs.remove(playerUUID);
        buffEndTimes.remove(playerUUID);

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String deleteSQL = "DELETE FROM player_active_buffs WHERE player_uuid = ?";
            try (Connection conn = plugin.getDatabaseManager().getDataSource().getConnection();
                 PreparedStatement ps = conn.prepareStatement(deleteSQL)) {
                ps.setString(1, playerUUID.toString());
                int rowsAffected = ps.executeUpdate();
                plugin.getLogger().info("為玩家 " + playerUUID + " 清除所有 Buff 資料庫記錄，影響行數: " + rowsAffected);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "無法為玩家 " + playerUUID + " 清除資料庫中的 Buff 記錄！", e);
            }
        });

        player.sendMessage(plugin.getConfigManager().getMessage("buffs-cleared"));
    }
    
    private void applyMainEffect(Player player, BuffData buffData, int durationTicks) {
        if (buffData.getEffect() != null) {
            player.addPotionEffect(new PotionEffect(buffData.getEffect(), durationTicks, buffData.getAmplifier(), false, false, true));
        }
    }

    private void verifyMainEffect(Player player, BuffData buffData) {
        if (buffData.getEffect() != null && !player.hasPotionEffect(buffData.getEffect())) {
            plugin.getLogger().warning("玩家 " + player.getName() + " 未成功應用 Buff 效果: " + buffData.getId());
            applyMainEffect(player, buffData, buffData.getDuration() * 20);
        }
    }

    private void applyComboEffects(Player player, BuffData buffData, int durationTicks) {
        String buffId = buffData.getId();
        switch (buffId) {
            case "warrior_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.INCREASE_DAMAGE, durationTicks, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, durationTicks, 0));
                break;
            case "miner_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.FAST_DIGGING, durationTicks, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 0));
                break;
            case "explorer_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP, durationTicks, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, durationTicks, 0));
                break;
            case "pvp_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.INCREASE_DAMAGE, durationTicks, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, durationTicks, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, durationTicks, 1));
                break;
            case "ocean_lord_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.INCREASE_DAMAGE, durationTicks, 0));
                break;
            case "nether_walker_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, durationTicks, 0));
                break;
            case "master_farmer_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.FAST_DIGGING, durationTicks, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, durationTicks, 0));
                break;
            case "titans_aegis_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, durationTicks, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, durationTicks, 3));
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, durationTicks, 0));
                break;
            case "sky_dancer_combo":
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, durationTicks, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP, durationTicks, 1));
                break;
        }
    }

    private void verifyComboEffects(Player player, BuffData buffData) {
        String buffId = buffData.getId();
        boolean hasAllEffects = true;
        switch (buffId) {
            case "warrior_combo":
                if (!player.hasPotionEffect(PotionEffectType.INCREASE_DAMAGE) ||
                    !player.hasPotionEffect(PotionEffectType.DAMAGE_RESISTANCE) ||
                    !player.hasPotionEffect(PotionEffectType.REGENERATION)) {
                    hasAllEffects = false;
                }
                break;
            case "miner_combo":
                if (!player.hasPotionEffect(PotionEffectType.FAST_DIGGING) ||
                    !player.hasPotionEffect(PotionEffectType.NIGHT_VISION) ||
                    !player.hasPotionEffect(PotionEffectType.SPEED)) {
                    hasAllEffects = false;
                }
                break;
            case "explorer_combo":
                if (!player.hasPotionEffect(PotionEffectType.SPEED) ||
                    !player.hasPotionEffect(PotionEffectType.JUMP) ||
                    !player.hasPotionEffect(PotionEffectType.NIGHT_VISION) ||
                    !player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
                    hasAllEffects = false;
                }
                break;
            case "pvp_combo":
                if (!player.hasPotionEffect(PotionEffectType.INCREASE_DAMAGE) ||
                    !player.hasPotionEffect(PotionEffectType.DAMAGE_RESISTANCE) ||
                    !player.hasPotionEffect(PotionEffectType.SPEED) ||
                    !player.hasPotionEffect(PotionEffectType.ABSORPTION)) {
                    hasAllEffects = false;
                }
                break;
            case "ocean_lord_combo":
                if (!player.hasPotionEffect(PotionEffectType.WATER_BREATHING) ||
                    !player.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE) ||
                    !player.hasPotionEffect(PotionEffectType.NIGHT_VISION) ||
                    !player.hasPotionEffect(PotionEffectType.INCREASE_DAMAGE)) {
                    hasAllEffects = false;
                }
                break;
            case "nether_walker_combo":
                if (!player.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE) ||
                    !player.hasPotionEffect(PotionEffectType.SPEED) ||
                    !player.hasPotionEffect(PotionEffectType.DAMAGE_RESISTANCE)) {
                    hasAllEffects = false;
                }
                break;
            case "master_farmer_combo":
                if (!player.hasPotionEffect(PotionEffectType.FAST_DIGGING) ||
                    !player.hasPotionEffect(PotionEffectType.SPEED) ||
                    !player.hasPotionEffect(PotionEffectType.LUCK)) {
                    hasAllEffects = false;
                }
                break;
            case "titans_aegis_combo":
                if (!player.hasPotionEffect(PotionEffectType.DAMAGE_RESISTANCE) ||
                    !player.hasPotionEffect(PotionEffectType.ABSORPTION) ||
                    !player.hasPotionEffect(PotionEffectType.REGENERATION)) {
                    hasAllEffects = false;
                }
                break;
            case "sky_dancer_combo":
                if (!player.hasPotionEffect(PotionEffectType.SLOW_FALLING) ||
                    !player.hasPotionEffect(PotionEffectType.NIGHT_VISION) ||
                    !player.hasPotionEffect(PotionEffectType.JUMP)) {
                    hasAllEffects = false;
                }
                break;
        }
        if (!hasAllEffects) {
            plugin.getLogger().warning("玩家 " + player.getName() + " 未成功應用組合 Buff 效果: " + buffId);
            applyComboEffects(player, buffData, buffData.getDuration() * 20);
        }
    }

    private void removeComboEffects(Player player, BuffData buffData) {
        String buffId = buffData.getId();
        switch (buffId) {
            case "warrior_combo":
                player.removePotionEffect(PotionEffectType.INCREASE_DAMAGE);
                player.removePotionEffect(PotionEffectType.DAMAGE_RESISTANCE);
                player.removePotionEffect(PotionEffectType.REGENERATION);
                break;
            case "miner_combo":
                player.removePotionEffect(PotionEffectType.FAST_DIGGING);
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
                player.removePotionEffect(PotionEffectType.SPEED);
                break;
            case "explorer_combo":
                player.removePotionEffect(PotionEffectType.SPEED);
                player.removePotionEffect(PotionEffectType.JUMP);
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
                player.removePotionEffect(PotionEffectType.SLOW_FALLING);
                break;
            case "pvp_combo":
                player.removePotionEffect(PotionEffectType.INCREASE_DAMAGE);
                player.removePotionEffect(PotionEffectType.DAMAGE_RESISTANCE);
                player.removePotionEffect(PotionEffectType.SPEED);
                player.removePotionEffect(PotionEffectType.ABSORPTION);
                break;
            case "ocean_lord_combo":
                player.removePotionEffect(PotionEffectType.WATER_BREATHING);
                player.removePotionEffect(PotionEffectType.DOLPHINS_GRACE);
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
                player.removePotionEffect(PotionEffectType.INCREASE_DAMAGE);
                break;
            case "nether_walker_combo":
                player.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
                player.removePotionEffect(PotionEffectType.SPEED);
                player.removePotionEffect(PotionEffectType.DAMAGE_RESISTANCE);
                break;
            case "master_farmer_combo":
                player.removePotionEffect(PotionEffectType.FAST_DIGGING);
                player.removePotionEffect(PotionEffectType.SPEED);
                player.removePotionEffect(PotionEffectType.LUCK);
                break;
            case "titans_aegis_combo":
                player.removePotionEffect(PotionEffectType.DAMAGE_RESISTANCE);
                player.removePotionEffect(PotionEffectType.ABSORPTION);
                player.removePotionEffect(PotionEffectType.REGENERATION);
                break;
            case "sky_dancer_combo":
                player.removePotionEffect(PotionEffectType.SLOW_FALLING);
                player.removePotionEffect(PotionEffectType.NIGHT_VISION);
                player.removePotionEffect(PotionEffectType.JUMP);
                break;
        }
    }

    public boolean isBuffActive(UUID playerUUID, String buffId) {
        return this.activeBuffs.getOrDefault(playerUUID, Collections.emptySet()).contains(buffId);
    }

    public long getBuffEndTime(UUID playerUUID, String buffId) {
        return this.buffEndTimes.getOrDefault(playerUUID, Collections.emptyMap()).getOrDefault(buffId, 0L);
    }

    private boolean isComboBuffer(String buffId) {
        return buffId.endsWith("_combo");
    }
}