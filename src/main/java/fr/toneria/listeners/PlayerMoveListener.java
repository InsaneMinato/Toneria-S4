package fr.toneria.listeners;

import fr.toneria.Main;
import fr.toneria.models.Team;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

public class PlayerMoveListener implements Listener {

    private final Main plugin;

    public PlayerMoveListener(Main plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to   = event.getTo();
        Location from = event.getFrom();
        if (to == null) return;

        if (to.getBlockX() == from.getBlockX()
                && to.getBlockY() == from.getBlockY()
                && to.getBlockZ() == from.getBlockZ()) return;

        Player player = event.getPlayer();
        var playerTeamOpt = plugin.getTeamManager().getTeamOf(player.getUniqueId());
        int radius = plugin.getConfig().getInt("base_protection_radius", 100);

        for (Team team : plugin.getTeamManager().getTeams()) {
            if (!team.hasBase() || team.isEliminated()) continue;

            if (playerTeamOpt.isPresent() && playerTeamOpt.get().getName().equals(team.getName())) continue;

            Location base = plugin.getTeamManager().decodeBase(team);
            if (base == null) continue;
            if (!base.getWorld().equals(to.getWorld())) continue;

            if (to.distanceSquared(base) <= (double) radius * radius) {
                event.setCancelled(true);
                player.teleport(from);
                player.sendMessage(ChatColor.RED + "Zone protégée — Base de " + team.getDisplayName()
                        + ChatColor.RED + " !");
                return;
            }
        }
    }
}
