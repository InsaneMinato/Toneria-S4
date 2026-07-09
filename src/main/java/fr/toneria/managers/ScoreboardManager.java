package fr.toneria.managers;

import fr.toneria.Main;
import fr.toneria.models.Team;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

public class ScoreboardManager {

    private final Main plugin;

    private final Scoreboard mainBoard;

    public ScoreboardManager(Main plugin) {
        this.plugin = plugin;
        this.mainBoard = Bukkit.getScoreboardManager().getNewScoreboard();
    }

    public Scoreboard getMainBoard() { return mainBoard; }


    public void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) updateFor(p);
    }

    public void updateFor(Player player) {
        Objective obj = mainBoard.getObjective("toneria_sb");
        if (obj == null) {
            obj = mainBoard.registerNewObjective("toneria_sb", Criteria.DUMMY,
                    ChatColor.GOLD + "" + ChatColor.BOLD + "✦ Toneria S4 ✦");
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        } else {
            for (String entry : mainBoard.getEntries()) mainBoard.resetScores(entry);
        }

        int line = 20;
        obj.getScore(ChatColor.GRAY + "─────────────────").setScore(line--);

        for (Team team : plugin.getTeamManager().getTeams()) {
            if (team.isEliminated()) continue;

            obj.getScore(team.getDisplayName()).setScore(line--);

            obj.getScore(ChatColor.WHITE + " ❤ " + team.getLives() + " vie(s)").setScore(line--);

            long pts   = plugin.getTeamManager().getPoints(team.getName());
            obj.getScore(ChatColor.YELLOW + " ⭐ " + pts + " pts  ").setScore(line--);

            obj.getScore(ChatColor.GRAY + " ").setScore(line--);
        }

        player.setScoreboard(mainBoard);
    }
}
