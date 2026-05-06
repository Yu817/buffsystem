package com.helloyu.buffsystem.listener;

import com.helloyu.buffsystem.Buff;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerConnectionListener implements Listener {

    private final Buff plugin;

    public PlayerConnectionListener(Buff plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        // 從資料庫非同步載入他們的 Buff 資料
        plugin.getPlayerBuffManager().loadPlayerFromDatabase(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        
        // 1. 清除玩家身上的藥水效果，防止被 HuskSync 同步
        plugin.getPlayerBuffManager().clearBuffEffectsOnQuit(player);

        // 2. 從記憶體快取中移除玩家的資料，節省資源
        plugin.getPlayerBuffManager().unloadPlayerFromCache(player);
    }
}