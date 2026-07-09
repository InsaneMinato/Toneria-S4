package fr.toneria;

import fr.toneria.commands.ToneriaCommand;
import fr.toneria.listeners.PlayerClickListener;
import fr.toneria.listeners.PlayerDeathListener;
import fr.toneria.listeners.PlayerJoinListener;
import fr.toneria.listeners.PlayerMoveListener;
import fr.toneria.managers.DataManager;
import fr.toneria.managers.PnjManager;
import fr.toneria.managers.ScoreboardManager;
import fr.toneria.managers.TeamManager;
import fr.toneria.managers.VoteManager;
import org.bukkit.plugin.java.JavaPlugin;

public class Main extends JavaPlugin {

    private static Main instance;

    private DataManager      dataManager;
    private TeamManager      teamManager;
    private VoteManager      voteManager;
    private ScoreboardManager scoreboardManager;
    private PnjManager       pnjManager;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.scoreboardManager = new ScoreboardManager(this);
        this.teamManager       = new TeamManager(this);
        this.voteManager       = new VoteManager(this);
        this.dataManager       = new DataManager(this);
        this.pnjManager        = new PnjManager(this);

        pnjManager.ensureTradeFiles();

        dataManager.loadAll();
        voteManager.loadState();

        var command = getCommand("toneria");
        if (command != null) {
            ToneriaCommand toneriaCommand = new ToneriaCommand(this);
            command.setExecutor(toneriaCommand);
            command.setTabCompleter(toneriaCommand);
        } else {
            getLogger().severe("[ToneriaSMP] Commande /toneria introuvable dans plugin.yml.");
        }

        getServer().getPluginManager().registerEvents(new PlayerDeathListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerMoveListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerClickListener(this), this);

        getLogger().info("[ToneriaSMP] Activé — " + teamManager.getTeams().size() + " équipe(s) chargée(s).");
    }

    @Override
    public void onDisable() {
        if (voteManager != null) voteManager.saveState();
        if (dataManager != null) dataManager.saveAll();
        getLogger().info("[ToneriaSMP] Données sauvegardées. Désactivé.");
    }

    public static Main getInstance()       { return instance; }
    public DataManager       getDataManager()    { return dataManager; }
    public TeamManager       getTeamManager()    { return teamManager; }
    public VoteManager       getVoteManager()    { return voteManager; }
    public ScoreboardManager getScoreboardManager() { return scoreboardManager; }
    public PnjManager        getPnjManager()     { return pnjManager; }
}
