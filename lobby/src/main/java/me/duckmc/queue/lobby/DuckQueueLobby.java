package me.duckmc.queue.lobby;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

public class DuckQueueLobby extends JavaPlugin implements Listener {

    private static final String CHANNEL = "duckqueue:control";
    private static final String MENU_TITLE = "§8Gerenciar fila";

    @Override
    public void onEnable() {
        getServer().getMessenger()
                .registerOutgoingPluginChannel(this, CHANNEL);

        getServer().getPluginManager().registerEvents(this, this);

        getLogger().info("DuckQueue Lobby iniciado!");
    }

    @Override
    public void onDisable() {
        getServer().getMessenger()
                .unregisterOutgoingPluginChannel(this, CHANNEL);
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando só pode ser usado por jogadores.");
            return true;
        }

        if (!player.hasPermission("duckqueue.admin")) {
            player.sendMessage("§cVocê não tem permissão.");
            return true;
        }

        openMenu(player);
        return true;
    }

    private void openMenu(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 27, MENU_TITLE);

        inventory.setItem(10, createItem(
                Material.LIME_WOOL,
                "§aAbrir para todos",
                "§7Todos podem entrar na fila."
        ));

        inventory.setItem(12, createItem(
                Material.BLUE_WOOL,
                "§bAbrir somente para VIPs",
                "§7Apenas VIPs podem entrar."
        ));

        inventory.setItem(14, createItem(
                Material.ORANGE_WOOL,
                "§6Somente administradores",
                "§7Apenas administradores podem entrar."
        ));

        inventory.setItem(16, createItem(
                Material.RED_WOOL,
                "§cFechar fila",
                "§7Impede novas entradas."
        ));

        player.openInventory(inventory);
    }

    private ItemStack createItem(
            Material material,
            String name,
            String description
    ) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(List.of(description));
            item.setItemMeta(meta);
        }

        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!MENU_TITLE.equals(event.getView().getTitle())) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        if (!player.hasPermission("duckqueue.admin")) {
            player.closeInventory();
            return;
        }

        String mode = switch (event.getRawSlot()) {
            case 10 -> "ALL";
            case 12 -> "VIP";
            case 14 -> "ADMINS";
            case 16 -> "CLOSED";
            default -> null;
        };

        if (mode == null) {
            return;
        }

        sendMode(player, mode);
        player.closeInventory();
        player.sendMessage("§b[DuckQueue] §aConfiguração enviada: §f" + mode);
    }

    private void sendMode(Player player, String mode) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);

            out.writeUTF("MODE|" + mode);

            player.sendPluginMessage(this, CHANNEL, bytes.toByteArray());

        } catch (IOException exception) {
            getLogger().warning("Não foi possível enviar o modo da fila.");
        }
    }
}
