package fr.toneria.managers;

import fr.toneria.Main;
import fr.toneria.models.Team;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

import java.util.*;

public class TeamManager {

    private final Main plugin;

    private final Map<String, Team> teams = new LinkedHashMap<>();

    private final Map<String, Long> money = new HashMap<>();

    private final Map<String, Long> points = new HashMap<>();

    public TeamManager(Main plugin) {
        this.plugin = plugin;
    }


    public void registerTeam(Team team) {
        teams.put(team.getName().toLowerCase(), team);
        money.putIfAbsent(team.getName().toLowerCase(), 0L);
        points.putIfAbsent(team.getName().toLowerCase(), 0L);
        refreshTab();
    }

    public Team createTeam(String name, ChatColor color, int lives) {
        Team team = new Team(name, color, lives);
        registerTeam(team);
        return team;
    }


    public Collection<Team> getTeams()                { return teams.values(); }
    public Optional<Team>   getTeam(String name)      { return Optional.ofNullable(teams.get(name.toLowerCase())); }

    public Optional<Team> getTeamOf(UUID uuid) {
        return teams.values().stream().filter(t -> t.hasMember(uuid)).findFirst();
    }

    public int getOnlineMemberCount(Team team) {
        return (int) team.getMembers().stream()
                .filter(uuid -> Bukkit.getPlayer(uuid) != null)
                .count();
    }

    public List<String> getMemberNames(Team team) {
        List<String> names = new ArrayList<>();
        for (UUID uuid : team.getMembers()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                names.add(player.getName());
                continue;
            }

            String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
            if (offlineName != null) {
                names.add(offlineName);
            }
        }
        return names;
    }

    public Optional<UUID> resolveMemberUuid(Team team, String name) {
        for (UUID uuid : team.getMembers()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.getName().equalsIgnoreCase(name)) {
                return Optional.of(uuid);
            }

            String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
            if (offlineName != null && offlineName.equalsIgnoreCase(name)) {
                return Optional.of(uuid);
            }
        }
        return Optional.empty();
    }

    public long getMoney(String teamName) { return money.getOrDefault(teamName.toLowerCase(), 0L); }
    public void setMoney(String teamName, long value) { money.put(teamName.toLowerCase(), value); }
    public void addMoney(String teamName, long amount) { money.merge(teamName.toLowerCase(), amount, Long::sum); }

    public long getPoints(String teamName) { return points.getOrDefault(teamName.toLowerCase(), 0L); }
    public void setPoints(String teamName, long value) { points.put(teamName.toLowerCase(), value); }
    public void addPoints(String teamName, long amount) { points.merge(teamName.toLowerCase(), amount, Long::sum); }


    public boolean addPlayerToTeam(UUID uuid, String teamName) {
        Optional<Team> opt = getTeam(teamName);
        if (opt.isEmpty()) return false;
        getTeamOf(uuid).ifPresent(t -> t.removeMember(uuid));
        opt.get().addMember(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) refreshTab();
        return true;
    }

    public void onPlayerDeath(UUID uuid) {
        getTeamOf(uuid).ifPresent(team -> {
            team.loseLife();
            String msg = ChatColor.RED + "❤ " + team.getDisplayName()
                    + ChatColor.RED + " perd une vie ! (" + team.getLives() + " restante(s))";
            Bukkit.broadcastMessage(msg);
            if (team.isEliminated()) eliminateTeam(team);
            plugin.getScoreboardManager().updateAll();
            plugin.getDataManager().saveTeams();
        });
    }

    public void eliminateTeam(Team team) {
        Bukkit.broadcastMessage(ChatColor.DARK_RED + "L'équipe " + team.getDisplayName()
                + ChatColor.DARK_RED + " est éliminée !");
        for (UUID uuid : team.getMembers()) banPlayer(uuid, "Ton équipe a été éliminée — Toneria S4.");
        team.getMembers().clear();
    }

    public void banPlayer(UUID uuid, String reason) {
        Player player = Bukkit.getPlayer(uuid);
        String name   = player != null ? player.getName()
                      : Objects.requireNonNull(Bukkit.getOfflinePlayer(uuid)).getName();
        if (name == null) name = uuid.toString();

        if (player != null) player.kickPlayer(ChatColor.RED + reason);
        Bukkit.getBanList(org.bukkit.BanList.Type.NAME).addBan(name, reason, null, "ToneriaSMP");

        getTeamOf(uuid).ifPresent(t -> t.removeMember(uuid));
        refreshTab();
        plugin.getScoreboardManager().updateAll();
        plugin.getDataManager().saveTeams();
    }


    public void setBase(Team team, Location loc) {
        String encoded = loc.getWorld().getName() + ","
                + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
        team.setBaseLocation(encoded);
        plugin.getDataManager().saveTeams();
    }

    public Location decodeBase(Team team) {
        if (!team.hasBase()) return null;
        String[] parts = team.getBaseLocation().split(",");
        if (parts.length < 4) return null;
        var world = Bukkit.getWorld(parts[0]);
        if (world == null) return null;
        try {
            return new Location(world,
                    Double.parseDouble(parts[1]),
                    Double.parseDouble(parts[2]),
                    Double.parseDouble(parts[3]));
        } catch (NumberFormatException e) { return null; }
    }

    public void refreshTab() {
        org.bukkit.scoreboard.Scoreboard sb = plugin.getScoreboardManager().getMainBoard();

        for (org.bukkit.scoreboard.Team sbTeam : sb.getTeams()) sbTeam.unregister();

        for (Team team : teams.values()) {
            org.bukkit.scoreboard.Team sbTeam = sb.registerNewTeam("t_" + team.getName().toLowerCase());
            sbTeam.setPrefix(team.getColorCode());
            sbTeam.setColor(team.getColor());

            for (UUID uuid : team.getMembers()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) sbTeam.addEntry(p.getName());
            }
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.setScoreboard(sb);
        }
    }
}
