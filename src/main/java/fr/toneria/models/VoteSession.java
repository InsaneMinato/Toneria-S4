package fr.toneria.models;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class VoteSession {

    public enum Type { SACRIFICE, SESSION }
    public enum Phase { DEBATE, VOTE, ENDED }

    private final Team team;
    private final Type type;
    private Phase phase = Phase.DEBATE;
    private final Map<UUID, UUID> votes = new HashMap<>();

    public VoteSession(Team team, Type type) {
        this.team = team;
        this.type = type;
    }

    public Team getTeam() { return team; }
    public Type getType() { return type; }
    public Phase getPhase() { return phase; }
    public void setPhase(Phase phase) { this.phase = phase; }
    public Map<UUID, UUID> getVotes() { return votes; }

    public void castVote(UUID voter, UUID target) { votes.put(voter, target); }
    public boolean hasVoted(UUID voter) { return votes.containsKey(voter); }

    public boolean allVoted() { return votes.keySet().containsAll(team.getMembers()); }

    public Map<UUID, Integer> computeScores() {
        Map<UUID, Integer> scores = new HashMap<>();
        for (UUID target : votes.values()) {
            scores.merge(target, 1, Integer::sum);
        }
        return scores;
    }

    public List<UUID> getMostVotedTargets() {
        Map<UUID, Integer> scores = computeScores();
        if (scores.isEmpty()) {
            return List.of();
        }

        int highestScore = scores.values().stream().max(Integer::compareTo).orElse(0);
        return scores.entrySet().stream()
                .filter(entry -> entry.getValue() == highestScore)
                .map(Map.Entry::getKey)
                .toList();
    }
}
