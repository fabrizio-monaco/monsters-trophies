package dev.monsterstrophies;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** One player's part in the current match. Survives a reconnect. */
public final class Fighter {

    public final UUID id;
    public final String name;
    public final Monster team;
    public int kills;
    public int deaths;
    public int stolen;
    public int returned;
    /** Thieves stopped while carrying a trophy. */
    public int stopped;
    /** Match tick of the disconnect, or -1 while online. */
    public long offlineSince = -1;
    public int shopCharge;
    public boolean respawned;
    public long protectedUntil;
    public long regenAt;
    /** Last safe place, where a trophy stays behind if its thief falls. */
    public org.bukkit.Location ground;
    /** Who hit this player last, and when. */
    public org.bukkit.entity.LivingEntity foe;
    public long foeAt;
    /** Left the match in the middle of a fight. */
    public boolean fled;
    public boolean burdened;

    public Fighter(Player player, Monster team) {
        this.id = player.getUniqueId();
        this.name = player.getName();
        this.team = team;
    }

    public Player player() {
        return Bukkit.getPlayer(id);
    }
}
