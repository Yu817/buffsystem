package com.helloyu.buffsystem.command;

import com.helloyu.buffsystem.Buff;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public class BuffAdminCommand implements CommandExecutor {
    private final Buff plugin;

    public BuffAdminCommand(Buff plugin) {
        this.plugin = plugin;
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("buff.admin")) {
            sender.sendMessage(this.plugin.getConfigManager().getMessage("no-permission"));
            return true;
        } else if (args.length == 0) {
            sendHelpMessage(sender);
            return true;
        } else {
            String lowerCase = args[0].toLowerCase();
            if (lowerCase.equals("reload")) {
                handleReload(sender);
            } else {
                sendHelpMessage(sender);
            }
            return true;
        }
    }

    private void sendHelpMessage(CommandSender sender) {
        sender.sendMessage("§6===== Buff管理员命令 =====");
        sender.sendMessage("§e/buffadmin reload §7- 重载配置文件");
    }

    private void handleReload(CommandSender sender) {
        try {
            this.plugin.getConfigManager().reloadBuffConfig();
            this.plugin.getBuffManager().reloadBuffs();
            sender.sendMessage(this.plugin.getConfigManager().getMessage("reload-success"));
        } catch (Exception e) {
            sender.sendMessage("§c重载配置时出错: " + e.getMessage());
            this.plugin.getLogger().warning("重载配置时出错: " + e.getMessage());
        }
    }
}