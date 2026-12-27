package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Every few minutes something happens that gives people a reason to leave their routine. */
public final class Events {

    public enum Kind {
        /** Two supply crates at opposite edges, so that every team has one equally close. */
        CRATES(75),
        /** All ores are back at once and nuggets count twice. */
        GOLD_RUSH(60),
        /** High jumps and slow falls. */
        MOON(45),
        /** One member of the leading team is worth a lot. */
        BOUNTY(75);

        final int seconds;

        Kind(int seconds) {
            this.seconds = seconds;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final String TAG = "event_crate";
    /** North and south or west and east. */
    static final Pos[][] SPOTS = {{new Pos(1046, 88, -674), new Pos(1046, 88, -605)}, {new Pos(1010, 80, -640), new Pos(1079, 80, -640)}};

    private record Crate(Location at, BlockDisplay box, TextDisplay label) {}

    private final Game game;
    private final List<Kind> bag = new ArrayList<>();
    private final List<Crate> crates = new ArrayList<>();
    private Kind now;
    private long until;
    private long next;
    private LivingEntity target;
    private Component targetName;
    private Monster targetTeam;

    Events(Game game) {
        this.game = game;
    }

    public Kind now() {
        return now;
    }

    /** Ticks until the next event, or until the current one ends. */
    public long ticks() {
        return Math.max(0, (now == null ? next : until) - game.tick());
    }

    void start() {
        stop();
        bag.clear();
        next = game.settings.eventMinutes() * 1200L;
    }

    void stop() {
        crates.forEach(Events::remove);
        crates.clear();
        if (target != null) target.setGlowing(false);
        target = null;
        if (now == Kind.MOON) for (Player p : game.world.getPlayers()) {
            p.removePotionEffect(PotionEffectType.SLOW_FALLING);
            p.removePotionEffect(PotionEffectType.JUMP_BOOST);
        }
        now = null;
    }

    void tick() {
        if (!game.settings.events()) return;
        if (now == null) {
            if (next - game.tick() == 200) {
                game.broadcast(Msg.t("event.soon"));
                for (Player p : game.world.getPlayers()) Game.sound(p, "block.bell.use", 0.6f, 1);
            }
            if (game.tick() >= next) {
                if (bag.isEmpty()) {
                    bag.addAll(List.of(Kind.values()));
                    Collections.shuffle(bag);
                }
                begin(bag.removeFirst());
            }
            return;
        }
        switch (now) {
            case CRATES -> {
                crates.removeIf(this::opened);
                if (crates.isEmpty()) end();
            }
            case MOON -> {
                if (game.tick() % 10 == 0) moon();
            }
            case BOUNTY -> {
                if (target == null || !target.isValid() || target.isDead()) end();
                else if (game.tick() % 10 == 0) game.world.spawnParticle(Particle.WAX_ON, target.getLocation().add(0, 2.6, 0), 6, 0.3, 0.2, 0.3);
            }
            default -> { }
        }
        if (now != null && game.tick() >= until) {
            if (now == Kind.BOUNTY && target != null) {
                reward(target, game.settings.bounty());
                game.broadcast(Msg.t("event.bounty.survived", Msg.arg("player", targetName), Msg.arg("count", game.settings.bounty())));
            }
            end();
        }
    }

    boolean begin(Kind kind) {
        stop();
        if (kind == Kind.BOUNTY && !choose()) kind = Kind.GOLD_RUSH;
        now = kind;
        until = game.tick() + kind.seconds * 20L;
        Component text = kind == Kind.BOUNTY ? Msg.t("event.bounty.text", Msg.arg("player", targetName), Msg.arg("count", 2 * game.settings.bounty())) : Msg.t("event." + kind.id() + ".text");
        for (Player p : game.world.getPlayers()) {
            Game.title(p, Component.empty(), Msg.t("event." + kind.id()), 200, 2500, 500);
            Game.sound(p, switch (now) {
                case CRATES -> "entity.firework_rocket.launch";
                case GOLD_RUSH -> "entity.player.levelup";
                case MOON -> "block.beacon.power_select";
                case BOUNTY -> "entity.wolf.growl";
            }, 0.8f, 1);
        }
        game.broadcast(Component.text("✦ ", NamedTextColor.GOLD).append(Msg.t("event." + kind.id())).append(Component.text(": ", NamedTextColor.GRAY)).append(text.colorIfAbsent(NamedTextColor.WHITE)));
        switch (kind) {
            case CRATES -> {
                for (Pos spot : SPOTS[java.util.concurrent.ThreadLocalRandom.current().nextInt(SPOTS.length)]) crates.add(crate(spot));
            }
            case GOLD_RUSH -> game.resources.ripen();
            case MOON -> moon();
            case BOUNTY -> target.setGlowing(true);
        }
        game.ui.refresh();
        return true;
    }

    private void end() {
        stop();
        next = game.tick() + game.settings.eventMinutes() * 1200L;
        game.ui.refresh();
    }

    boolean goldRush() {
        return now == Kind.GOLD_RUSH;
    }

    // ---- moon ------------------------------------------------------------------------------

    private void moon() {
        int left = (int) Math.min(30, until - game.tick());
        if (left <= 0) return;
        for (Fighter f : game.fighters()) if (f.player() instanceof Player p && p.getGameMode() == GameMode.ADVENTURE && !p.isDead()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, left, 0, true, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, left, 2, true, false, true));
        }
    }

    // ---- bounty ----------------------------------------------------------------------------

    /** Somebody of the team with the most trophies; kills decide between equal teams. */
    private boolean choose() {
        int best = -1;
        for (Fighter f : game.fighters()) if (f.player() instanceof Player p && !p.isDead() && p.getGameMode() == GameMode.ADVENTURE) {
            int score = 1000 * game.team(f.team).returned.size() + f.kills;
            if (score > best) {
                best = score;
                mark(p, f.name, f.team);
            }
        }
        for (Bot b : game.bots.all()) if (b.alive()) {
            int score = 1000 * game.team(b.team).returned.size() + b.kills;
            if (score > best) {
                best = score;
                mark(b.body, b.name, b.team);
            }
        }
        // Nobody stands out yet
        if (best <= 0) target = null;
        return target != null;
    }

    private void mark(LivingEntity e, String name, Monster team) {
        target = e;
        targetTeam = team;
        targetName = Component.text(name, team.color);
    }

    boolean hunted(Entity e) {
        return now == Kind.BOUNTY && target != null && target.equals(e);
    }

    /** The marked one has been killed. */
    void collected(Entity victim, LivingEntity killer) {
        if (!hunted(victim)) return;
        victim.setGlowing(false);
        target = null;
        Monster team = killer == null ? null : game.teamOf(killer);
        if (team == null || team == targetTeam) return;
        reward(killer, 2 * game.settings.bounty());
        Component name = Component.text(killer instanceof Player p ? p.getName() : game.bots.of(killer).name, team.color);
        game.broadcast(Msg.t("event.bounty.collected", Msg.arg("player", name), Msg.arg("count", 2 * game.settings.bounty())));
    }

    private void reward(LivingEntity e, int nuggets) {
        if (e instanceof Player p) {
            Game.give(p, ItemStack.of(Material.GOLD_NUGGET, nuggets));
            Game.sound(p, "entity.player.levelup", 0.7f, 1.4f);
        } else if (game.bots.of(e) instanceof Bot b) b.nuggets += nuggets;
    }

    // ---- crates ----------------------------------------------------------------------------

    private Crate crate(Pos spot) {
        Location at = spot.center(game.world, 0);
        // The search downwards keeps the crate on the ground if the arena changes
        while (at.getY() > 60 && game.world.getBlockAt(at).isPassable() && game.world.getBlockAt(at.clone().subtract(0, 1, 0)).isPassable()) at.subtract(0, 1, 0);
        BlockDisplay box = game.world.spawn(at.clone().add(-0.5, 0, -0.5), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(Material.BARREL.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(org.bukkit.Color.fromRGB(0xFFD84D));
            d.addScoreboardTag(TAG);
        });
        TextDisplay label = game.world.spawn(at.clone().add(0, 1.6, 0), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.text(Msg.t("event.crate"));
        });
        Game.firework(at.clone().add(0, 3, 0), org.bukkit.Color.YELLOW, org.bukkit.Color.WHITE);
        return new Crate(at, box, label);
    }

    private boolean opened(Crate c) {
        if (game.tick() % 5 == 0) game.world.spawnParticle(Particle.END_ROD, c.at.clone().add(0, 8, 0), 4, 0.05, 5, 0.05, 0);
        Component winner = null;
        for (Fighter f : game.fighters()) if (f.player() instanceof Player p && !p.isDead() && p.getGameMode() == GameMode.ADVENTURE && p.getLocation().distanceSquared(c.at) < 2.9) {
            for (ItemStack item : List.of(ItemStack.of(Material.DIAMOND), ItemStack.of(Material.EMERALD), ItemStack.of(Material.GOLD_NUGGET, 8))) Game.give(p, item);
            Game.sound(p, "block.barrel.open", 1, 1);
            winner = Component.text(f.name, f.team.color);
            break;
        }
        if (winner == null) for (Bot b : game.bots.all()) if (b.alive() && b.body.getLocation().distanceSquared(c.at) < 2.9) {
            b.present();
            winner = Component.text(b.name, b.team.color);
            break;
        }
        if (winner == null) return false;
        game.broadcast(Msg.t("event.crate.opened", Msg.arg("player", winner)));
        game.world.spawnParticle(Particle.TOTEM_OF_UNDYING, c.at.clone().add(0, 1, 0), 40, 0.3, 0.3, 0.3, 0.3);
        return remove(c);
    }

    Location crateNear(Location from, double range) {
        Location best = null;
        for (Crate c : crates) if (c.at.distance(from) < range) {
            range = c.at.distance(from);
            best = c.at;
        }
        return best;
    }

    private static boolean remove(Crate c) {
        c.box.remove();
        c.label.remove();
        return true;
    }
}
