package dev.monsterstrophies;

import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class MonstersTrophies extends JavaPlugin implements Listener {

    private Game game;
    private long ticks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Msg.load();
        game = new Game(this, new ArenaWorld(this));
        Dialogs dialogs = new Dialogs(game);
        Combat combat = new Combat(game);
        Movement movement = new Movement(game);
        for (Listener l : List.of(this, combat, game.bots, new Listeners(game, dialogs))) getServer().getPluginManager().registerEvents(l, this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, e -> e.registrar().register(MtCommand.build(game, dialogs), "Monsters' Trophies", List.of("trophies")));
        getServer().getScheduler().runTaskTimer(this, () -> {
            ticks++;
            game.update();
            movement.tick();
            combat.regenerate();
            game.lobby.tick(ticks);
            if (ticks % 20 == 0) game.ui.second();
        }, 1, 1);
        // Covers /reload: treat everyone online as newly joined
        for (Player p : getServer().getOnlinePlayers()) {
            Combat.prepare(p);
            game.lobby.enter(p);
            game.ui.show(p);
        }
    }

    @Override
    public void onDisable() {
        if (game != null) game.ui.clearBars();
        Msg.unload();
    }

    /** Players always start in the arena world; only a running match keeps their old position. */
    @EventHandler
    public void onSpawnLocation(AsyncPlayerSpawnLocationEvent e) {
        if (game.rejoins(e.getConnection().getProfile().getId())) return;
        e.setSpawnLocation(new Location(game.world, 1043.5, 201, -639.5, -90, 0));
    }
}
