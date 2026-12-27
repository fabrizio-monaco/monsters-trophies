package dev.monsterstrophies;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

/** Sidebar, team colours, tab list and boss bars. */
public final class Ui {

    private static final Component TITLE = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
        .deserialize("<b><gradient:#7DE86B:#4FA3FF:#C77DFF:#FFB02E>MONSTERS' TROPHIES</gradient></b>");

    private final Game game;
    private final Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
    private final Objective sidebar;
    private final Map<Monster, BossBar> locks = new EnumMap<>(Monster.class);
    private int shown;

    public Ui(Game game) {
        this.game = game;
        for (String name : List.of("mt_side", "mt_health")) if (board.getObjective(name) instanceof Objective old) old.unregister();
        sidebar = board.registerNewObjective("mt_side", Criteria.DUMMY, TITLE);
        sidebar.setDisplaySlot(DisplaySlot.SIDEBAR);
        sidebar.numberFormat(NumberFormat.blank());
        Objective health = board.registerNewObjective("mt_health", Criteria.HEALTH, Component.empty(), RenderType.HEARTS);
        health.setDisplaySlot(DisplaySlot.PLAYER_LIST);
        for (Monster m : Monster.values()) {
            org.bukkit.scoreboard.Team team = team(m);
            team.color(m.teamColor);
            team.prefix(Msg.face(m).append(Component.space()));
            team.setAllowFriendlyFire(false);
            team.setCanSeeFriendlyInvisibles(true);
            team.getEntries().forEach(team::removeEntry);
            locks.put(m, BossBar.bossBar(Component.empty(), 1, BossBar.Color.RED, BossBar.Overlay.NOTCHED_12));
        }
    }

    public org.bukkit.scoreboard.Team team(Monster m) {
        org.bukkit.scoreboard.Team team = board.getTeam("mt_" + m.id);
        return team != null ? team : board.registerNewTeam("mt_" + m.id);
    }

    public void assign(Player p, Monster m) {
        for (Monster each : Monster.values()) if (each != m) team(each).removeEntry(p.getName());
        if (m != null) team(m).addEntry(p.getName());
        p.displayName(Component.text(p.getName(), m == null ? NamedTextColor.WHITE : m.color));
    }

    public void show(Player p) {
        p.setScoreboard(board);
        // The locator bar points to the bases, not to other players
        p.getAttribute(Attribute.WAYPOINT_TRANSMIT_RANGE).setBaseValue(0);
        p.sendPlayerListHeaderAndFooter(Component.newline().append(TITLE).append(Component.newline()), Component.newline().append(Msg.t("tab.footer")).append(Component.newline()));
        refresh();
    }

    public void clearBars() {
        for (BossBar bar : locks.values()) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
    }

    public void refresh() {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.empty());
        if (game.phase() == Game.Phase.LOBBY || game.phase() == Game.Phase.COUNTDOWN) {
            var computer = game.bots.planned();
            for (Monster m : Monster.values()) {
                int n = game.online(m).size();
                Component state = computer.contains(m) ? Msg.t("side.computer").color(NamedTextColor.GRAY) : n == 0 ? Component.text("–", NamedTextColor.DARK_GRAY)
                    : Component.text(n + " ", NamedTextColor.WHITE).append(game.isReady(m) ? Component.text("✔", NamedTextColor.GREEN) : Component.text("…", NamedTextColor.GRAY));
                lines.add(Msg.face(m).append(Component.space()).append(m.team()).append(Component.text("  ")).append(state));
            }
            lines.add(Component.space());
            lines.add(game.phase() == Game.Phase.COUNTDOWN ? Msg.live("side.starting", "seconds", game.countdownSeconds()) : Msg.t("side.waiting"));
        } else {
            for (Monster m : Monster.values()) {
                Game.Team t = game.team(m);
                if (t == null) continue;
                Component line = Msg.face(m).append(Component.space()).append(t.out ? m.team().color(NamedTextColor.DARK_GRAY) : m.team()).append(Component.text("  "));
                for (Monster r : Monster.values()) if (game.required(m).contains(r))
                    line = line.append(t.returned.contains(r) ? Msg.face(r) : Component.text("□", TextColor.lerp(0.55f, r.color, NamedTextColor.BLACK))).append(Component.space());
                lines.add(line);
            }
            lines.add(Component.space());
            lines.add(Msg.live("side.time", "time", Msg.clock(game.tick() / 20)));
            if (game.settings.latePhase() && !game.late()) lines.add(Msg.live("side.late", "time", Msg.clock(game.settings.lateMinutes() * 60L - game.tick() / 20)));
            else if (game.late()) lines.add(Msg.t("side.late_now"));
            if (game.settings.events()) {
                Events.Kind now = game.events.now();
                String time = Msg.clock((game.events.ticks() + 19) / 20);
                lines.add(now == null ? Msg.live("side.event", "time", time) : Msg.t("event." + now.id()).append(Component.text(" " + time, NamedTextColor.WHITE)));
            }
            if (game.settings.timeLimit() > 0) lines.add(Msg.live("side.limit", "time", Msg.clock(game.settings.timeLimit() * 60L - game.tick() / 20)));
        }
        lines.add(Component.empty());
        for (int i = 0; i < Math.max(shown, lines.size()); i++) {
            String entry = "mt_line_" + i;
            if (i >= lines.size()) {
                board.resetScores(entry);
                continue;
            }
            Score score = sidebar.getScore(entry);
            if (!score.isScoreSet() || score.getScore() != 100 - i) score.setScore(100 - i);
            if (!lines.get(i).equals(score.customName())) score.customName(lines.get(i));
        }
        shown = lines.size();
    }

    /** Called once per second. */
    public void second() {
        refresh();
        for (Monster m : Monster.values()) {
            BossBar bar = locks.get(m);
            long ticks = game.running() ? game.lockTicks(m) : 0;
            if (ticks > 0) {
                bar.name(Msg.live("bar.lock", "time", Msg.clock((ticks + 19) / 20)));
                bar.progress(Math.clamp(ticks / (game.settings.lockSeconds() * 20f), 0, 1));
                for (Player p : game.online(m)) p.showBossBar(bar);
            } else if (bar.viewers().iterator().hasNext()) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        }
    }
}
