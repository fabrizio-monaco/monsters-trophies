package dev.monsterstrophies;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.potion.PotionEffectType;

/** Combat as it felt in 1.8: no cooldown, no sweeping, no off-hand, slow regeneration. */
public final class Combat implements Listener {

    private static final NamespacedKey STUN = new NamespacedKey("monsterstrophies", "stun");
    private final Game game;

    public Combat(Game game) {
        this.game = game;
    }

    /** Applies the permanent 1.8 attributes to a player. */
    public static void prepare(Player p) {
        p.getAttribute(Attribute.ATTACK_SPEED).setBaseValue(1024);
        p.getAttribute(Attribute.SWEEPING_DAMAGE_RATIO).setBaseValue(0);
        release(p);
    }

    public static void release(Player p) {
        p.getAttribute(Attribute.JUMP_STRENGTH).removeModifier(STUN);
    }

    static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        if (damager instanceof AreaEffectCloud c && c.getSource() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity().getWorld() != game.world) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        Fighter f = game.fighter(victim);
        if (!game.running() || f == null) {
            e.setCancelled(true);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        if (game.tick() < f.protectedUntil) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getEntity().getWorld() != game.world) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) {
            e.setCancelled(true);
            return;
        }
        Player attacker = attacker(e.getDamager());
        if (attacker == null) return;
        Fighter a = game.fighter(attacker);
        if (!game.running() || a == null) {
            e.setCancelled(true);
            return;
        }
        if (e.getEntity() instanceof Player victim) {
            Fighter v = game.fighter(victim);
            if (victim != attacker && v != null && v.team == a.team) {
                e.setCancelled(true);
                return;
            }
        }
        if (e.getEntity() instanceof Player || game.bots.of(e.getEntity()) != null) {
            // The glide pads make invulnerable, so nobody may fight from there
            if (gliding(attacker) && e.getEntity() != attacker) {
                e.setCancelled(true);
                return;
            }
            a.protectedUntil = 0;
        }
        if (e.getDamager() == attacker) {
            // 1.8 Sharpness: 1.25 per level instead of 0.5 per level + 0.5
            int sharpness = attacker.getInventory().getItemInMainHand().getEnchantmentLevel(Enchantment.SHARPNESS);
            if (sharpness > 0) e.setDamage(e.getDamage() + 1.25 * sharpness - (0.5 * sharpness + 0.5));
        }
    }

    /** On a glide pad or just off it. */
    static boolean gliding(Player p) {
        var weak = p.getPotionEffect(PotionEffectType.WEAKNESS);
        return weak != null && weak.getAmplifier() >= 10;
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (e.getEntity().getWorld() == game.world && e.getEntity().getShooter() instanceof Player p && gliding(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (e.getEntity().getWorld() == game.world && e.getEntity() instanceof Player p && gliding(p)) e.setCancelled(true);
    }

    private final java.util.Map<java.util.UUID, Long> stunnedUntil = new java.util.HashMap<>();

    @EventHandler
    public void onSplash(PotionSplashEvent e) {
        if (e.getEntity().getWorld() != game.world || !(e.getPotion().getShooter() instanceof LivingEntity thrower)) return;
        Monster team = game.teamOf(thrower);
        if (team == null) return;
        boolean sticky = Items.id(e.getPotion().getItem()).equals(ShopItem.STICKY_POTION.id());
        for (LivingEntity hit : e.getAffectedEntities()) {
            if (!(hit instanceof Player p)) continue;
            Fighter other = game.fighter(p);
            if (other == null || other.team == team || game.tick() < other.protectedUntil) {
                e.setIntensity(p, 0);
                continue;
            }
            if (!sticky) continue;
            // Nobody can be kept paralysed by one potion after the other
            long freed = stunnedUntil.getOrDefault(p.getUniqueId(), 0L);
            if (game.tick() < freed + 200 && freed <= game.tick() + 120) {
                e.setIntensity(p, 0);
                continue;
            }
            // The original potion also made jumping impossible
            var jump = p.getAttribute(Attribute.JUMP_STRENGTH);
            jump.removeModifier(STUN);
            AttributeModifier stun = new AttributeModifier(STUN, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
            jump.addTransientModifier(stun);
            long ticks = Math.max(1, Math.round(120 * e.getIntensity(p)));
            long until = game.tick() + ticks;
            stunnedUntil.merge(p.getUniqueId(), until, Math::max);
            Bukkit.getScheduler().runTaskLater(game.plugin, () -> {
                // A later potion may have extended the stun
                if (stunnedUntil.getOrDefault(p.getUniqueId(), 0L) <= until) release(p);
            }, ticks);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || p.getWorld() != game.world || e.getFinalDamage() <= 0) return;
        Fighter f = game.fighter(p);
        if (f != null && e.getFinalDamage() < p.getHealth()) game.style.cry(p, f.team, "hurt");
        if (f != null && e.getDamageSource().getCausingEntity() instanceof LivingEntity enemy && game.teamOf(enemy) != null && game.teamOf(enemy) != f.team) {
            f.foe = enemy;
            f.foeAt = game.tick();
        }
        // Computer team mates help whoever is under attack
        if (f != null && e.getDamageSource().getCausingEntity() instanceof LivingEntity enemy && game.teamOf(enemy) != null && game.teamOf(enemy) != f.team) game.bots.provoke(f.team, enemy);
    }

    @EventHandler
    public void onRegen(EntityRegainHealthEvent e) {
        if (e.getEntity() instanceof Player p && p.getWorld() == game.world && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) e.setCancelled(true);
    }

    /** 1.8 regeneration: half a heart every four seconds. */
    public void regenerate() {
        if (!game.running() || !game.settings.regeneration()) return;
        for (Fighter f : game.fighters()) {
            Player p = f.player();
            if (p == null || p.isDead()) continue;
            double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
            if (p.getHealth() >= max) f.regenAt = game.tick() + 80;
            else if (game.tick() >= f.regenAt) {
                p.heal(1, EntityRegainHealthEvent.RegainReason.REGEN);
                f.regenAt = game.tick() + 80;
            }
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity().getWorld() == game.world) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (e.getPlayer().getWorld() == game.world) e.setCancelled(true);
    }
}
