package fr.toneria.commands;

import fr.toneria.Main;
import fr.toneria.managers.PnjType;
import fr.toneria.managers.VoteManager.SacrificeRequestResult;
import fr.toneria.managers.VoteManager.VoteResult;
import fr.toneria.models.Team;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * /toneria team create <couleur> <nomEquipe> <joueur1> [joueur2] ...
 * /toneria team setbase <nomEquipe>
 * /toneria team addplayer <joueur> <nomEquipe>
 * /toneria team info
 *
 * /toneria vote session start
 * /toneria vote sacrifice start
 * /toneria vote <joueur>
 *
 * /toneria money add <équipe> <montant>
 * /toneria points add <équipe> <montant>
 * /toneria info
 */
public class ToneriaCommand implements CommandExecutor, TabCompleter {

	private final Main plugin;

	private static final Map<String, ChatColor> COLOR_MAP = new LinkedHashMap<>();

	static {
		COLOR_MAP.put("rouge", ChatColor.RED);
		COLOR_MAP.put("bleu", ChatColor.BLUE);
		COLOR_MAP.put("vert", ChatColor.GREEN);
		COLOR_MAP.put("jaune", ChatColor.YELLOW);
		COLOR_MAP.put("violet", ChatColor.LIGHT_PURPLE);
		COLOR_MAP.put("cyan", ChatColor.AQUA);
		COLOR_MAP.put("blanc", ChatColor.WHITE);
		COLOR_MAP.put("orange", ChatColor.GOLD);
		COLOR_MAP.put("gris", ChatColor.GRAY);
		COLOR_MAP.put("noir", ChatColor.DARK_GRAY);
	}

	public ToneriaCommand(Main plugin) {
		this.plugin = plugin;
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (args.length == 0) {
			help(sender);
			return true;
		}

		switch (args[0].toLowerCase()) {
			case "pnj" -> {
				if (!requireAdmin(sender)) {
					return true;
				}
				if (args.length < 2) {
					help(sender);
					return true;
				}

				if (!args[1].equalsIgnoreCase("create")) {
					help(sender);
					return true;
				}

				if (!(sender instanceof Player player)) {
					err(sender, "Cette commande doit être exécutée en jeu.");
					return true;
				}

				if (args.length < 3) {
					return usage(sender, "/toneria pnj create <Bloc|Item>");
				}

				PnjType type;
				if (args[2].equalsIgnoreCase("Bloc")) {
					type = PnjType.BLOC;
				} else if (args[2].equalsIgnoreCase("Item")) {
					type = PnjType.ITEM;
				} else if (args[2].equalsIgnoreCase("Banquier")){
					type = PnjType.BANQUIER;
				}
				else {
					err(sender, "Type de PNJ invalide. Valeurs possibles : Bloc, Item.");
					return true;
				}

				plugin.getPnjManager().spawnNpc(player.getLocation(), type);
				sender.sendMessage(ok("PNJ " + type.getDisplayName() + " créé."));
				return true;
			}

			case "team" -> {
				if (args.length < 2) {
					help(sender);
					return true;
				}

				switch (args[1].toLowerCase()) {
					case "create" -> {
						if (!requireAdmin(sender)) {
							return true;
						}
						if (args.length < 5) {
							return usage(sender, "/toneria team create <couleur> <nomEquipe> <joueur1> [joueur2] ...");
						}

						ChatColor color = COLOR_MAP.get(args[2].toLowerCase());
						if (color == null) {
							return usage(sender, "Couleur invalide. Valeurs possibles: " + String.join(", ", COLOR_MAP.keySet()));
						}

						String teamName = args[3];
						if (plugin.getTeamManager().getTeam(teamName).isPresent()) {
							err(sender, "Cette équipe existe déjà.");
							return true;
						}

						int lives = plugin.getConfig().getInt("team_lives", 10);
						Team team = plugin.getTeamManager().createTeam(teamName, color, lives);

						List<String> notFound = new ArrayList<>();
						int addedMembers = 0;
						for (int i = 4; i < args.length; i++) {
							Player target = Bukkit.getPlayerExact(args[i]);
							if (target != null) {
								team.addMember(target.getUniqueId());
								addedMembers++;
								continue;
							}

							var offline = Bukkit.getOfflinePlayer(args[i]);
							if (offline.hasPlayedBefore()) {
								team.addMember(offline.getUniqueId());
								addedMembers++;
							} else {
								notFound.add(args[i]);
							}
						}

						plugin.getTeamManager().refreshTab();
						plugin.getScoreboardManager().updateAll();
						plugin.getDataManager().saveTeams();

						sender.sendMessage(ok("Équipe " + team.getDisplayName() + " créée avec "
								+ addedMembers + " joueur(s)."));
						if (!notFound.isEmpty()) {
							sender.sendMessage(ChatColor.YELLOW + "Joueurs introuvables (jamais connectés) : "
									+ String.join(", ", notFound));
						}
						return true;
					}

					case "setbase" -> {
						if (!requireAdmin(sender)) {
							return true;
						}
						if (!(sender instanceof Player player)) {
							err(sender, "Cette commande doit être exécutée en jeu.");
							return true;
						}
						if (args.length < 3) {
							return usage(sender, "/toneria team setbase <nomEquipe>");
						}

						Team team = requireTeam(sender, args[2]);
						if (team == null) {
							return true;
						}

						plugin.getTeamManager().setBase(team, player.getLocation());
						sender.sendMessage(ok("Base de " + team.getDisplayName() + " définie à ta position."));
						return true;
					}

					case "addplayer" -> {
						if (!requireAdmin(sender)) {
							return true;
						}
						if (args.length < 4) {
							return usage(sender, "/toneria team addplayer <joueur> <nomEquipe>");
						}

						var offline = Bukkit.getOfflinePlayer(args[2]);
						Team team = requireTeam(sender, args[3]);
						if (team == null) {
							return true;
						}

						boolean done = plugin.getTeamManager().addPlayerToTeam(offline.getUniqueId(), team.getName());
						if (!done) {
							err(sender, "Impossible d'ajouter ce joueur à l'équipe.");
							return true;
						}

						plugin.getDataManager().saveTeams();
						sender.sendMessage(ok(args[2] + " ajouté à " + team.getDisplayName() + "."));
						return true;
					}

					case "info" -> {
						sender.sendMessage(ChatColor.GOLD + "══ Équipes Toneria S4 ══");
						for (Team t : plugin.getTeamManager().getTeams()) {
							sender.sendMessage(t.getDisplayName()
									+ ChatColor.WHITE + " | " + t.getLives() + " vie(s)"
									+ " | " + t.getMembers().size() + " membre(s)"
									+ " | " + plugin.getTeamManager().getPoints(t.getName()) + " pts"
									+ " | " + plugin.getTeamManager().getMoney(t.getName()) + " 💰"
									+ (t.isEliminated() ? ChatColor.RED + " [ÉLIMINÉE]" : ""));
						}
						return true;
					}

					default -> {
						help(sender);
						return true;
					}
				}
			}

			case "vote" -> {
				if (args.length < 2) {
					help(sender);
					return true;
				}

				if (args[1].equalsIgnoreCase("session")) {
					if (!requireAdmin(sender)) {
						return true;
					}
					if (args.length < 3 || !args[2].equalsIgnoreCase("start")) {
						return usage(sender, "/toneria vote session start");
					}

					plugin.getVoteManager().startGlobalSession();
					sender.sendMessage(ok("Session de vote lancée pour toutes les équipes."));
					return true;
				}

				if (args[1].equalsIgnoreCase("sacrifice")) {
					if (!(sender instanceof Player player)) {
						err(sender, "Cette commande doit être exécutée en jeu.");
						return true;
					}
					if (args.length < 3 || !args[2].equalsIgnoreCase("start")) {
						return usage(sender, "/toneria vote sacrifice start");
					}

					var teamOpt = plugin.getTeamManager().getTeamOf(player.getUniqueId());
					if (teamOpt.isEmpty()) {
						err(sender, "Tu n'es dans aucune équipe.");
						return true;
					}

					SacrificeRequestResult result = plugin.getVoteManager().requestSacrifice(teamOpt.get(), player.getUniqueId());
						switch (result) {
							case REQUESTED -> sender.sendMessage(ok("Demande de sacrifice envoyée. Il faut maintenant des approbations."));
							case APPROVED -> sender.sendMessage(ok("Ton approbation a été prise en compte."));
							case STARTED -> sender.sendMessage(ok("Sacrifice lancé pour ton équipe !"));
							case ALREADY_APPROVED -> err(sender, "Tu as déjà approuvé cette demande.");
							case ACTIVE_SESSION -> err(sender, "Un vote est déjà en cours pour cette équipe.");
							case TEAM_ELIMINATED -> err(sender, "Ton équipe est déjà éliminée.");
							case NO_CONNECTED_MEMBERS -> err(sender, "Aucun membre de ton équipe n'est connecté.");
							case NOT_ENOUGH_CONNECTED_MEMBERS -> err(sender, "Il faut au moins 25% de l'équipe connectée pour lancer un sacrifice.");
							case DAILY_LIMIT_REACHED -> err(sender, "Limite atteinte : 3 sacrifices par jour maximum.");
						}
						return true;
					}

				if (!(sender instanceof Player player)) {
					err(sender, "Cette commande doit être exécutée en jeu.");
					return true;
				}

				Team playerTeam = plugin.getTeamManager().getTeamOf(player.getUniqueId()).orElse(null);
				if (playerTeam == null) {
					err(sender, "Tu n'es dans aucune équipe.");
					return true;
				}

				var targetOpt = plugin.getTeamManager().resolveMemberUuid(playerTeam, args[1]);
				if (targetOpt.isEmpty()) {
					err(sender, "Joueur introuvable ou pas dans ton équipe.");
					return true;
				}

				UUID targetUuid = targetOpt.get();
				VoteResult result = plugin.getVoteManager().castVote(player.getUniqueId(), targetUuid);
				switch (result) {
					case OK -> player.sendMessage(ok("Vote enregistré contre " + resolveName(targetUuid) + "."));
					case NO_SESSION -> err(player, "Aucun vote en cours pour ton équipe.");
					case WRONG_PHASE -> err(player, "La phase de vote n'a pas encore commencé.");
					case INVALID_TARGET -> err(player, "Cible invalide (même équipe uniquement, pas toi-même).");
					case ALREADY_VOTED -> err(player, "Tu as déjà voté.");
				}
				return true;
			}

			case "money" -> {
				if (!requireAdmin(sender)) {
					return true;
				}
				if (args.length < 4) {
					return usage(sender, "/toneria money add <équipe> <montant>");
				}

				Team team = requireTeam(sender, args[2]);
				if (team == null) {
					return true;
				}

				try {
					long amount = Long.parseLong(args[3]);
					plugin.getTeamManager().addMoney(team.getName(), amount);
					plugin.getDataManager().saveMoney();
					plugin.getScoreboardManager().updateAll();
					sender.sendMessage(ok("+" + amount + " 💰 ajouté à " + team.getDisplayName() + "."));
				} catch (NumberFormatException e) {
					err(sender, "Montant invalide.");
				}
				return true;
			}

			case "points" -> {
				if (!requireAdmin(sender)) {
					return true;
				}
				if (args.length < 4) {
					return usage(sender, "/toneria points add <équipe> <montant>");
				}

				Team team = requireTeam(sender, args[2]);
				if (team == null) {
					return true;
				}

				try {
					long amount = Long.parseLong(args[3]);
					plugin.getTeamManager().addPoints(team.getName(), amount);
					plugin.getDataManager().savePoints();
					plugin.getScoreboardManager().updateAll();
					sender.sendMessage(ok("+" + amount + " ⭐ ajouté à " + team.getDisplayName() + "."));
				} catch (NumberFormatException e) {
					err(sender, "Montant invalide.");
				}
				return true;
			}

			case "info" -> {
				if (!(sender instanceof Player player)) {
					plugin.getTeamManager().getTeams().forEach(t ->
							sender.sendMessage(t.getDisplayName() + " | ❤ " + t.getLives()));
					return true;
				}

				plugin.getScoreboardManager().updateFor(player);
				player.sendMessage(ChatColor.GREEN + "Scoreboard actualisé.");
				return true;
			}

			default -> {
				help(sender);
				return true;
			}
		}
	}

	@Override
	public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
		if (args.length == 1) {
			return filter(Stream.of("team", "vote", "money", "points", "info", "pnj"), args[0]);
		}

		switch (args[0].toLowerCase()) {
			case "pnj" -> {
				if (args.length == 2) {
					return filter(Stream.of("create"), args[1]);
				}
				if (args.length == 3 && args[1].equalsIgnoreCase("create")) {
					return filter(Stream.of("Bloc", "Item", "Banquier"), args[2]);
				}
			}
			case "team" -> {
				if (args.length == 2) {
					return filter(Stream.of("create", "setbase", "addplayer", "info"), args[1]);
				}
				if (args.length >= 3 && args[1].equalsIgnoreCase("create")) {
					if (args.length == 3) {
						return filter(COLOR_MAP.keySet().stream(), args[2]);
					}
					if (args.length >= 5) {
						return onlineNames(args[args.length - 1]);
					}
				}
				if (args.length == 3 && args[1].equalsIgnoreCase("setbase")) {
					return teamNames(args[2]);
				}
				if (args[1].equalsIgnoreCase("addplayer")) {
					if (args.length == 3) {
						return onlineNames(args[2]);
					}
					if (args.length == 4) {
						return teamNames(args[3]);
					}
				}
			}
			case "vote" -> {
				if (args.length == 2) {
					List<String> completions = new ArrayList<>();
					completions.addAll(filter(Stream.of("session", "sacrifice"), args[1]));
					if (sender instanceof Player player) {
						plugin.getTeamManager().getTeamOf(player.getUniqueId())
								.ifPresent(team -> completions.addAll(teamMemberNames(team, args[1])));
					}
					return completions;
				}
				if (args.length == 3 && (args[1].equalsIgnoreCase("session") || args[1].equalsIgnoreCase("sacrifice"))) {
					return filter(Stream.of("start"), args[2]);
				}
			}
			case "money", "points" -> {
				if (args.length == 2) {
					return filter(Stream.of("add"), args[1]);
				}
				if (args.length == 3) {
					return teamNames(args[2]);
				}
			}
		}

		return Collections.emptyList();
	}

	private void help(CommandSender sender) {
		sender.sendMessage(ChatColor.GOLD + "══ /toneria – Aide ══");
		sender.sendMessage(ChatColor.RED + "/toneria pnj create <Bloc|Item>" + ChatColor.GRAY + " -> spawn un villageois marchand");
		sender.sendMessage(ChatColor.YELLOW + "/toneria team create <couleur> <nom> <joueur1> [...]");
		sender.sendMessage(ChatColor.YELLOW + "/toneria team setbase <nom>");
		sender.sendMessage(ChatColor.YELLOW + "/toneria team addplayer <joueur> <équipe>");
		sender.sendMessage(ChatColor.YELLOW + "/toneria team info");
		sender.sendMessage(ChatColor.YELLOW + "/toneria vote <joueur>  " + ChatColor.GRAY + "→ voter pendant un vote actif");
		sender.sendMessage(ChatColor.YELLOW + "/toneria vote sacrifice start  " + ChatColor.GRAY + "→ lancer un sacrifice");
		if (sender.hasPermission("toneria.admin")) {
			sender.sendMessage(ChatColor.RED + "/toneria vote session start  " + ChatColor.GRAY + "→ session globale");
			sender.sendMessage(ChatColor.RED + "/toneria money add <équipe> <montant>");
			sender.sendMessage(ChatColor.RED + "/toneria points add <équipe> <montant>");
		}
	}

	private boolean requireAdmin(CommandSender sender) {
		if (sender.hasPermission("toneria.admin")) {
			return true;
		}
		err(sender, "Tu n'as pas la permission d'utiliser cette commande.");
		return false;
	}

	private Team requireTeam(CommandSender sender, String teamName) {
		Team team = plugin.getTeamManager().getTeam(teamName).orElse(null);
		if (team == null) {
			err(sender, "Équipe introuvable: " + teamName);
		}
		return team;
	}

	private String ok(String message) {
		return ChatColor.GREEN + message;
	}

	private void err(CommandSender sender, String message) {
		sender.sendMessage(ChatColor.RED + message);
	}

	private boolean usage(CommandSender sender, String usage) {
		err(sender, "Usage: " + usage);
		return true;
	}

	private List<String> filter(Stream<String> stream, String prefix) {
		return stream.filter(s -> s.toLowerCase().startsWith(prefix.toLowerCase())).toList();
	}

	private List<String> onlineNames(String prefix) {
		return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName), prefix);
	}

	private List<String> teamNames(String prefix) {
		return filter(plugin.getTeamManager().getTeams().stream().map(Team::getName), prefix);
	}

	private List<String> teamMemberNames(Team team, String prefix) {
		return filter(plugin.getTeamManager().getMemberNames(team).stream(), prefix);
	}

	private String resolveName(UUID uuid) {
		Player player = Bukkit.getPlayer(uuid);
		if (player != null) {
			return player.getName();
		}

		String offline = Bukkit.getOfflinePlayer(uuid).getName();
		return offline != null ? offline : uuid.toString();
	}
}
