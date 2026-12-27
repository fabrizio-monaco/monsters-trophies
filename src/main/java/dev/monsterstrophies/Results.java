package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.map.MinecraftFont;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** The board next to the winners' monster: what everyone did in this match. */
public final class Results {

    /** Scoreboard tag of all parts of the board. */
    static final String TAG = "results";
    private static final float SIZE = 1.25f;
    private static final double ROW = 0.44, NAME_WIDTH = 3.0, COLUMN = 1.35, MARGIN = 0.35;
    private static final String[] COLUMNS = {"kills", "deaths", "stolen", "returned", "stopped"};
    static final double WIDTH = 2 * MARGIN + NAME_WIDTH + COLUMN * COLUMNS.length;

    record Line(String name, Monster team, int kills, int deaths, int stolen, int returned, int stopped) {

        /** Bringing trophies home wins the match, so it counts most. */
        int score() {
            return returned * 6 + stolen * 3 + stopped * 3 + kills - deaths / 2;
        }

        int[] values() {
            return new int[] {kills, deaths, stolen, returned, stopped};
        }
    }

    private final Game game;
    private final List<TextDisplay> parts = new ArrayList<>();
    private int show;
    private Location corner;
    private Vector right;
    private Vector front;

    Results(Game game) {
        this.game = game;
    }

    /** Has to be called while the computer players still exist. */
    static List<Line> collect(Game game, Monster winner) {
        List<Line> lines = new ArrayList<>();
        for (Fighter f : game.fighters()) lines.add(new Line(f.name, f.team, f.kills, f.deaths, f.stolen, f.returned, f.stopped));
        for (Bot b : game.bots.all()) lines.add(new Line(b.name, b.team, b.kills, b.deaths, b.stolen, b.returned, b.stopped));
        lines.sort(Comparator.comparing((Line l) -> l.team != winner).thenComparing(Comparator.comparingInt(Line::score).reversed()));
        return lines.subList(0, Math.min(12, lines.size()));
    }

    void show(Monster winner, List<Line> lines) {
        clear();
        if (lines.isEmpty()) return;
        Line best = lines.stream().max(Comparator.comparingInt(Line::score)).get();
        int[] most = new int[COLUMNS.length];
        for (Line l : lines) for (int i = 0; i < most.length; i++) most[i] = Math.max(most[i], l.values()[i]);

        // Left of the giant monster, facing the place where everybody is put after the match
        Location view = game.style.view();
        double width = WIDTH, height = 2 * MARGIN + ROW * (lines.size() + 4.6);
        float towards = view.getYaw() - 9;
        right = ahead(towards + 90);
        front = ahead(towards + 180);
        corner = center(view).add(new Vector(0, height / 2, 0)).subtract(right.clone().multiply(width / 2)).toLocation(game.world);
        corner.setYaw(towards + 180);
        corner.setPitch(0);

        Color team = winner.bukkitColor();
        panel(0, 0, width, height, 0.02, Color.fromARGB(205, 10, 10, 18));
        panel(0, 0, width, 0.09, 0.04, Color.fromARGB(255, team.getRed(), team.getGreen(), team.getBlue()));
        double y = -MARGIN - 0.62;
        put(width / 2, y, 1.9f, 0, Msg.t("end.win", Msg.arg("team", winner.team())).decorate(TextDecoration.BOLD));
        y -= 0.62;
        for (int i = 0; i < COLUMNS.length; i++) put(column(i), y, 0.68f, 0, Msg.t("result." + COLUMNS[i]).color(NamedTextColor.GRAY));
        y -= 0.1;
        panel(MARGIN, y, width - 2 * MARGIN, 0.025, 0.04, Color.fromARGB(130, 255, 255, 255));
        y -= 0.06;
        int row = 0;
        for (Line l : lines) {
            y -= ROW;
            int delay = 10 + 5 * row++;
            if (l.team == winner) panel(MARGIN / 2, y + ROW - 0.05, width - MARGIN, ROW, 0.03, Color.fromARGB(48, team.getRed(), team.getGreen(), team.getBlue()));
            // Centred text, moved so that all names start at the same place
            put(MARGIN + 0.62 + width(l.name) * 0.025 * SIZE / 2, y, SIZE, delay, Component.text(l.name, l.team.color));
            put(MARGIN + 0.32, y, SIZE, delay, Msg.face(l.team));
            if (l == best) put(MARGIN - 0.02, y, SIZE, delay, Component.text("★", NamedTextColor.GOLD));
            for (int i = 0; i < COLUMNS.length; i++) {
                int value = l.values()[i];
                TextColor color = value == 0 ? NamedTextColor.DARK_GRAY : value == most[i] && i != 1 ? NamedTextColor.GOLD : NamedTextColor.WHITE;
                put(column(i), y, SIZE, delay, Component.text(value, color));
            }
        }
        put(width / 2, y - ROW * 1.5, 1.2f, 20 + 5 * row, Msg.t("result.mvp", Msg.arg("player", Component.text(best.name, best.team.color))));

        // Rows appear one after the other
        int now = ++show;
        for (int i = 0; i < row; i++) {
            float pitch = 0.9f + 0.08f * i;
            Bukkit.getScheduler().runTaskLater(game.plugin, () -> {
                if (now == show) for (Player p : game.world.getPlayers()) Game.sound(p, "block.note_block.bell", 0.4f, pitch);
            }, 10 + 5L * i);
        }
    }

    /** Horizontal direction of a yaw angle. */
    static Vector ahead(double yaw) {
        return new Vector(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
    }

    /** Middle of the board for someone standing at this view point. */
    static Vector center(Location view) {
        return view.toVector().add(new Vector(0, 1.4, 0)).add(ahead(view.getYaw() - 9).multiply(10));
    }

    private static double column(int i) {
        return MARGIN + NAME_WIDTH + COLUMN * (i + 0.5);
    }

    private static int width(String name) {
        int width = 0;
        for (char c : name.toCharArray()) width += (MinecraftFont.Font.getChar(c) == null ? 5 : MinecraftFont.Font.getChar(c).getWidth()) + 1;
        return width;
    }

    /** A place on the board, measured from its upper left corner. */
    private Location at(double x, double y, double depth) {
        return corner.clone().add(right.clone().multiply(x)).add(front.clone().multiply(depth)).add(0, y, 0);
    }

    /** An empty text only shows its background; at this scale it is one block per unit. */
    private void panel(double x, double top, double width, double height, double depth, Color color) {
        parts.add(game.world.spawn(at(x + width / 2, top - height, depth), TextDisplay.class, d -> {
            prepare(d);
            d.text(Component.text(" "));
            d.setBackgroundColor(color);
            d.setTransformation(new Transformation(new Vector3f((float) (-0.1 * width), 0, 0), new AxisAngle4f(), new Vector3f((float) (8 * width), (float) (4 * height), 1), new AxisAngle4f()));
        }));
    }

    private void put(double x, double y, float scale, int delay, Component text) {
        TextDisplay display = game.world.spawn(at(x, y, 0.08), TextDisplay.class, d -> {
            prepare(d);
            d.text(text);
            d.setShadowed(true);
            d.setBackgroundColor(Color.fromARGB(0));
            d.setLineWidth(400);
            d.setTransformation(scaled(delay == 0 ? scale : 0));
        });
        parts.add(display);
        if (delay > 0) Bukkit.getScheduler().runTaskLater(game.plugin, () -> {
            if (!display.isValid()) return;
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(6);
            display.setTransformation(scaled(scale));
        }, delay);
    }

    private static Transformation scaled(float scale) {
        return new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale), new AxisAngle4f());
    }

    private static void prepare(TextDisplay d) {
        d.setPersistent(false);
        d.setBrightness(new Display.Brightness(15, 15));
        d.setViewRange(2);
        d.addScoreboardTag(TAG);
    }

    void clear() {
        show++;
        parts.forEach(TextDisplay::remove);
        parts.clear();
    }
}
