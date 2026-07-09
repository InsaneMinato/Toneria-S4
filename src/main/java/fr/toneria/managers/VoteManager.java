package fr.toneria.managers;

import fr.toneria.Main;
import fr.toneria.models.Team;
import fr.toneria.models.VoteSession;
import fr.toneria.models.VoteSession.Phase;
import fr.toneria.models.VoteSession.Type;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

public class VoteManager {

    private final Main plugin;
    private final File stateFile;

    private final Map<String, VoteSession> sessions = new HashMap<>();
    private final Map<String, BukkitTask>  tasks    = new HashMap<>();
    private final Map<String, SacrificeUsage> sacrificeUsage = new HashMap<>();
    private final Map<String, SacrificeRequest> pendingSacrifices = new HashMap<>();
    private final Random random = new Random();

    public VoteManager(Main plugin) {
        this.plugin = plugin;
        File dir = plugin.getDataFolder();
        dir.mkdirs();
        this.stateFile = new File(dir, "vote_state.yml");
    }

    public void loadState() {
        if (!stateFile.exists()) {
            return;
        }

        FileConfiguration cfg = YamlConfiguration.loadConfiguration(stateFile);
        if (!cfg.isConfigurationSection("sacrifices")) {
            return;
        }

        for (String name : cfg.getConfigurationSection("sacrifices").getKeys(false)) {
            String dateValue = cfg.getString("sacrifices." + name + ".date", null);
            int count = cfg.getInt("sacrifices." + name + ".count", 0);
            if (dateValue == null) {
                continue;
            }

            try {
                sacrificeUsage.put(name.toLowerCase(), new SacrificeUsage(LocalDate.parse(dateValue), count));
            } catch (Exception ignored) {
            }
        }
    }

    public void saveState() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<String, SacrificeUsage> entry : sacrificeUsage.entrySet()) {
            String key = entry.getKey();
            SacrificeUsage usage = entry.getValue();
            cfg.set("sacrifices." + key + ".date", usage.date.toString());
            cfg.set("sacrifices." + key + ".count", usage.count);
        }

        try {
            cfg.save(stateFile);
        } catch (IOException e) {
            plugin.getLogger().severe("[Toneria] Erreur sauvegarde vote_state.yml : " + e.getMessage());
        }
    }

    public SacrificeRequestResult requestSacrifice(Team team, UUID requester) {
        String key = key(team);
        if (sessions.containsKey(key)) {
            return SacrificeRequestResult.ACTIVE_SESSION;
        }
        if (team.isEliminated()) {
            return SacrificeRequestResult.TEAM_ELIMINATED;
        }
        if (getSacrificeCountToday(team) >= getDailySacrificeLimit()) {
            return SacrificeRequestResult.DAILY_LIMIT_REACHED;
        }

        int totalMembers = team.getMembers().size();
        int onlineCount = plugin.getTeamManager().getOnlineMemberCount(team);
        if (onlineCount <= 0) {
            return SacrificeRequestResult.NO_CONNECTED_MEMBERS;
        }

        double ratio = (double) onlineCount / (double) totalMembers;
        if (ratio < plugin.getConfig().getDouble("sacrifice_approval_ratio", 0.25d)) {
            return SacrificeRequestResult.NOT_ENOUGH_CONNECTED_MEMBERS;
        }

        boolean createdRequest = !pendingSacrifices.containsKey(key);
        SacrificeRequest request = pendingSacrifices.computeIfAbsent(key, ignored -> new SacrificeRequest(team));
        boolean newlyApproved = request.approvals.add(requester);
        if (!newlyApproved) {
            return SacrificeRequestResult.ALREADY_APPROVED;
        }

        int requiredApprovals = getRequiredApprovals(onlineCount);
        int currentApprovals = request.approvals.size();

        if (currentApprovals >= requiredApprovals) {
            pendingSacrifices.remove(key);
            startSacrificeSession(team, request.approvals, onlineCount, requiredApprovals);
            return SacrificeRequestResult.STARTED;
        }

        if (createdRequest) {
            msgTeam(team, ChatColor.GOLD + "Demande de sacrifice enregistrée : "
                    + ChatColor.WHITE + currentApprovals + "/" + requiredApprovals
                    + ChatColor.GOLD + " approbation(s) sur " + onlineCount + " joueur(s) connecté(s).");
            return SacrificeRequestResult.REQUESTED;
        }

        msgTeam(team, ChatColor.GOLD + "Approbation ajoutée pour le sacrifice : "
                + ChatColor.WHITE + currentApprovals + "/" + requiredApprovals
                + ChatColor.GOLD + " sur " + onlineCount + " joueur(s) connecté(s).");
        return SacrificeRequestResult.APPROVED;
    }

    private void startSacrificeSession(Team team, Set<UUID> approvers, int onlineCount, int requiredApprovals) {
        String key = key(team);
        VoteSession session = new VoteSession(team, Type.SACRIFICE);
        sessions.put(key, session);

        int debateTime = plugin.getConfig().getInt("debat_time", 300);
        msgTeam(team, ChatColor.GOLD + "Le sacrifice est lancé !"
                + ChatColor.YELLOW + " " + approvers.size() + "/" + requiredApprovals
                + " approbation(s) sur " + onlineCount + " joueur(s) connecté(s).");
        msgTeam(team, ChatColor.YELLOW + "Débattez pendant " + (debateTime / 60) + " min.");

        schedule(key, debateTime * 20L, () -> openVotePhase(session));
    }


    public void startGlobalSession() {
        int debateTime = plugin.getConfig().getInt("debat_time", 300);
        Bukkit.broadcastMessage(ChatColor.AQUA + "Session de vote lancée par les admins !"
                + ChatColor.YELLOW + " Débattez pendant " + (debateTime / 60) + " min.");

        for (Team team : plugin.getTeamManager().getTeams()) {
            String key = key(team);
            if (team.isEliminated() || sessions.containsKey(key)) {
                continue;
            }

            VoteSession session = new VoteSession(team, Type.SESSION);
            sessions.put(key, session);
            schedule(key, debateTime * 20L, () -> openVotePhase(session));
        }
    }

    private void openVotePhase(VoteSession session) {
        session.setPhase(Phase.VOTE);
        Team team = session.getTeam();
        int voteTime = plugin.getConfig().getInt("vote_time", 60);

        msgTeam(team, ChatColor.YELLOW + "Phase de vote ! Utilisez "
                + ChatColor.WHITE + "/toneria vote <joueur>"
                + ChatColor.YELLOW + " — " + voteTime + " secondes.");

        StringBuilder message = new StringBuilder(ChatColor.GRAY + "Joueurs de votre équipe : ");
        for (UUID uuid : team.getMembers()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                message.append(ChatColor.WHITE).append(player.getName());
            } else {
                String name = Bukkit.getOfflinePlayer(uuid).getName();
                message.append(ChatColor.GRAY).append(name != null ? name : uuid.toString())
                        .append(ChatColor.DARK_GRAY).append("(hors ligne)");
            }
            message.append(ChatColor.GRAY).append(", ");
        }
        msgTeam(team, message.toString());

        schedule(key(team), voteTime * 20L, () -> closeVote(session));
    }

    private void closeVote(VoteSession session) {
        session.setPhase(Phase.ENDED);
        Team team = session.getTeam();
        sessions.remove(key(team));
        tasks.remove(key(team));

        List<UUID> mostVotedTargets = session.getMostVotedTargets();
        if (mostVotedTargets.isEmpty()) {
            msgTeam(team, ChatColor.RED + "Aucun vote enregistré — aucune élimination.");
            return;
        }

        Map<UUID, Integer> scores = session.computeScores();

        List<String> targetNames = mostVotedTargets.stream()
                .map(this::resolvePlayerName)
                .toList();

        msgTeam(team, ChatColor.RED + "Résultats :");
        scores.entrySet().stream()
              .sorted((left, right) -> right.getValue().compareTo(left.getValue()))
              .forEach(entry -> msgTeam(team,
                      ChatColor.GRAY + "  " + resolvePlayerName(entry.getKey()) + " : "
                              + entry.getValue() + " vote(s)"));

        if (session.getType() == Type.SACRIFICE) {
            UUID eliminatedTarget = mostVotedTargets.get(random.nextInt(mostVotedTargets.size()));
            String eliminatedName = resolvePlayerName(eliminatedTarget);
            team.gainLife();
            Bukkit.broadcastMessage(team.getDisplayName() + ChatColor.GOLD
                    + " a sacrifié " + ChatColor.WHITE + formatTargets(targetNames)
                    + ChatColor.GOLD + ". Tirage au sort : " + ChatColor.WHITE + eliminatedName
                    + ChatColor.GOLD + " est éliminé(e) et l'équipe gagne 1 vie ! ("
                    + team.getLives() + " vies)");
            plugin.getTeamManager().banPlayer(eliminatedTarget, "Tu as été sacrifié par ton équipe — Toneria S4.");
            incrementSacrificeCount(team);
            plugin.getDataManager().saveTeams();
        } else {
            Bukkit.broadcastMessage(ChatColor.RED + "Session : "
                    + ChatColor.WHITE + formatTargets(targetNames)
                    + ChatColor.RED + " est/sont éliminé(s) de l'équipe " + team.getDisplayName());
            for (UUID target : mostVotedTargets) {
                plugin.getTeamManager().banPlayer(target, "Éliminé lors d'une session de vote — Toneria S4.");
            }
        }

        plugin.getScoreboardManager().updateAll();
    }


    public enum VoteResult { OK, NO_SESSION, WRONG_PHASE, INVALID_TARGET, ALREADY_VOTED }

    public VoteResult castVote(UUID voter, UUID target) {
        Optional<Team> teamOpt = plugin.getTeamManager().getTeamOf(voter);
        if (teamOpt.isEmpty()) {
            return VoteResult.NO_SESSION;
        }

        Team team = teamOpt.get();
        VoteSession session = sessions.get(key(team));
        if (session == null) {
            return VoteResult.NO_SESSION;
        }
        if (session.getPhase() != Phase.VOTE) {
            return VoteResult.WRONG_PHASE;
        }
        if (session.hasVoted(voter)) {
            return VoteResult.ALREADY_VOTED;
        }
        if (!team.hasMember(target) || target.equals(voter)) {
            return VoteResult.INVALID_TARGET;
        }

        session.castVote(voter, target);

        if (allOnlineMembersVoted(team, session)) {
            BukkitTask t = tasks.remove(key(team));
            if (t != null) t.cancel();
            Bukkit.getScheduler().runTask(plugin, () -> closeVote(session));
        }
        return VoteResult.OK;
    }

    public boolean hasActiveSession(Team team) { return sessions.containsKey(key(team)); }
    public VoteSession getSession(Team team)   { return sessions.get(key(team)); }

    public int getDailySacrificeLimit() {
        return plugin.getConfig().getInt("sacrifice_daily_limit", 3);
    }

    public int getRequiredApprovals(int connectedMembers) {
        double ratio = plugin.getConfig().getDouble("sacrifice_approval_ratio", 0.25d);
        return Math.max(1, (int) Math.ceil(connectedMembers * ratio));
    }

    private String key(Team team) { return team.getName().toLowerCase(); }

    private int getSacrificeCountToday(Team team) {
        String key = key(team);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        SacrificeUsage usage = sacrificeUsage.get(key);
        if (usage == null) {
            return 0;
        }
        if (!usage.date.equals(today)) {
            usage.date = today;
            usage.count = 0;
            saveState();
        }
        return usage.count;
    }

    private void incrementSacrificeCount(Team team) {
        String key = key(team);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        SacrificeUsage usage = sacrificeUsage.computeIfAbsent(key, ignored -> new SacrificeUsage(today, 0));
        if (!usage.date.equals(today)) {
            usage.date = today;
            usage.count = 0;
        }
        usage.count++;
        saveState();
    }

    private String resolvePlayerName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }

        String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
        return offlineName != null ? offlineName : uuid.toString();
    }

    private String formatTargets(List<String> targetNames) {
        if (targetNames.isEmpty()) {
            return "";
        }
        if (targetNames.size() == 1) {
            return targetNames.get(0);
        }
        if (targetNames.size() == 2) {
            return targetNames.get(0) + " et " + targetNames.get(1);
        }

        return String.join(", ", targetNames.subList(0, targetNames.size() - 1))
                + " et " + targetNames.get(targetNames.size() - 1);
    }

    private void schedule(String key, long ticks, Runnable action) {
        BukkitTask old = tasks.remove(key);
        if (old != null) old.cancel();
        BukkitTask t = Bukkit.getScheduler().runTaskLater(plugin, action, ticks);
        tasks.put(key, t);
    }

    private void msgTeam(Team team, String message) {
        for (UUID uuid : team.getMembers()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.sendMessage(message);
        }
    }

    private boolean allOnlineMembersVoted(Team team, VoteSession session) {
        for (UUID uuid : team.getMembers()) {
            if (Bukkit.getPlayer(uuid) != null && !session.hasVoted(uuid)) {
                return false;
            }
        }
        return true;
    }

    public enum SacrificeRequestResult {
        REQUESTED,
        APPROVED,
        STARTED,
        ALREADY_APPROVED,
        ACTIVE_SESSION,
        TEAM_ELIMINATED,
        NO_CONNECTED_MEMBERS,
        NOT_ENOUGH_CONNECTED_MEMBERS,
        DAILY_LIMIT_REACHED
    }

    private static final class SacrificeUsage {
        private LocalDate date;
        private int count;

        private SacrificeUsage(LocalDate date, int count) {
            this.date = date;
            this.count = count;
        }
    }

    private static final class SacrificeRequest {
        private final Team team;
        private final Set<UUID> approvals = new HashSet<>();

        private SacrificeRequest(Team team) {
            this.team = team;
        }
    }
}
