package dev.monsterstrophies;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** The rescue feather: one gust of wind for those who have been knocked off a bridge and react in time. */
final class Rescue {

    private static final int COOLDOWN = 400;

    static void use(Game game, Player p, Fighter f, ItemStack feather) {
        if (p.hasCooldown(Material.FEATHER)) return;
        Location at = p.getLocation();
        if (!falling(at)) {
            p.sendActionBar(Msg.t("rescue.only_falling"));
            return;
        }
        feather.subtract();
        p.setCooldown(Material.FEATHER, COOLDOWN);
        double up = f.ground == null ? 6 : Math.clamp(f.ground.getY() + 3 - at.getY(), 4, 45);
        double speed = 0.4;
        while (height(speed) < up) speed += 0.05;
        Vector way = at.getDirection().setY(0);
        if (way.lengthSquared() > 0.001) way.normalize().multiply(0.55);
        p.setFallDistance(0);
        p.setVelocity(way.setY(speed));
        // Slow falling only works on the way down and leaves time to steer
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 30 + (int) (speed / 0.06), 0, true, false, true));
        game.world.spawnParticle(Particle.GUST, at, 3, 0.4, 0.1, 0.4);
        game.world.spawnParticle(Particle.CLOUD, at, 25, 0.5, 0.1, 0.5, 0.08);
        game.world.playSound(at, "entity.wind_charge.wind_burst", SoundCategory.PLAYERS, 1.2f, 0.9f);
    }

    /** Nothing to stand on within the next three blocks. */
    private static boolean falling(Location at) {
        for (int y = 1; y <= 3; y++) for (double x : new double[] {-0.29, 0.29}) for (double z : new double[] {-0.29, 0.29})
            if (!at.clone().add(x, -y, z).getBlock().isPassable()) return false;
        return at.getBlock().isPassable();
    }

    /** How high somebody flies who is thrown up at this speed. */
    private static double height(double speed) {
        double h = 0;
        while (speed > 0) {
            h += speed;
            speed = (speed - 0.08) * 0.98;
        }
        return h;
    }

    private Rescue() {}
}
