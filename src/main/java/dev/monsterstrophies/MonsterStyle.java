package dev.monsterstrophies;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.CaveSpider;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.util.Vector;

/** Lets players feel like their monster: trails, voices and a giant one for the winners. */
public final class MonsterStyle {

    private final Game game;
    private final Map<UUID, Location> last = new HashMap<>();
    private LivingEntity giant;
    private Location view;

    MonsterStyle(Game game) {
        this.game = game;
    }

    /** A light trail behind running players. Sneaking leaves none. */
    void tick() {
        if (game.tick() % 5 != 0) return;
        for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null || p.isDead() || p.getGameMode() != GameMode.ADVENTURE) continue;
            trail(p, f.team);
        }
        for (Bot b : game.bots.all()) if (b.alive()) trail(b.body, b.team);
    }

    private void trail(LivingEntity p, Monster team) {
        Location at = p.getLocation(), before = last.put(p.getUniqueId(), at);
        if (p.isSneaking() || before == null || before.getWorld() != at.getWorld() || before.distanceSquared(at) < 0.3) return;
        Location feet = at.clone().add(0, 0.15, 0);
        switch (team) {
            case SLIME -> game.world.spawnParticle(Particle.ITEM_SLIME, feet, 2, 0.2, 0.05, 0.2, 0);
            case CAVE_SPIDER -> game.world.spawnParticle(Particle.ITEM_COBWEB, feet, 2, 0.2, 0.05, 0.2, 0);
            case BLAZE -> game.world.spawnParticle(Particle.SMALL_FLAME, feet, 2, 0.2, 0.05, 0.2, 0.005);
            case ENDERMAN -> game.world.spawnParticle(Particle.PORTAL, feet, 4, 0.2, 0.3, 0.2, 0.2);
        }
    }

    /** The monster's own voice, kind is "hurt" or "death". */
    void cry(Player p, Monster m, String kind) {
        cry(p.getLocation(), m, kind);
    }

    void cry(Location at, Monster m, String kind) {
        String mob = m == Monster.CAVE_SPIDER ? "spider" : m.id;
        game.world.playSound(at, "entity." + mob + "." + kind, SoundCategory.PLAYERS, 0.7f, 1.1f);
    }

    /**
     * From here everyone watches the end: the giant monster on the right, the results on the left. Searches around the
     * base for a place from which no tree, rock or tower hides either of them.
     */
    private Location findView(Monster m) {
        Vector base = m.base.center(game.world, 0).toVector();
        Location best = null;
        double bestScore = Double.MAX_VALUE;
        for (int y : new int[] {86, 89, 92, 96}) for (int distance : new int[] {12, 15}) for (int yaw = 0; yaw < 360; yaw += 15) {
            Vector eye = base.clone().subtract(Results.ahead(yaw).multiply(distance)).setY(y + 1.62);
            if (solid(eye)) continue;
            double score = (y - 86 + distance - 12) * 0.01;
            for (int h = 1; h <= 5 && score < bestScore; h += 2) if (hidden(eye, base.clone().setY(82 + h), 0.9)) score += 0.34;
            Location view = new Location(game.world, eye.getX(), y, eye.getZ(), yaw - 24, (float) Math.toDegrees(Math.atan2(y + 1.6 - 85, distance)) / 2);
            Vector center = Results.center(view), right = Results.ahead(yaw - 33 + 90);
            for (int i = -4; i <= 4; i++) for (int k = -3; k <= 3 && score < bestScore; k++)
                if (hidden(eye, center.clone().add(right.clone().multiply(i * Results.WIDTH / 8)).add(new Vector(0, k * 1.4, 0)), 1)) score += 0.05;
            if (score < bestScore) {
                bestScore = score;
                best = view;
            }
        }
        return best != null ? best : Layout.SPECTATE.spawn(game.world, 0);
    }

    private boolean hidden(Vector eye, Vector target, double share) {
        Vector way = target.clone().subtract(eye);
        for (int i = 1; i <= 28; i++) if (solid(eye.clone().add(way.clone().multiply(share * i / 28)))) return true;
        return false;
    }

    private boolean solid(Vector at) {
        Material type = game.world.getBlockAt(at.getBlockX(), at.getBlockY(), at.getBlockZ()).getType();
        return !type.isAir() && type != Material.LIGHT && type != Material.BARRIER;
    }

    Location view() {
        return view.clone();
    }

    /** Everyone sees a giant monster in the winners' base. */
    void celebrate(Monster m) {
        clear();
        Class<? extends Mob> type = switch (m) {
            case SLIME -> Slime.class;
            case CAVE_SPIDER -> CaveSpider.class;
            case BLAZE -> Blaze.class;
            case ENDERMAN -> Enderman.class;
        };
        double scale = switch (m) {
            case SLIME -> 2;
            case CAVE_SPIDER -> 6;
            case BLAZE -> 2.5;
            case ENDERMAN -> 1.8;
        };
        giant = game.world.spawn(m.base.spawn(game.world, m.baseYaw), type, mob -> {
            if (mob instanceof Slime s) s.setSize(4);
            mob.setAI(false);
            mob.setGravity(false);
            mob.setInvulnerable(true);
            mob.setPersistent(false);
            mob.setRemoveWhenFarAway(false);
            mob.addScoreboardTag("victory_monster");
            mob.getAttribute(Attribute.SCALE).setBaseValue(scale);
        });
        view = findView(m);
        for (Player p : game.world.getPlayers()) if (p.getGameMode() == GameMode.SPECTATOR) {
            p.setSpectatorTarget(null);
            p.teleport(view);
        }
        game.world.spawnParticle(Particle.TOTEM_OF_UNDYING, giant.getLocation().add(0, 2, 0), 200, 1.5, 2, 1.5, 0.5);
    }

    void turn() {
        if (giant == null || !giant.isValid()) return;
        float yaw = giant.getLocation().getYaw() + 3;
        giant.setRotation(yaw, 0);
        giant.setBodyYaw(yaw);
    }

    void clear() {
        if (giant != null) giant.remove();
        giant = null;
        last.clear();
    }
}
