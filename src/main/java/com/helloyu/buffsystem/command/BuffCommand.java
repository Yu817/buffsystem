package com.helloyu.buffsystem.command;

import com.helloyu.buffsystem.Buff;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BuffCommand implements CommandExecutor {
    private final Buff plugin;

    public BuffCommand(Buff plugin) {
        this.plugin = plugin;
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家执行！");
            return true;
        }
        Player player = (Player) sender;
        if (!player.hasPermission("buff.use")) {
            player.sendMessage(this.plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }
        this.plugin.getBuffShopGUI().openShop(player, 0);
        return true;
    }
}