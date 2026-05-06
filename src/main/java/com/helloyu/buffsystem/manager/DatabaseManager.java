package com.helloyu.buffsystem.manager;

import com.helloyu.buffsystem.Buff;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

public class DatabaseManager {

    private final Buff plugin;
    private HikariDataSource dataSource;
    private final String TABLE_NAME = "player_active_buffs";

    public DatabaseManager(Buff plugin) {
        this.plugin = plugin;
        setupDatabase();
    }

    private void setupDatabase() {
        ConfigurationSection dbConfig = plugin.getConfigManager().getBuffConfig().getConfigurationSection("database");
        if (dbConfig == null || !dbConfig.getBoolean("enabled", false)) {
            plugin.getLogger().warning("MySQL 未啟用或設定不存在，插件將無法跨服同步！");
            return;
        }

        HikariConfig config = new HikariConfig();
        String jdbcUrl = "jdbc:mysql://" + dbConfig.getString("host") + ":" + dbConfig.getInt("port") + "/" + dbConfig.getString("database") + "?useSSL=false&autoReconnect=true&characterEncoding=utf-8";
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(dbConfig.getString("username"));
        config.setPassword(dbConfig.getString("password"));
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.setMaximumPoolSize(dbConfig.getInt("pool-settings.maximum-pool-size", 10));
        config.setMinimumIdle(dbConfig.getInt("pool-settings.minimum-idle", 10));
        config.setConnectionTimeout(dbConfig.getInt("pool-settings.connection-timeout", 30000));

        try {
            this.dataSource = new HikariDataSource(config);
            plugin.getLogger().info("MySQL 資料庫連線池已成功建立！");
            createTableIfNotExists();
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "無法建立 MySQL 資料庫連線池！請檢查您的設定。", e);
        }
    }

    private void createTableIfNotExists() {
        String createTableSQL = "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " ("
                + "player_uuid VARCHAR(36) NOT NULL,"
                + "buff_id VARCHAR(255) NOT NULL,"
                + "end_time BIGINT NOT NULL,"
                + "PRIMARY KEY (player_uuid, buff_id)"
                + ");";
        
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(createTableSQL)) {
            ps.execute();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "無法建立資料表 '" + TABLE_NAME + "'！", e);
        }
    }

    public CompletableFuture<Map<String, Long>> loadPlayerBuffsAsync(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            Map<String, Long> buffs = new HashMap<>();
            String selectSQL = "SELECT buff_id, end_time FROM " + TABLE_NAME + " WHERE player_uuid = ? AND end_time > ?";
            try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(selectSQL)) {
                ps.setString(1, playerUUID.toString());
                ps.setLong(2, System.currentTimeMillis());
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    buffs.put(rs.getString("buff_id"), rs.getLong("end_time"));
                }
            } catch (SQLException e) {
                throw new RuntimeException("無法從資料庫載入玩家 " + playerUUID + " 的 Buff 資料！", e);
            }
            return buffs;
        });
    }

    public void savePlayerBuffAsync(UUID playerUUID, String buffId, long endTime) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String upsertSQL = "INSERT INTO " + TABLE_NAME + " (player_uuid, buff_id, end_time) VALUES (?, ?, ?) "
                             + "ON DUPLICATE KEY UPDATE end_time = ?";
            try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(upsertSQL)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, buffId);
                ps.setLong(3, endTime);
                ps.setLong(4, endTime);
                int rowsAffected = ps.executeUpdate();
                plugin.getLogger().info("儲存 Buff: player=" + playerUUID + ", buffId=" + buffId + ", rowsAffected=" + rowsAffected);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "無法儲存玩家 " + playerUUID + " 的 Buff '" + buffId + "' 至資料庫！", e);
            }
        });
    }

    public void removePlayerBuffAsync(UUID playerUUID, String buffId) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String deleteSQL = "DELETE FROM " + TABLE_NAME + " WHERE player_uuid = ? AND buff_id = ?";
            try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(deleteSQL)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, buffId);
                int rowsAffected = ps.executeUpdate();
                plugin.getLogger().info("移除 Buff: player=" + playerUUID + ", buffId=" + buffId + ", rowsAffected=" + rowsAffected);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "無法從資料庫移除玩家 " + playerUUID + " 的 Buff '" + buffId + "'！", e);
            }
        });
    }

    public HikariDataSource getDataSource() {
        return dataSource;
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            plugin.getLogger().info("MySQL 資料庫連線池已關閉。");
        }
    }
}