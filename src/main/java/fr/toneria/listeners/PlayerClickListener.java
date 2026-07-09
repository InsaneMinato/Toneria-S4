package fr.toneria.listeners;

import fr.toneria.Main;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class PlayerClickListener implements Listener {

    private final Main plugin;
    private final NamespacedKey moneyKey;
    private final NamespacedKey banquierKey;

    public PlayerClickListener(Main plugin) {
        this.plugin = plugin;
        this.moneyKey = new NamespacedKey(plugin, "money");
        this.banquierKey = plugin.getPnjManager().getBanquierKey();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerClickEntity(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager villager)) {
            return;
        }

        if (!villager.getPersistentDataContainer().has(banquierKey, PersistentDataType.BYTE)) {
            return;
        }

        event.setCancelled(true);

        Player player = event.getPlayer();
        var teamOpt = plugin.getTeamManager().getTeamOf(player.getUniqueId());
        if (teamOpt.isEmpty()) {
            player.sendMessage(ChatColor.RED + "Tu dois être dans une équipe pour convertir ta monnaie.");
            return;
        }

        long gainedPoints = 0L;
        ItemStack[] contents = player.getInventory().getContents();

        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
                continue;
            }

            ItemMeta meta = item.getItemMeta();
            if (meta == null || !meta.getPersistentDataContainer().has(moneyKey, PersistentDataType.STRING)) {
                continue;
            }

            String type = meta.getPersistentDataContainer().get(moneyKey, PersistentDataType.STRING);
            if (type == null) {
                continue;
            }

            long multiplier = switch (type.toLowerCase()) {
                case "billet" -> 1L;
                case "liasse" -> 10L;
                case "sac" -> 100L;
                default -> 0L;
            };

            if (multiplier <= 0L) {
                continue;
            }

            gainedPoints += (long) item.getAmount() * multiplier;
            player.getInventory().setItem(i, null);
        }

        if (gainedPoints <= 0L) {
            player.sendMessage(ChatColor.YELLOW + "Tu n'as aucun billet, liasse ou sac à convertir.");
            return;
        }

        plugin.getTeamManager().addPoints(teamOpt.get().getName(), gainedPoints);
        plugin.getDataManager().savePoints();
        plugin.getScoreboardManager().updateAll();

        player.sendMessage(ChatColor.GOLD + "Conversion effectuée : " + ChatColor.WHITE + gainedPoints + " point(s).");
    }
}
