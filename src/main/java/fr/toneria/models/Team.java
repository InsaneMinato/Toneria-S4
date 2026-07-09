package fr.toneria.models;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Team {

    private final String name;
    private final ChatColor color;
    private int lives;
    private final List<UUID> members = new ArrayList<>();

    private String baseLocation = null;

    public Team(String name, ChatColor color, int lives) {
        this.name   = name;
        this.color  = color;
        this.lives  = lives;
    }

    public void addMember(UUID uuid)    { if (!members.contains(uuid)) members.add(uuid); }
    public void removeMember(UUID uuid) { members.remove(uuid); }
    public boolean hasMember(UUID uuid) { return members.contains(uuid); }
    public List<UUID> getMembers()      { return new ArrayList<>(members); }

    public int  getLives()       { return lives; }
    public void loseLife()       { if (lives > 0) lives--; }
    public void gainLife()       { lives++; }
    public boolean isEliminated(){ return lives <= 0; }

    public String getBaseLocation()            { return baseLocation; }
    public void   setBaseLocation(String loc)  { this.baseLocation = loc; }
    public boolean hasBase()                   { return baseLocation != null; }

    public String    getName()        { return name; }
    public ChatColor getColor()       { return color; }
    public String    getColorCode()   { return color.toString(); }

    public String getDisplayName() { return color + name + ChatColor.RESET; }
}
