package fr.toneria.managers;

import fr.toneria.Main;
import fr.toneria.models.Team;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Gère la persistance des trois fichiers YAML :
 *   teams.yml   → équipes (nom, couleur, vies, membres, base)
 *   money.yml   → argent par équipe
 *   points.yml  → points par équipe
 */
public class DataManager {

    private final Main plugin;

    private final File teamsFile;
    private final File moneyFile;
    private final File pointsFile;

    public DataManager(Main plugin) {
        this.plugin = plugin;
        File dir = plugin.getDataFolder();
        dir.mkdirs();
        teamsFile  = new File(dir, "teams.yml");
        moneyFile  = new File(dir, "money.yml");
        pointsFile = new File(dir, "points.yml");
    }

    public void saveAll() {
        saveTeams();
        saveMoney();
        savePoints();
    }

    /** teams.yml */
    public void saveTeams() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Team team : plugin.getTeamManager().getTeams()) {
            String key = "teams." + team.getName();
            cfg.set(key + ".color", team.getColor().name());
            cfg.set(key + ".lives", team.getLives());
            if (team.hasBase()) cfg.set(key + ".base", team.getBaseLocation());
            List<String> uuids = team.getMembers().stream().map(UUID::toString).toList();
            cfg.set(key + ".members", uuids);
        }
        write(teamsFile, cfg, "teams.yml");
    }

    /** money.yml */
    public void saveMoney() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Team team : plugin.getTeamManager().getTeams()) {
            cfg.set("money." + team.getName(), plugin.getTeamManager().getMoney(team.getName()));
        }
        write(moneyFile, cfg, "money.yml");
    }

    /** points.yml */
    public void savePoints() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Team team : plugin.getTeamManager().getTeams()) {
            cfg.set("points." + team.getName(), plugin.getTeamManager().getPoints(team.getName()));
        }
        write(pointsFile, cfg, "points.yml");
    }


    public void loadAll() {
        loadTeams();
        loadMoney();
        loadPoints();
    }

    public void loadTeams() {
        if (!teamsFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(teamsFile);

        if (!cfg.isConfigurationSection("teams")) return;
        for (String name : cfg.getConfigurationSection("teams").getKeys(false)) {
            String colorName = cfg.getString("teams." + name + ".color", "WHITE");
            int lives = cfg.getInt("teams." + name + ".lives",
                    plugin.getConfig().getInt("team_lives", 10));

            ChatColor color;
            try { color = ChatColor.valueOf(colorName); }
            catch (IllegalArgumentException e) { color = ChatColor.WHITE; }

            Team team = new Team(name, color, lives);

            String base = cfg.getString("teams." + name + ".base", null);
            if (base != null) team.setBaseLocation(base);

            List<String> uuids = cfg.getStringList("teams." + name + ".members");
            for (String s : uuids) {
                try { team.addMember(UUID.fromString(s)); }
                catch (IllegalArgumentException ignored) {}
            }

            plugin.getTeamManager().registerTeam(team);
        }
        plugin.getLogger().info("[Toneria] teams.yml chargé — " + plugin.getTeamManager().getTeams().size() + " équipe(s).");
    }

    public void loadMoney() {
        if (!moneyFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(moneyFile);
        if (!cfg.isConfigurationSection("money")) return;
        for (String name : cfg.getConfigurationSection("money").getKeys(false)) {
            long value = cfg.getLong("money." + name, 0);
            plugin.getTeamManager().setMoney(name, value);
        }
    }
    public void loadPoints() {
        if (!pointsFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(pointsFile);
        if (!cfg.isConfigurationSection("points")) return;
        for (String name : cfg.getConfigurationSection("points").getKeys(false)) {
            long value = cfg.getLong("points." + name, 0);
            plugin.getTeamManager().setPoints(name, value);
        }
    }
    private void write(File file, YamlConfiguration cfg, String label) {
        try { cfg.save(file); }
        catch (IOException e) { plugin.getLogger().severe("[Toneria] Erreur sauvegarde " + label + " : " + e.getMessage()); }
    }
}
