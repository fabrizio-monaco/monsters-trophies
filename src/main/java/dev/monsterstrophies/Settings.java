package dev.monsterstrophies;

import org.bukkit.Difficulty;
import org.bukkit.configuration.file.FileConfiguration;

/** Typed view of config.yml. */
public record Settings(int minTeams, int countdown, int resetSeconds, int reconnectSeconds, int lateMinutes, int lateOreSeconds,
                       int lockSeconds, int trophySeconds, int comebackNuggets, int killLevels, int shopSeconds, int protectionSeconds,
                       int mobCap, Difficulty difficulty, boolean regeneration, boolean startResistance, boolean loseBeheader,
                       boolean latePhase, boolean night, boolean carrierGlow, boolean shortGame, int timeLimit, boolean chase, boolean events,
                       int eventMinutes, int dropSeconds, int bounty, int lootPercent, boolean homeRaids, int safeSeconds) {

    public static Settings from(FileConfiguration c) {
        return new Settings(c.getInt("match.min-teams", 2), c.getInt("match.countdown-seconds", 10), c.getInt("match.reset-seconds", 30),
            c.getInt("match.reconnect-seconds", 180), c.getInt("match.late-phase-minutes", 30), c.getInt("match.late-ore-seconds", 60),
            c.getInt("match.mining-lock-seconds", 120), c.getInt("match.trophy-respawn-seconds", 60), c.getInt("match.comeback-nuggets", 10),
            c.getInt("match.kill-levels", 2), c.getInt("match.shop-teleport-seconds", 3), c.getInt("match.spawn-protection-seconds", 3),
            c.getInt("match.arena-mob-cap", 14), difficulty(c.getString("settings.difficulty")), c.getBoolean("settings.regeneration", true),
            c.getBoolean("settings.start-resistance", true), c.getBoolean("settings.lose-beheader", true), c.getBoolean("settings.late-phase", true),
            c.getBoolean("settings.night", true), c.getBoolean("settings.carrier-glow", false), c.getBoolean("settings.short-game", false),
            c.getInt("settings.time-limit-minutes", 0), c.getBoolean("settings.chase", true), c.getBoolean("settings.events", true),
            Math.max(1, c.getInt("match.event-minutes", 4)), c.getInt("match.drop-seconds", 25), c.getInt("match.bounty-nuggets", 6), c.getInt("match.loot-percent", 50),
            c.getBoolean("settings.home-raids", true), c.getInt("match.pedestal-safe-seconds", 120));
    }

    private static Difficulty difficulty(String name) {
        for (Difficulty d : Difficulty.values()) if (d != Difficulty.PEACEFUL && d.name().equalsIgnoreCase(name)) return d;
        return Difficulty.NORMAL;
    }
}
