package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Trophies that lie where a thief was stopped: rivals can take them, their owners can recover them. */
final class Drops {

    static final String TAG = "dropped_trophy";

    static final class Drop {
        final Monster trophy;
        final Location at;
        /** Match ticks. */
        final long from;
        final long until;
        /** The last thief, who has to leave it to others for a moment. */
        final java.util.UUID by;
        final Component name;
        final Monster team;
        ItemDisplay head;
        TextDisplay label;

        Drop(Monster trophy, Location at, long from, long until, java.util.UUID by, Component name, Monster team) {
            this.by = by;
            this.name = name;
            this.team = team;
            this.trophy = trophy;
            this.at = at;
            this.from = from;
            this.until = until;
        }
    }

    private final Game game;
    private final List<Drop> drops = new ArrayList<>();

    Drops(Game game) {
        this.game = game;
    }

    void add(Monster m, Location ground, java.util.UUID by, Component name, Monster team) {
        Location at = ground.clone();
        at.setPitch(0);
        // Nobody can lie on top of an older copy of the same trophy
        drops.removeIf(d -> d.trophy == m && d.at.distanceSquared(at) < 4 && remove(d));
        Drop drop = new Drop(m, at, game.tick() + 25, game.tick() + game.settings.dropSeconds() * 20L, by, name, team);
        drop.head = game.world.spawn(at.clone().add(0, 1, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(Items.head(m));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(1.2f), new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(3);
            d.setGlowing(true);
            d.setGlowColorOverride(m.bukkitColor());
            d.addScoreboardTag(TAG);
        });
        drop.label = game.world.spawn(at.clone().add(0, 1.9, 0), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            d.setBrightness(new Display.Brightness(15, 15));
            d.text(label(drop));
        });
        drops.add(drop);
        game.world.playSound(at, "block.amethyst_cluster.break", 1.2f, 0.7f);
    }

    private Component label(Drop d) {
        return d.trophy.title().append(Component.text("  " + Msg.clock((d.until - game.tick() + 19) / 20)));
    }

    void tick() {
        for (Drop d : List.copyOf(drops)) {
            if (game.tick() >= d.until || taken(d)) {
                drops.remove(d);
                remove(d);
                game.world.spawnParticle(Particle.POOF, d.at.clone().add(0, 1, 0), 12, 0.3, 0.3, 0.3, 0.02);
                continue;
            }
            Location at = d.at.clone().add(0, 1 + 0.12 * Math.sin(game.tick() / 8.0), 0);
            at.setYaw(game.tick() * 5 % 360);
            d.head.teleport(at);
            if (game.tick() % 20 == 0) d.label.text(label(d));
            if (game.tick() % 4 == 0) game.world.spawnParticle(Particle.DUST, d.at.clone().add(0, 2.6, 0), 3, 0.05, 1.2, 0.05, 0, new Particle.DustOptions(d.trophy.bukkitColor(), 1.2f));
        }
    }

    private boolean taken(Drop d) {
        if (game.tick() < d.from) return false;
        for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null || p.isDead() || p.getGameMode() != GameMode.ADVENTURE || !touches(p, d)) continue;
            if (f.id.equals(d.by) && game.tick() < d.from + 75) continue;
            if (f.team == d.trophy) return recovered(d, f.team, Component.text(f.name, f.team.color), () -> Game.give(p, org.bukkit.inventory.ItemStack.of(org.bukkit.Material.GOLD_NUGGET, game.settings.bounty())));
            if (!game.trophies.wants(f.team, d.trophy)) continue;
            game.trophies.hand(p, d.trophy);
            carried(d, f.team, Component.text(f.name, f.team.color));
            return true;
        }
        for (Bot b : game.bots.all()) {
            if (!b.alive() || !touches(b.body, d)) continue;
            Component name = Component.text(b.name, b.team.color);
            if (b.team == d.trophy) return recovered(d, b.team, name, () -> b.nuggets += game.settings.bounty());
            if (b.carrying != null || !game.trophies.wants(b.team, d.trophy)) continue;
            b.grab(d.trophy);
            carried(d, b.team, name);
            return true;
        }
        return false;
    }

    /** Taken over from a team mate, or snatched from somebody else. */
    private void carried(Drop d, Monster team, Component who) {
        if (team == d.team) game.trophies.carries(team, d.trophy, who, "trophy.passed");
        else game.trophies.carries(team, d.trophy, who, "trophy.snatched", Msg.arg("from", d.name));
    }

    private boolean recovered(Drop d, Monster team, Component who, Runnable reward) {
        reward.run();
        game.trophies.back(d.trophy);
        game.broadcast(Msg.t("trophy.recovered", Msg.arg("player", who), Msg.arg("monster", d.trophy.title())));
        for (Player p : game.online(team)) Game.sound(p, "block.beacon.activate", 0.7f, 1.5f);
        return true;
    }

    private static boolean touches(LivingEntity e, Drop d) {
        Location at = e.getLocation();
        return Math.hypot(at.getX() - d.at.getX(), at.getZ() - d.at.getZ()) < 1.5 && Math.abs(at.getY() - d.at.getY()) < 2.2;
    }

    /** The closest dropped trophy that is of use to this team, or null. */
    Location near(Monster team, Location from, double range) {
        Location best = null;
        for (Drop d : drops) {
            if (d.trophy != team && !game.trophies.wants(team, d.trophy) || d.until - game.tick() < 60) continue;
            double r = d.at.distance(from);
            if (r < range) {
                range = r;
                best = d.at;
            }
        }
        return best;
    }

    private static boolean remove(Drop d) {
        d.head.remove();
        d.label.remove();
        return true;
    }

    void clear() {
        drops.forEach(Drops::remove);
        drops.clear();
    }
}
